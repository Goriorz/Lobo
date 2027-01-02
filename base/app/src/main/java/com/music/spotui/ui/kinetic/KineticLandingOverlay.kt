package com.music.spotui.ui.kinetic

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import app.myspoti.engine.R
import com.bumptech.glide.integration.compose.ExperimentalGlideComposeApi
import com.bumptech.glide.integration.compose.GlideImage
import com.bumptech.glide.integration.compose.placeholder
import com.music.spotui.data.api.Api
import com.music.spotui.data.api.Response
import com.music.spotui.data.entity.HomeItem
import com.music.spotui.data.entity.withoutDj
import com.music.spotui.data.entity.withoutPodcastShows
import com.music.spotui.di.Graph
import com.music.spotui.di.Haptics
import com.music.spotui.di.SongPlayer
import com.music.spotui.ui.look.LocalSpatialParallax
import com.music.spotui.ui.navigation.Routes
import com.music.spotui.ui.navigation.albumRoute
import com.music.spotui.ui.navigation.artistRoute
import com.music.spotui.ui.navigation.episodeRoute
import com.music.spotui.ui.navigation.playlistRoute
import com.music.spotui.ui.navigation.showRoute
import com.music.spotui.ui.viewmodel.HomeViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class LandingCover(
    val title: String,
    val imageUrl: String,
    val homeItem: HomeItem? = null,
)

/**
 * **Ref 5 (`Kirill Epler — ALL PURPOSE / ASPECT TEST`) Pure-Black Viewfinder Landing Page**:
 *
 * - 100% pure pitch `#000000` canvas (zero wireframe noise, zero neon clutter).
 * - Crisp monochrome viewfinder frame: 4 corner L-brackets, left/right midpoint crosshairs `├` `┤`,
 *   tiny top-left `LOBO`, crisp hollow top-right `▷` play outline, bottom-left bordered 12-tick bar
 *   `[||||||||||||]`, and bottom-right `MOST PLAYED`.
 * - Center renders up to **9 pure, text-free, full-bleed rounded artwork covers** from the user's
 *   most-listened feed, continuously morphing across the exact 3 visual states:
 *   1. **Single Centered Vertical Portrait Card**
 *   2. **Tight Overlapping 3D Perspective Deck**
 *   3. **Dense 9-Card Layered Mosaic Cluster**
 * - Clean monochrome `START ▷` button below launches straight into the 3D Corridor Home with a
 *   smooth Z-axis fly-through zoom!
 */
