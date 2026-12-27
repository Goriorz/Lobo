package com.music.spotui.ui.kinetic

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.music.spotui.ui.look.SpatialParallaxPref
import com.music.spotui.ui.navigation.Routes
import com.music.spotui.ui.navigation.albumRoute
import com.music.spotui.ui.navigation.artistRoute
import com.music.spotui.ui.navigation.episodeRoute
import com.music.spotui.ui.navigation.playlistRoute
import com.music.spotui.ui.navigation.showRoute
import com.music.spotui.ui.viewmodel.HomeViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class LandingSpotlight(
    val title: String,
    val subtitle: String,
    val imageUrl: String,
    val homeItem: HomeItem? = null,
)

/**
 * **Kinetic Interactive Viewfinder Landing Page** (inspired by Pinterest Reference #5 — Kirill Epler):
 *
 * - Framed inside a crisp architectural camera viewfinder (L-corner brackets, side crosshairs,
 *   segmented phase bar `||||||||||`, live `EYE 3D` indicator).
 * - Displays your **most-listened / recent top picks** in a kinetic 3-stage 3D morphing stack:
 *   1. **Single Centered Hero Card**
 *   2. **3D Fanned Y-Rotated Perspective Deck**
 *   3. **Layered Editorial 3D Collage Cluster**
 * - Reacts live to **Zero-Lag 3D Eye/Face Tracking** (feels like peeking inside a hollow gallery box!).
 * - Press **`START ▷`** (or swipe up) for a continuous **Z-axis fly-through zoom** directly into Home!
 */