@OptIn(ExperimentalGlideComposeApi::class)
@Composable
fun KineticLandingOverlay(navController: NavController) {
    val context = LocalContext.current
    val vm: HomeViewModel = viewModel()
    val homeState by vm.home.collectAsState()
    val pose = LocalSpatialParallax.current
    val parallaxOn = KineticPref.parallax3d
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        KineticPref.ensureLoaded(context)
        val curRoute = navController.currentBackStackEntry?.destination?.route
        KineticLandingController.syncForLaunch(
            enabled = KineticPref.landingOnLaunch,
            onHomeRoute = curRoute == null || curRoute == Routes.Home.route,
        )
        vm.refreshIfStale()
    }

    val covers = remember(homeState, Graph.currentSongState.title.value, Graph.currentSongState.coverUri.value) {
        val out = mutableListOf<LandingCover>()
        val res = homeState
        if (res is Response.Success) {
            val cleaned = res.data.sections.withoutPodcastShows().withoutDj()
            cleaned.flatMap { it.items }
                .filter { it.imageUrl.isNotBlank() }
                .distinctBy { it.imageUrl }
                .take(9)
                .forEach { item ->
                    out += LandingCover(item.name, item.imageUrl, item)
                }
        }
        val curTitle = Graph.currentSongState.title.value
        val curCover = Graph.currentSongState.coverUri.value
        if (out.isEmpty() && curCover.isNotBlank()) {
            out += LandingCover(curTitle.ifBlank { "Now Playing" }, curCover)
        }
        out
    }

    var stage by remember { mutableIntStateOf(0) } // 0 = Single Hero, 1 = Tight 3D Deck, 2 = 9-Card Mosaic Cluster
    var activeCard by remember { mutableIntStateOf(0) }
    val flyThrough = remember { Animatable(0f) }

    LaunchedEffect(KineticLandingController.visible, covers.size) {
        if (!KineticLandingController.visible) return@LaunchedEffect
        flyThrough.snapTo(0f)
        while (KineticLandingController.visible) {
            delay(2_200L)
            stage = (stage + 1) % 3
            if (stage == 0 && covers.size > 1) {
                activeCard = (activeCard + 1) % covers.size
            }
        }
    }

    fun enterApp(onAfter: (() -> Unit)? = null) {
        if (flyThrough.isRunning) return
        Haptics.click()
        scope.launch {
            flyThrough.animateTo(1f, tween(340))
            KineticLandingController.dismiss()
            onAfter?.invoke()
            flyThrough.snapTo(0f)
        }
    }

    BackHandler(enabled = KineticLandingController.visible) { enterApp() }

    AnimatedVisibility(
        visible = KineticLandingController.visible,
        enter = fadeIn(tween(240)),
        exit = scaleOut(targetScale = 1.22f, animationSpec = tween(300)) + fadeOut(tween(240)),
    ) {
        // Pure pitch black #000000 just like Ref 5 (pure gallery white ink)
        val pureBg = Color(0xFF000000)
        val pureInk = Color(0xFFFFFFFF)
        val frameInk = Color.White.copy(alpha = 0.44f)
        val ft = flyThrough.value

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val s = 1f + ft * 0.28f
                    scaleX = s
                    scaleY = s
                    alpha = (1f - ft).coerceIn(0f, 1f)
                }
                .background(pureBg)
                .pointerInput(covers.size) {
                    detectHorizontalDragGestures { _, dragAmount ->
                        if (dragAmount < -34f && covers.size > 1) {
                            activeCard = (activeCard + 1) % covers.size
                            stage = (stage + 1) % 3
                        } else if (dragAmount > 34f && covers.size > 1) {
                            activeCard = (activeCard - 1 + covers.size) % covers.size
                            stage = (stage + 1) % 3
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectVerticalDragGestures { _, dragAmount ->
                        if (dragAmount < -40f) enterApp()
                    }
                },
        ) {
            // ── Exact Ref 5 Viewfinder Frame: 4 corner L-brackets + left/right midpoint ticks ──
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
            ) {
                val stroke = 1.15.dp.toPx()
                val arm = 18.dp.toPx()
                val tick = 9.dp.toPx()
                val w = size.width
                val h = size.height
                // Top-left L
                drawLine(frameInk, Offset(0f, 0f), Offset(arm, 0f), stroke)
                drawLine(frameInk, Offset(0f, 0f), Offset(0f, arm), stroke)
                // Top-right L
                drawLine(frameInk, Offset(w, 0f), Offset(w - arm, 0f), stroke)
                drawLine(frameInk, Offset(w, 0f), Offset(w, arm), stroke)
                // Bottom-left L
                drawLine(frameInk, Offset(0f, h), Offset(arm, h), stroke)
                drawLine(frameInk, Offset(0f, h), Offset(0f, h - arm), stroke)
                // Bottom-right L
                drawLine(frameInk, Offset(w, h), Offset(w - arm, h), stroke)
                drawLine(frameInk, Offset(w, h), Offset(w, h - arm), stroke)
                // Left & right center crosshairs `├` `┤`
                val midY = h * 0.5f
                drawLine(frameInk, Offset(0f, midY), Offset(tick, midY), stroke)
                drawLine(frameInk, Offset(0f, midY - 6.dp.toPx()), Offset(0f, midY + 6.dp.toPx()), stroke)
                drawLine(frameInk, Offset(w - tick, midY), Offset(w, midY), stroke)
                drawLine(frameInk, Offset(w, midY - 6.dp.toPx()), Offset(w, midY + 6.dp.toPx()), stroke)
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 32.dp, vertical = 28.dp),
            ) {
                // ── Top Viewfinder Row: `LOBO` left · crisp hollow `▷` play outline right ──
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                ) {
                    Text(
                        text = "LOBO",
                        color = pureInk.copy(alpha = 0.85f),
                        fontFamily = Kinetic.Mono,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 2.4.sp,
                    )
                    // Exact hollow wireframe triangle `▷` from Ref 5 (tapping enters immediately!)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(30.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { enterApp() },
                    ) {
                        Canvas(Modifier.size(13.dp)) {
                            val p = Path().apply {
                                moveTo(size.width * 0.14f, size.height * 0.08f)
                                lineTo(size.width * 0.92f, size.height * 0.5f)
                                lineTo(size.width * 0.14f, size.height * 0.92f)
                                close()
                            }
                            drawPath(
                                path = p,
                                color = pureInk.copy(alpha = 0.85f),
                                style = Stroke(width = 1.25.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                            )
                        }
                    }
                }

                // ── Center Stage: Pure Clean Text-Free Rounded Artwork Cards (Exact Ref 5 3-Phase Morph!) ──
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .graphicsLayer {
                            if (parallaxOn) {
                                val closeness = (1f / pose.eyeDistanceNorm.coerceIn(0.65f, 1.40f))
                                translationX = pose.x * 18.dp.toPx() * closeness
                                translationY = pose.y * 14.dp.toPx() * closeness
                                rotationY = -(pose.headX + pose.headYaw * 0.5f) * 11f * closeness
                                rotationX = (pose.headY + pose.headPitch * 0.45f) * 9f * closeness
                                rotationZ = (-pose.headRollDeg * 0.32f).coerceIn(-8f, 8f)
                                val zs = (1f + pose.z * 0.16f).coerceIn(0.88f, 1.20f)
                                scaleX = zs
                                scaleY = zs
                                cameraDistance = (11f * pose.eyeDistanceNorm.coerceIn(0.65f, 1.40f)) * this.density
                            }
                        },
                ) {
                    val count = covers.size.coerceAtMost(9)
                    if (count > 0) {
                        val ordered = (0 until count).map { i -> (activeCard + i) % covers.size }

                        // Render back-to-front so hero card sits cleanly on top
                        ordered.reversed().forEachIndexed { revIdx, realIdx ->
                            androidx.compose.runtime.key(realIdx) {
                                val rank = count - 1 - revIdx // 0 = frontmost center hero, 1..8 = surrounding
                                val cover = covers[realIdx]

                                // Exact Ref 5 coordinates for each of the 3 morph phases
                                val targetX = when (stage) {
                                    0 -> 0.dp // Stage 0: clean single centered portrait card!
                                    1 -> when (rank) { // Stage 1: tight overlapping 3D perspective deck
                                        0 -> 0.dp
                                        1 -> (-34).dp
                                        2 -> 34.dp
                                        3 -> (-68).dp
                                        4 -> 68.dp
                                        5 -> (-100).dp
                                        6 -> 100.dp
                                        else -> 0.dp
                                    }
                                    else -> when (rank) { // Stage 2: dense 9-card overlapping mosaic cluster!
                                        0 -> 0.dp
                                        1 -> (-86).dp
                                        2 -> 86.dp
                                        3 -> (-76).dp
                                        4 -> 78.dp
                                        5 -> (-24).dp
                                        6 -> 32.dp
                                        7 -> (-108).dp
                                        else -> 108.dp
                                    }
                                }
                                val targetY = when (stage) {
                                    0 -> 0.dp
                                    1 -> (rank * 4).dp
                                    else -> when (rank) {
                                        0 -> 0.dp
                                        1 -> (-64).dp
                                        2 -> (-58).dp
                                        3 -> 68.dp
                                        4 -> 62.dp
                                        5 -> (-114).dp
                                        6 -> 110.dp
                                        7 -> 4.dp
                                        else -> (-6).dp
                                    }
                                }
                                val targetRotY = when (stage) {
                                    0 -> 0f
                                    1 -> when {
                                        rank == 0 -> 0f
                                        rank % 2 == 1 -> 28f
                                        else -> -28f
                                    }
                                    else -> when {
                                        rank == 0 -> 0f
                                        rank % 2 == 1 -> 9f
                                        else -> -9f
                                    }
                                }
                                val targetRotZ = when (stage) {
                                    0 -> 0f
                                    1 -> when {
                                        rank == 0 -> 0f
                                        rank % 2 == 1 -> -4f
                                        else -> 4f
                                    }
                                    else -> when (rank) {
                                        0 -> 0f
                                        1 -> -3.5f
                                        2 -> 3f
                                        3 -> 2.5f
                                        4 -> -3f
                                        else -> 0f
                                    }
                                }
                                val targetScale = when (stage) {
                                    0 -> if (rank == 0) 1f else 0.78f
                                    1 -> (1f - rank * 0.075f).coerceAtLeast(0.56f)
                                    else -> when {
                                        rank == 0 -> 0.78f
                                        rank <= 4 -> 0.60f
                                        else -> 0.48f
                                    }
                                }
                                val targetAlpha = when {
                                    rank == 0 -> 1f
                                    stage == 0 -> 0f // Truly single clean centered hero card in Phase 0!
                                    stage == 1 -> if (rank <= 6) (0.94f - rank * 0.10f).coerceAtLeast(0.28f) else 0f
                                    else -> (0.95f - rank * 0.05f).coerceAtLeast(0.55f)
                                }

                                val animX by animateDpAsState(targetX, Kinetic.morphSpring(), label = "vfx$realIdx")
                                val animY by animateDpAsState(targetY, Kinetic.morphSpring(), label = "vfy$realIdx")
                                val animRotY by animateFloatAsState(targetRotY, Kinetic.morphSpring(), label = "vfry$realIdx")
                                val animRotZ by animateFloatAsState(targetRotZ, Kinetic.morphSpring(), label = "vfrz$realIdx")
                                val animScale by animateFloatAsState(targetScale, Kinetic.morphSpring(), label = "vfsc$realIdx")
                                val animAlpha by animateFloatAsState(targetAlpha, tween(340), label = "vfa$realIdx")

                                if (animAlpha > 0.01f) {
                                    val cardShape = RoundedCornerShape(14.dp)
                                    // Pure clean full-bleed artwork (ZERO text/overlays on top of the cover!)
                                    Box(
                                        modifier = Modifier
                                            .offset(x = animX, y = animY)
                                            .size(width = 198.dp, height = 252.dp)
                                            .graphicsLayer {
                                                // Layered parallax depth per rank inside the pure-black viewfinder!
                                                val depthFactor = (1f - rank * 0.11f).coerceAtLeast(0.18f)
                                                if (parallaxOn) {
                                                    translationX = pose.x * 12.dp.toPx() * depthFactor
                                                    translationY = pose.y * 10.dp.toPx() * depthFactor
                                                }
                                                rotationY = animRotY
                                                rotationZ = animRotZ
                                                scaleX = animScale
                                                scaleY = animScale
                                                alpha = animAlpha
                                                cameraDistance = 11.5f * this.density
                                                shadowElevation = (22 - rank * 2).coerceAtLeast(4).dp.toPx()
                                                shape = cardShape
                                                clip = true
                                            }
                                            .background(Color(0xFF141418))
                                            .clickable(enabled = rank == 0 || stage == 2) {
                                                val hi = cover.homeItem
                                                if (hi != null) {
                                                    enterApp { openKineticHomeItem(navController, context, hi) }
                                                } else {
                                                    enterApp()
                                                }
                                            },
                                    ) {
                                        GlideImage(
                                            model = cover.imageUrl,
                                            contentDescription = cover.title,
                                            contentScale = ContentScale.Crop,
                                            loading = placeholder(R.drawable.placeholder),
                                            failure = placeholder(R.drawable.placeholder),
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        // Ultra-clean minimal black loading reticle while home feed hydrates
                        Box(
                            modifier = Modifier
                                .size(width = 198.dp, height = 252.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .border(0.9.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(14.dp)),
                        )
                    }
                }

                // ── Subtle Focused Cover Title + Clean Monochrome `START ▷` CTA ──
                val heroTitle = covers.getOrNull(activeCard.coerceIn(0, (covers.size - 1).coerceAtLeast(0)))?.title.orEmpty()
                if (heroTitle.isNotBlank()) {
                    Text(
                        text = heroTitle,
                        color = pureInk.copy(alpha = 0.72f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Normal,
                        letterSpacing = 0.1.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(14.dp))
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(pureInk)
                        .clickable { enterApp() }
                        .padding(horizontal = 32.dp, vertical = 12.dp),
                ) {
                    Text(
                        text = "START",
                        color = pureBg,
                        fontFamily = Kinetic.Mono,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 2.6.sp,
                    )
                    Spacer(Modifier.width(9.dp))
                    Canvas(Modifier.size(9.dp)) {
                        val p = Path().apply {
                            moveTo(0f, 0f)
                            lineTo(size.width, size.height * 0.5f)
                            lineTo(0f, size.height)
                            close()
                        }
                        drawPath(p, color = pureBg)
                    }
                }

                Spacer(Modifier.height(26.dp))

                // ── Exact Ref 5 Bottom Viewfinder Row: bordered 12-tick vertical box `[||||||||||||]` + `MOST PLAYED` ──
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                ) {
                    val litBars = ((stage + 1) * 4).coerceAtMost(12)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .border(0.85.dp, frameInk, RoundedCornerShape(2.dp))
                            .padding(horizontal = 5.dp, vertical = 3.5.dp),
                    ) {
                        for (b in 0 until 12) {
                            Box(
                                Modifier
                                    .width(1.6.dp)
                                    .height(8.dp)
                                    .background(if (b < litBars) pureInk.copy(alpha = 0.88f) else pureInk.copy(alpha = 0.22f)),
                            )
                        }
                    }
                    Text(
                        text = "MOST PLAYED",
                        color = pureInk.copy(alpha = 0.58f),
                        fontFamily = Kinetic.Mono,
                        fontSize = 9.sp,
                        letterSpacing = 1.6.sp,
                    )
                }
            }
        }
    }
}

internal fun openKineticHomeItem(navController: NavController, context: android.content.Context, item: HomeItem) {
    when (item) {
        is HomeItem.Artist -> navController.navigate(artistRoute(item.name, item.id))
        is HomeItem.Album -> navController.navigate(albumRoute(item.name, item.artists, item.id))
        is HomeItem.Playlist -> {
            if (item.id == Api.HomeCache.LIKED_SONGS_ID) {
                navController.navigate(Routes.Liked.route)
            } else if (item.id.isNotBlank()) {
                navController.navigate(playlistRoute(item.id, item.name))
            }
        }
        is HomeItem.Song -> {
            val s = item.song
            Graph.currentSongState.updateQueue(listOf(s))
            SongPlayer.playSong(s.url, context, songs = listOf(s))
            Graph.currentSongState.updateSongState(s.coverUri, s.title, s.singer, true, s.id, 0, s.album)
        }
        is HomeItem.Show -> {
            if (item.isEpisode) navController.navigate(episodeRoute(item.id, item.name))
            else navController.navigate(showRoute(item.id, item.name))
        }
    }
}