@OptIn(ExperimentalGlideComposeApi::class)
@Composable
fun KineticLandingOverlay(navController: NavController) {
    val context = LocalContext.current
    val vm: HomeViewModel = viewModel()
    val homeState by vm.home.collectAsState()
    val pose = LocalSpatialParallax.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        KineticPref.ensureLoaded(context)
        KineticLandingController.syncForLaunch(KineticPref.landingOnLaunch)
        vm.refreshIfStale()
    }

    // Collect top listened items from the user's live Home feed + currently playing track fallback
    val spotlights = remember(homeState, Graph.currentSongState.title.value, Graph.currentSongState.coverUri.value) {
        val out = mutableListOf<LandingSpotlight>()
        val res = homeState
        if (res is Response.Success) {
            val cleaned = res.data.sections.withoutPodcastShows().withoutDj()
            cleaned.flatMap { it.items }
                .filter { it.imageUrl.isNotBlank() }
                .distinctBy { it.name }
                .take(6)
                .forEach { item ->
                    val sub = when (item) {
                        is HomeItem.Artist -> "TOP ARTIST"
                        is HomeItem.Album -> item.artists.ifBlank { "FREQUENT ALBUM" }
                        is HomeItem.Playlist -> item.subtitle.ifBlank { "HEAVY ROTATION" }
                        is HomeItem.Song -> item.song.singer
                        is HomeItem.Show -> item.subtitle.ifBlank { "LISTENED" }
                    }
                    out += LandingSpotlight(item.name, sub, item.imageUrl, item)
                }
        }
        val curTitle = Graph.currentSongState.title.value
        val curCover = Graph.currentSongState.coverUri.value
        if (out.isEmpty() && curTitle.isNotBlank()) {
            out += LandingSpotlight(curTitle, Graph.currentSongState.singer.value.ifBlank { "NOW PLAYING" }, curCover)
        }
        if (out.isEmpty()) {
            out += LandingSpotlight("LOBO KINETIC 3D", "SPATIAL SOUND GALLERY", "")
        }
        out
    }

    var stage by remember { mutableIntStateOf(0) } // 0 = Hero, 1 = 3D Fan Deck, 2 = Editorial Collage
    var activeCard by remember { mutableIntStateOf(0) }
    val flyThrough = remember { Animatable(0f) }

    // Continuous kinetic morph cycle (Hero -> 3D Fanned Deck -> Editorial Collage -> Hero)
    LaunchedEffect(KineticLandingController.visible, spotlights.size) {
        if (!KineticLandingController.visible) return@LaunchedEffect
        flyThrough.snapTo(0f)
        while (KineticLandingController.visible) {
            delay(2_600L)
            stage = (stage + 1) % 3
            if (stage == 0 && spotlights.size > 1) {
                activeCard = (activeCard + 1) % spotlights.size
            }
        }
    }

    fun enterGallery(onAfter: (() -> Unit)? = null) {
        if (flyThrough.isRunning) return
        Haptics.click()
        scope.launch {
            flyThrough.animateTo(1f, tween(340))
            KineticLandingController.dismiss()
            onAfter?.invoke()
            flyThrough.snapTo(0f)
        }
    }

    AnimatedVisibility(
        visible = KineticLandingController.visible,
        enter = fadeIn(tween(260)),
        exit = scaleOut(targetScale = 1.24f, animationSpec = tween(320)) + fadeOut(tween(260)),
    ) {
        val bg = Kinetic.Bg
        val ink = Kinetic.Ink
        val muted = Kinetic.Muted
        val accent = Kinetic.Accent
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
                .background(bg)
                .pointerInput(spotlights.size) {
                    detectHorizontalDragGestures { _, dragAmount ->
                        if (dragAmount < -36f && spotlights.size > 1) {
                            activeCard = (activeCard + 1) % spotlights.size
                            stage = 1
                        } else if (dragAmount > 36f && spotlights.size > 1) {
                            activeCard = (activeCard - 1 + spotlights.size) % spotlights.size
                            stage = 1
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectVerticalDragGestures { _, dragAmount ->
                        if (dragAmount < -44f) enterGallery()
                    }
                },
        ) {
            // Deep hollow-box 3D wireframe behind the landing viewfinder
            KineticCorridorBackground(scrollOffsetPx = { stage * 140f + ft * 420f })

            // Viewfinder architectural frame: 4 L-brackets + midpoint side crosshairs (Ref 5)
            Canvas(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
            ) {
                val stroke = 1.3.dp.toPx()
                val arm = 18.dp.toPx()
                val frameCol = ink.copy(alpha = 0.48f)
                // Top-left bracket
                drawLine(frameCol, Offset(0f, 0f), Offset(arm, 0f), stroke)
                drawLine(frameCol, Offset(0f, 0f), Offset(0f, arm), stroke)
                // Top-right bracket
                drawLine(frameCol, Offset(size.width, 0f), Offset(size.width - arm, 0f), stroke)
                drawLine(frameCol, Offset(size.width, 0f), Offset(size.width, arm), stroke)
                // Bottom-left bracket
                drawLine(frameCol, Offset(0f, size.height), Offset(arm, size.height), stroke)
                drawLine(frameCol, Offset(0f, size.height), Offset(0f, size.height - arm), stroke)
                // Bottom-right bracket
                drawLine(frameCol, Offset(size.width, size.height), Offset(size.width - arm, size.height), stroke)
                drawLine(frameCol, Offset(size.width, size.height), Offset(size.width, size.height - arm), stroke)
                // Left & right midpoint tick crosshairs `-|` / `|-`
                val midY = size.height * 0.5f
                drawLine(frameCol, Offset(0f, midY), Offset(10.dp.toPx(), midY), stroke)
                drawLine(frameCol, Offset(size.width - 10.dp.toPx(), midY), Offset(size.width, midY), stroke)
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 28.dp, vertical = 28.dp),
            ) {
                // ── Top Viewfinder HUD ──
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                ) {
                    Column {
                        Text(
                            text = "LOBO · KINETIC 3D",
                            color = ink,
                            fontFamily = Kinetic.Mono,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.6.sp,
                        )
                        Text(
                            text = "MOST PLAYED ARCHIVE",
                            color = muted,
                            fontFamily = Kinetic.Mono,
                            fontSize = 9.sp,
                            letterSpacing = 1.2.sp,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        val modeTag = if (SpatialParallaxPref.faceLocked) "EYE 3D · LIVE" else if (Kinetic.isLight) "STUDIO LIGHT" else "OBSIDIAN"
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Kinetic.SurfaceGlass)
                                .border(Kinetic.BorderWidth, Kinetic.StrongBorder, RoundedCornerShape(50))
                                .clickable {
                                    Haptics.click()
                                    KineticPref.toggleThemeMode(context)
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Text(
                                text = modeTag,
                                color = if (SpatialParallaxPref.faceLocked) accent else ink,
                                fontFamily = Kinetic.Mono,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                            )
                        }
                    }
                }

                // ── Center Kinetic 3D Morphing Card Deck (Hero ↔ 3D Fan ↔ Collage) ──
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .graphicsLayer {
                            translationX = pose.x * 16.dp.toPx()
                            translationY = pose.y * 13.dp.toPx()
                            rotationY = pose.x * 11f
                            rotationX = -pose.y * 9f
                            val zs = 1f + pose.z * 0.08f
                            scaleX = zs
                            scaleY = zs
                            cameraDistance = 11f * this.density
                        },
                ) {
                    val count = spotlights.size.coerceAtMost(5)
                    val ordered = (0 until count).map { i -> (activeCard + i) % spotlights.size }

                    // Draw back-to-front so hero card sits cleanly on top
                    ordered.reversed().forEachIndexed { revIdx, realIdx ->
                        val rank = count - 1 - revIdx // 0 = front hero, 1..4 = behind
                        val spot = spotlights[realIdx]

                        // Target pose per morph stage (Ref 5)
                        val targetX = when (stage) {
                            0 -> (rank * 4).dp
                            1 -> when (rank) {
                                0 -> 0.dp
                                1 -> (-64).dp
                                2 -> 64.dp
                                3 -> (-110).dp
                                else -> 110.dp
                            }
                            else -> when (rank) {
                                0 -> (-26).dp
                                1 -> 58.dp
                                2 -> (-68).dp
                                3 -> 46.dp
                                else -> 0.dp
                            }
                        }
                        val targetY = when (stage) {
                            0 -> (rank * -6).dp
                            1 -> (rank * 8).dp
                            else -> when (rank) {
                                0 -> (-18).dp
                                1 -> (-56).dp
                                2 -> 56.dp
                                3 -> 68.dp
                                else -> (-78).dp
                            }
                        }
                        val targetRotY = when (stage) {
                            0 -> 0f
                            1 -> when (rank) {
                                0 -> 0f
                                1 -> 24f
                                2 -> -24f
                                3 -> 36f
                                else -> -36f
                            }
                            else -> if (rank % 2 == 0) 10f else -10f
                        }
                        val targetRotZ = when (stage) {
                            0 -> 0f
                            1 -> when (rank) {
                                0 -> 0f
                                1 -> -7f
                                2 -> 7f
                                3 -> -13f
                                else -> 13f
                            }
                            else -> when (rank) {
                                0 -> -3f
                                1 -> 5f
                                2 -> -6f
                                3 -> 4f
                                else -> 0f
                            }
                        }
                        val targetScale = when (stage) {
                            0 -> (1f - rank * 0.06f).coerceAtLeast(0.75f)
                            1 -> (1f - rank * 0.10f).coerceAtLeast(0.68f)
                            else -> if (rank == 0) 0.88f else 0.64f
                        }
                        val targetAlpha = when {
                            rank == 0 -> 1f
                            stage == 0 -> (0.55f - rank * 0.12f).coerceAtLeast(0.14f)
                            else -> (0.94f - rank * 0.10f).coerceAtLeast(0.55f)
                        }

                        val animX by animateDpAsState(targetX, Kinetic.morphSpring(), label = "lx$realIdx")
                        val animY by animateDpAsState(targetY, Kinetic.morphSpring(), label = "ly$realIdx")
                        val animRotY by animateFloatAsState(targetRotY, Kinetic.morphSpring(), label = "lry$realIdx")
                        val animRotZ by animateFloatAsState(targetRotZ, Kinetic.morphSpring(), label = "lrz$realIdx")
                        val animScale by animateFloatAsState(targetScale, Kinetic.morphSpring(), label = "lsc$realIdx")
                        val animAlpha by animateFloatAsState(targetAlpha, tween(340), label = "la$realIdx")

                        val cardShape = RoundedCornerShape(16.dp)
                        Box(
                            modifier = Modifier
                                .offset(x = animX, y = animY)
                                .size(width = 218.dp, height = 268.dp)
                                .graphicsLayer {
                                    rotationY = animRotY
                                    rotationZ = animRotZ
                                    scaleX = animScale
                                    scaleY = animScale
                                    alpha = animAlpha
                                    cameraDistance = 12f * this.density
                                    shadowElevation = (18 - rank * 3).coerceAtLeast(4).dp.toPx()
                                    shape = cardShape
                                    clip = true
                                }
                                .background(Kinetic.Surface)
                                .kineticJewelSheen(cornerRadius = 16.dp, focus = if (rank == 0) 1f else 0.4f)
                                .clickable {
                                    val hi = spot.homeItem
                                    if (hi != null) {
                                        enterGallery { openKineticHomeItem(navController, context, hi) }
                                    } else {
                                        enterGallery()
                                    }
                                },
                        ) {
                            if (spot.imageUrl.isNotBlank()) {
                                GlideImage(
                                    model = spot.imageUrl,
                                    contentDescription = spot.title,
                                    contentScale = ContentScale.Crop,
                                    loading = placeholder(R.drawable.placeholder),
                                    failure = placeholder(R.drawable.placeholder),
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Box(
                                    Modifier.fillMaxSize().background(
                                        Brush.linearGradient(listOf(accent.copy(alpha = 0.35f), Kinetic.SurfaceRaised)),
                                    ),
                                )
                            }
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            0f to Color.Transparent,
                                            0.55f to Color.Transparent,
                                            1f to Color.Black.copy(alpha = 0.82f),
                                        ),
                                    ),
                            )
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(14.dp),
                            ) {
                                Text(
                                    text = spot.subtitle.uppercase(),
                                    color = accent,
                                    fontFamily = Kinetic.Mono,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = spot.title,
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                // ── Active Spotlight Title + Segmented Indicator + START ▷ Button ──
                val hero = spotlights[activeCard.coerceIn(0, spotlights.lastIndex)]
                Text(
                    text = hero.title,
                    color = ink,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "FREQUENTLY PLAYED · TAP CARD OR START",
                    color = muted,
                    fontFamily = Kinetic.Mono,
                    fontSize = 10.sp,
                    letterSpacing = 1.2.sp,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(22.dp))

                // Prominent Kinetic START ▷ CTA
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Kinetic.PillActiveBg)
                        .clickable { enterGallery() }
                        .padding(horizontal = 36.dp, vertical = 14.dp),
                ) {
                    Text(
                        text = "START",
                        color = Kinetic.PillActiveFg,
                        fontFamily = Kinetic.Mono,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.5.sp,
                    )
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Start",
                        tint = accent,
                        modifier = Modifier.size(20.dp),
                    )
                }

                Spacer(Modifier.height(22.dp))

                // Bottom Viewfinder Bar: segmented ticks `||||||||||` + phase label (Ref 5)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                        val totalBars = 12
                        val lit = ((stage + 1) * 4).coerceAtMost(totalBars)
                        for (b in 0 until totalBars) {
                            Box(
                                Modifier
                                    .width(2.5.dp)
                                    .height(if (b < lit) 12.dp else 7.dp)
                                    .clip(RoundedCornerShape(1.dp))
                                    .background(if (b < lit) accent else Kinetic.Hairline),
                            )
                        }
                    }
                    val stageName = when (stage) {
                        0 -> "01 · FOCUS"
                        1 -> "02 · 3D DECK"
                        else -> "03 · COLLAGE"
                    }
                    Text(
                        text = stageName,
                        color = muted,
                        fontFamily = Kinetic.Mono,
                        fontSize = 10.sp,
                        letterSpacing = 1.2.sp,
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
