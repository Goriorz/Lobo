package com.music.spotui.ui.kinetic

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import app.myspoti.engine.R
import com.bumptech.glide.integration.compose.ExperimentalGlideComposeApi
import com.bumptech.glide.integration.compose.GlideImage
import com.bumptech.glide.integration.compose.placeholder
import com.music.spotui.band.LoboBandManager
import com.music.spotui.data.api.LyricsApi
import com.music.spotui.data.preferences.EqualizerPref
import com.music.spotui.di.Graph
import com.music.spotui.di.Haptics
import com.music.spotui.di.LocalRepeat
import com.music.spotui.di.SongPlayer
import com.music.spotui.jam.LoboJamManager
import com.music.spotui.ui.immersive.immersiveRgbDotWave
import com.music.spotui.ui.look.LocalSpatialParallax
import com.music.spotui.ui.navigation.PlayerSheet
import com.music.spotui.ui.navigation.Routes
import com.music.spotui.ui.navigation.TabReselect
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * **Lobo Kinetic 3D Shell**:
 * - Minimalist 3-Tab floating capsule dock (**Home · Search · Library** — Lobo Band kept cleanly out of nav!).
 * - Floating 3D-tilt Mini Player capsule with horizontal swipe skip + upward drag into Full Player.
 * - Full-Screen **DISC™ 3D Jewel Case + Dot-Matrix Waveform + Dolby Atmos** Player overlay.
 * - Interactive **Viewfinder Landing Overlay** on cold launch (Ref 5).
 */
@Composable
fun KineticShell(navController: NavHostController) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { KineticPref.ensureLoaded(context) }

    val backEntry by navController.currentBackStackEntryAsState()
    val route = backEntry?.destination?.route.orEmpty()
    val hideChrome = route == Routes.Player.route || route == Routes.Queue.route
    val pose = LocalSpatialParallax.current

    Box(Modifier.fillMaxSize()) {
        if (!hideChrome) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .graphicsLayer {
                        if (KineticPref.parallax3d && pose.active) {
                            translationX = pose.x * 5.dp.toPx()
                            translationY = pose.y * 3.5.dp.toPx()
                        }
                    }
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                KineticMiniPlayer()
                KineticBottomDock(navController, currentRoute = route)
            }
        }
        KineticPlayerOverlay(navController)
        KineticLandingOverlay(navController)
    }
}

private data class KineticTabItem(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector,
)

/**
 * Ultra-clean 3-tab floating studio capsule dock (Ref 6 AWSMD pill switcher style — Home / Search / Library).
 */
@Composable
private fun KineticBottomDock(navController: NavHostController, currentRoute: String) {
    val tabs = remember {
        listOf(
            KineticTabItem(Routes.Home.route, Routes.Home.labelRes, Icons.Rounded.Home),
            KineticTabItem(Routes.Search.route, Routes.Search.labelRes, Icons.Rounded.Search),
            KineticTabItem(Routes.Library.route, Routes.Library.labelRes, Icons.Rounded.LibraryMusic),
        )
    }
    val tabRoutes = remember(tabs) { tabs.map { it.route }.toSet() }
    val selectedTab = rememberSaveable { mutableStateOf(Routes.Home.route) }
    if (currentRoute in tabRoutes) {
        selectedTab.value = currentRoute
    }
    val activeIdx = tabs.indexOfFirst { it.route == selectedTab.value }.coerceAtLeast(0)
    val shape = RoundedCornerShape(50)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp)
            .clip(shape)
            .background(Kinetic.SurfaceGlass)
            .border(Kinetic.BorderWidth, Kinetic.StrongBorder, shape)
            .padding(4.dp),
    ) {
        val slotW = maxWidth / tabs.size
        val indicatorX by animateDpAsState(
            targetValue = slotW * activeIdx,
            animationSpec = Kinetic.morphSpring(),
            label = "kineticDockPill",
        )
        Box(
            Modifier
                .offset(x = indicatorX)
                .width(slotW)
                .fillMaxHeight()
                .clip(shape)
                .background(Kinetic.PillActiveBg),
        )

        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            tabs.forEachIndexed { idx, tab ->
                val selected = idx == activeIdx
                val tint = if (selected) Kinetic.PillActiveFg else Kinetic.Muted
                val scale by animateFloatAsState(
                    targetValue = if (selected) 1.05f else 0.96f,
                    animationSpec = Kinetic.spatialSpring(),
                    label = "ktabScale$idx",
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            Haptics.click()
                            if (tab.route == selectedTab.value) {
                                if (currentRoute != tab.route) {
                                    if (!navController.popBackStack(tab.route, inclusive = false)) {
                                        navController.navigate(tab.route) {
                                            popUpTo(navController.graph.findStartDestination().id) { saveState = false }
                                            launchSingleTop = true
                                        }
                                    }
                                }
                                TabReselect.emit(tab.route)
                            } else {
                                selectedTab.value = tab.route
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = tab.route != Routes.Home.route
                                }
                            }
                        },
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = stringResource(tab.labelRes),
                        tint = tint,
                        modifier = Modifier
                            .size(20.dp)
                            .graphicsLayer { scaleX = scale; scaleY = scale },
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(tab.labelRes),
                        color = tint,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
private fun KineticMiniPlayer() {
    val title = Graph.currentSongState.title.value
    if (title.isBlank()) return
    val singer = Graph.currentSongState.singer.value
    val cover = Graph.currentSongState.coverUri.value
    val playing = Graph.currentSongState.playingState.value

    val scope = rememberCoroutineScope()
    val dragX = remember { Animatable(0f) }
    val shape = RoundedCornerShape(20.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                translationX = dragX.value
                rotationY = (dragX.value / 18f).coerceIn(-12f, 12f)
                cameraDistance = 12f * this.density
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        val dx = dragX.value
                        scope.launch {
                            if (dx < -120f) {
                                Haptics.click()
                                SongPlayer.next()
                            } else if (dx > 120f) {
                                Haptics.click()
                                SongPlayer.previous()
                            }
                            dragX.animateTo(0f, Kinetic.spatialSpring())
                        }
                    },
                    onDragCancel = {
                        scope.launch { dragX.animateTo(0f, Kinetic.spatialSpring()) }
                    },
                    onHorizontalDrag = { change, amount ->
                        change.consume()
                        scope.launch { dragX.snapTo((dragX.value + amount * 0.72f).coerceIn(-210f, 210f)) }
                    },
                )
            }
            .clip(shape)
            .background(Kinetic.SurfaceGlass)
            .border(Kinetic.BorderWidth, Kinetic.StrongBorder, shape)
            .immersiveRgbDotWave(triggerKey = "$title|$playing", cornerRadius = 20.dp, intensity = 0.7f)
            .clickable {
                Haptics.click()
                PlayerSheet.show()
            }
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            GlideImage(
                model = cover,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                loading = placeholder(R.drawable.placeholder),
                failure = placeholder(R.drawable.placeholder),
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Kinetic.SurfaceRaised),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = Kinetic.Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(singer, color = Kinetic.Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(8.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Kinetic.PillActiveBg)
                    .clickable {
                        Haptics.click()
                        if (playing) SongPlayer.pause() else SongPlayer.play()
                    },
            ) {
                Icon(
                    imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (playing) "Pause" else "Play",
                    tint = Kinetic.PillActiveFg,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(4.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable {
                        Haptics.click()
                        SongPlayer.next()
                    },
            ) {
                Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = Kinetic.Ink, modifier = Modifier.size(22.dp))
            }
        }
    }
}

@Composable
private fun KineticPlayerOverlay(navController: NavHostController) {
    val open by PlayerSheet.open
    BackHandler(enabled = open) { PlayerSheet.close() }

    AnimatedVisibility(
        visible = open,
        enter = slideInVertically(Kinetic.morphSpring()) { (it * 0.25f).toInt() } +
            scaleIn(initialScale = 0.90f, animationSpec = Kinetic.morphSpring()) +
            fadeIn(tween(240)),
        exit = slideOutVertically(tween(260)) { (it * 0.22f).toInt() } +
            scaleOut(targetScale = 0.92f, animationSpec = tween(260)) +
            fadeOut(tween(220)),
    ) {
        KineticPlayerContent(navController)
    }
}

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
private fun KineticPlayerContent(navController: NavHostController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pose = LocalSpatialParallax.current

    val title = Graph.currentSongState.title.value
    val singer = Graph.currentSongState.singer.value
    val album = Graph.currentSongState.album.value
    val cover = Graph.currentSongState.coverUri.value
    val playing = Graph.currentSongState.playingState.value
    val shuffle = Graph.currentSongState.shuffle.value
    val repeatMode by SongPlayer.repeatMode
    val np by SongPlayer.nowPlaying
    val liked = Graph.currentSongState.likeState.value
    val jamState by LoboJamManager.state.collectAsState()
    val atmosOn = EqualizerPref.dolbyAtmos

    var posMs by remember { mutableLongStateOf(0L) }
    var durMs by remember { mutableLongStateOf(0L) }
    var seeking by remember { mutableStateOf(false) }
    var seekFraction by remember { mutableFloatStateOf(0f) }
    var showLyrics by remember { mutableStateOf(false) }
    var lyricsLines by remember { mutableStateOf<List<Pair<Long, String>>>(emptyList()) }
    var lyricsLoading by remember { mutableStateOf(false) }
    var pulsePhase by remember { mutableFloatStateOf(0f) }

    val dismissY = remember { Animatable(0f) }
    val cardDragX = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        while (true) {
            if (!seeking) {
                posMs = SongPlayer.getCurrentPosition().coerceAtLeast(0L)
                durMs = SongPlayer.getDuration().coerceAtLeast(0L)
            }
            if (playing) pulsePhase = (pulsePhase + 0.22f) % 628f
            delay(180)
        }
    }

    LaunchedEffect(showLyrics, np.uri, title) {
        if (!showLyrics || title.isBlank()) return@LaunchedEffect
        lyricsLoading = true
        val trackId = np.uri.substringAfterLast(':')
        val fetched = runCatching {
            val req = SongPlayer.currentLyricsTrack() ?: LyricsApi.Track(
                trackId = trackId,
                title = title,
                artist = singer,
                album = album,
                durationMs = durMs,
                coverUrl = cover,
            )
            LyricsApi.fetch(req)
        }.getOrNull()
        lyricsLines = fetched?.lines?.map { it.timeMs to it.text }.orEmpty()
        lyricsLoading = false
    }

    val liveFraction = if (seeking) seekFraction else if (durMs > 0L) (posMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f) else 0f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .offset { IntOffset(0, dismissY.value.roundToInt()) }
            .background(Kinetic.Bg)
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        scope.launch {
                            if (dismissY.value > 200f) {
                                PlayerSheet.close()
                                dismissY.snapTo(0f)
                            } else {
                                dismissY.animateTo(0f, Kinetic.morphSpring())
                            }
                        }
                    },
                    onDragCancel = {
                        scope.launch { dismissY.animateTo(0f, Kinetic.morphSpring()) }
                    },
                    onVerticalDrag = { change, amount ->
                        if (amount > 0f || dismissY.value > 0f) {
                            change.consume()
                            scope.launch { dismissY.snapTo((dismissY.value + amount).coerceAtLeast(0f)) }
                        }
                    },
                )
            },
    ) {
        // Deep hollow-box wireframe behind the player reacting live to Eye Tracker!
        KineticCorridorBackground(scrollOffsetPx = { liveFraction * 420f })

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // ── Top Studio HUD: Close + Live Dolby Atmos Toggle + Lobo Jam ──
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                KineticIconButton(
                    icon = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Close",
                    size = 40.dp,
                    onClick = { PlayerSheet.close() },
                )

                // Quick live Dolby Atmos Spatial pill!
                KineticPill(
                    text = if (atmosOn) "ATMOS · ${EqualizerPref.dolbyAtmosMode.label.uppercase()}" else "DOLBY ATMOS",
                    selected = atmosOn,
                    icon = Icons.Rounded.SurroundSound,
                    accentDot = if (atmosOn) Kinetic.Accent else null,
                    onClick = { EqualizerPref.setDolbyAtmos(context, !atmosOn) },
                )

                KineticIconButton(
                    icon = Icons.Rounded.Groups,
                    contentDescription = "Lobo Jam",
                    size = 40.dp,
                    tint = if (jamState.isConnected) Kinetic.Accent else Kinetic.Ink,
                    onClick = { LoboJamManager.openSheet() },
                )
            }

            // ── Center Stage: 3D Polycarbonate CD Jewel Case (Ref 3) OR Synced Lyrics ──
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(vertical = 14.dp),
            ) {
                Crossfade(targetState = showLyrics, animationSpec = tween(260), label = "kineticPlayerStage") { lyricsOpen ->
                    if (lyricsOpen) {
                        KineticCard(
                            containerColor = Kinetic.SurfaceGlass,
                            cornerRadius = 22.dp,
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            val listState = rememberLazyListState()
                            val activeIdx = remember(posMs, lyricsLines) {
                                lyricsLines.indexOfLast { it.first <= posMs }.coerceAtLeast(-1)
                            }
                            LaunchedEffect(activeIdx) {
                                if (activeIdx >= 0) runCatching { listState.animateScrollToItem((activeIdx - 2).coerceAtLeast(0)) }
                            }
                            if (lyricsLoading) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text("LOADING LYRICS…", color = Kinetic.Muted, fontFamily = Kinetic.Mono, fontSize = 11.sp, letterSpacing = 1.2.sp)
                                }
                            } else if (lyricsLines.isEmpty()) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text("NO SYNCED LYRICS", color = Kinetic.Muted, fontFamily = Kinetic.Mono, fontSize = 11.sp, letterSpacing = 1.2.sp)
                                }
                            } else {
                                LazyColumn(
                                    state = listState,
                                    contentPadding = PaddingValues(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxSize(),
                                ) {
                                    itemsIndexed(lyricsLines) { idx, (ts, line) ->
                                        val isNow = idx == activeIdx
                                        Text(
                                            text = line.ifBlank { "—" },
                                            color = if (isNow) Kinetic.Ink else Kinetic.Muted.copy(alpha = 0.55f),
                                            fontSize = if (isNow) 22.sp else 16.sp,
                                            fontWeight = if (isNow) FontWeight.Bold else FontWeight.Normal,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { if (ts > 0L) SongPlayer.seekTo(ts) }
                                                .padding(vertical = 4.dp),
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        val playScale by animateFloatAsState(
                            targetValue = if (playing) 1f else 0.90f,
                            animationSpec = Kinetic.morphSpring(),
                            label = "jewelPlayScale",
                        )
                        val shape = RoundedCornerShape(18.dp)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth(0.84f)
                                .aspectRatio(1f)
                                .pointerInput(Unit) {
                                    detectHorizontalDragGestures(
                                        onDragEnd = {
                                            val dx = cardDragX.value
                                            scope.launch {
                                                if (dx < -130f) {
                                                    Haptics.click()
                                                    SongPlayer.next()
                                                } else if (dx > 130f) {
                                                    Haptics.click()
                                                    SongPlayer.previous()
                                                }
                                                cardDragX.animateTo(0f, Kinetic.morphSpring())
                                            }
                                        },
                                        onDragCancel = {
                                            scope.launch { cardDragX.animateTo(0f, Kinetic.morphSpring()) }
                                        },
                                        onHorizontalDrag = { change, amount ->
                                            change.consume()
                                            scope.launch { cardDragX.snapTo((cardDragX.value + amount * 0.85f).coerceIn(-250f, 250f)) }
                                        },
                                    )
                                }
                                .graphicsLayer {
                                    val dx = cardDragX.value
                                    translationX = dx + if (KineticPref.parallax3d) pose.x * 18.dp.toPx() else 0f
                                    translationY = if (KineticPref.parallax3d) pose.y * 15.dp.toPx() else 0f
                                    rotationY = (dx / 15f).coerceIn(-18f, 18f) + if (KineticPref.parallax3d) pose.x * 15f else 0f
                                    rotationX = if (KineticPref.parallax3d) -pose.y * 12.5f else 0f
                                    val sc = playScale * (1f + if (KineticPref.parallax3d) pose.z * 0.08f else 0f)
                                    scaleX = sc
                                    scaleY = sc
                                    cameraDistance = 10.5f * this.density
                                    shadowElevation = 22.dp.toPx()
                                    this.shape = shape
                                    clip = true
                                }
                                .background(Kinetic.Surface)
                                .kineticJewelSheen(cornerRadius = 18.dp, focus = 1f)
                                .immersiveRgbDotWave(triggerKey = "$title|$playing", cornerRadius = 18.dp, intensity = 0.9f),
                        ) {
                            GlideImage(
                                model = cover,
                                contentDescription = title,
                                contentScale = ContentScale.Crop,
                                loading = placeholder(R.drawable.placeholder),
                                failure = placeholder(R.drawable.placeholder),
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }

            // ── Track Info + Like ──
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = title.ifBlank { "No Track" },
                        color = Kinetic.Ink,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (album.isNotBlank()) "$singer · $album" else singer,
                        color = Kinetic.Muted,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(10.dp))
                KineticIconButton(
                    icon = if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Like",
                    size = 40.dp,
                    tint = if (liked) Kinetic.ElectricCrimson else Kinetic.Ink,
                    onClick = {
                        val next = !liked
                        Graph.currentSongState.updateLikeState(next)
                        if (np.uri.isNotBlank()) SongPlayer.setSaved(np.uri, next)
                    },
                )
            }

            Spacer(Modifier.height(14.dp))

            // ── Ref 3 DISC™ Signature Dot-Matrix Waveform Scrubber ──
            DotMatrixWaveformScrubber(
                fraction = liveFraction,
                playing = playing,
                pulsePhase = pulsePhase,
                onSeekStart = { f -> seeking = true; seekFraction = f },
                onSeekChange = { f -> seekFraction = f },
                onSeekEnd = { f ->
                    seeking = false
                    if (durMs > 0L) SongPlayer.seekTo((f * durMs).toLong())
                },
            )
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            ) {
                Text(
                    text = formatKineticMs(if (seeking) (seekFraction * durMs).toLong() else posMs),
                    color = Kinetic.Muted,
                    fontFamily = Kinetic.Mono,
                    fontSize = 11.sp,
                )
                Text(
                    text = formatKineticMs(durMs),
                    color = Kinetic.Muted,
                    fontFamily = Kinetic.Mono,
                    fontSize = 11.sp,
                )
            }

            Spacer(Modifier.height(14.dp))

            // ── Minimal Circular Studio Transport Controls (Ref 3) ──
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                KineticIconButton(
                    icon = Icons.Rounded.Shuffle,
                    contentDescription = "Shuffle",
                    size = 40.dp,
                    tint = if (shuffle) Kinetic.Accent else Kinetic.Muted,
                    onClick = {
                        val next = !shuffle
                        Graph.currentSongState.shuffle.value = next
                        SongPlayer.setShuffle(next)
                    },
                )
                KineticIconButton(
                    icon = Icons.Rounded.SkipPrevious,
                    contentDescription = "Previous",
                    size = 48.dp,
                    onClick = { SongPlayer.previous() },
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(Kinetic.PillActiveBg)
                        .clickable {
                            Haptics.click()
                            if (playing) SongPlayer.pause() else SongPlayer.play()
                        },
                ) {
                    Icon(
                        imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (playing) "Pause" else "Play",
                        tint = Kinetic.PillActiveFg,
                        modifier = Modifier.size(32.dp),
                    )
                }
                KineticIconButton(
                    icon = Icons.Rounded.SkipNext,
                    contentDescription = "Next",
                    size = 48.dp,
                    onClick = { SongPlayer.next() },
                )
                val repIcon = if (repeatMode == LocalRepeat.ONCE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat
                KineticIconButton(
                    icon = repIcon,
                    contentDescription = "Repeat",
                    size = 40.dp,
                    tint = if (repeatMode != LocalRepeat.OFF) Kinetic.Accent else Kinetic.Muted,
                    onClick = { SongPlayer.cycleRepeat() },
                )
            }

            Spacer(Modifier.height(14.dp))

            // ── Bottom Studio Action Pills: Lyrics · EQ/Karaoke · Band · Queue ──
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                KineticPill(
                    text = "Lyrics",
                    selected = showLyrics,
                    icon = Icons.Rounded.Lyrics,
                    modifier = Modifier.weight(1f),
                    onClick = { showLyrics = !showLyrics },
                )
                KineticPill(
                    text = "EQ",
                    selected = EqualizerPref.enabled || EqualizerPref.vocalReduction > 0.01f,
                    icon = Icons.Rounded.Equalizer,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        PlayerSheet.close()
                        navController.navigate(Routes.Equalizer.route)
                    },
                )
                KineticPill(
                    text = "Band",
                    selected = false,
                    icon = Icons.Rounded.GraphicEq,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val activeSong = Graph.currentSongState.queue.value.firstOrNull { it.title == title }
                            ?: com.music.spotui.data.entity.SongsModel(
                                id = Graph.currentSongState.songId.value,
                                title = title,
                                singer = singer,
                                coverUri = cover,
                                url = np.uri,
                                album = album,
                                durationMs = durMs.toInt(),
                            )
                        LoboBandManager.sendSongToBand(activeSong)
                        PlayerSheet.close()
                    },
                )
                KineticPill(
                    text = "Queue",
                    selected = false,
                    icon = Icons.Rounded.QueueMusic,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        PlayerSheet.close()
                        navController.navigate(Routes.Queue.route)
                    },
                )
            }
        }
    }
}

/** Interactive Dot-Matrix Waveform Scrubber inspired by DISC™ Archive (Ref 3). */
@Composable
private fun DotMatrixWaveformScrubber(
    fraction: Float,
    playing: Boolean,
    pulsePhase: Float,
    onSeekStart: (Float) -> Unit,
    onSeekChange: (Float) -> Unit,
    onSeekEnd: (Float) -> Unit,
) {
    val activeCol = Kinetic.Accent
    val playedCol = Kinetic.Ink
    val idleCol = Kinetic.Hairline
    val bars = 42

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
            .pointerInput(Unit) {
                detectTapGestures { pos ->
                    val f = (pos.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    onSeekStart(f)
                    onSeekEnd(f)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { pos -> onSeekStart((pos.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)) },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        onSeekChange((change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f))
                    },
                    onDragEnd = { onSeekEnd(fraction) },
                    onDragCancel = { onSeekEnd(fraction) },
                )
            },
    ) {
        val w = size.width
        val h = size.height
        val colStep = w / bars
        val dotR = (colStep * 0.24f).coerceIn(1.6.dp.toPx(), 2.8.dp.toPx())
        val activeBar = (fraction * bars).toInt().coerceIn(0, bars - 1)

        for (i in 0 until bars) {
            // Deterministic musical waveform silhouette + subtle live dance when playing
            val env = 0.28f + 0.52f * abs(sin(i * 0.41 + 0.8)).toFloat() + 0.20f * abs(sin(i * 0.93)).toFloat()
            val dance = if (playing && i <= activeBar) 0.14f * sin(pulsePhase + i * 0.6).toFloat() else 0f
            val hFrac = (env + dance).coerceIn(0.18f, 1f)
            val dots = (hFrac * 5).roundToInt().coerceIn(1, 5)
            val cx = i * colStep + colStep * 0.5f
            val col = when {
                i == activeBar -> activeCol
                i < activeBar -> playedCol
                else -> idleCol
            }
            val spacing = h / 5.5f
            val topY = (h - (dots - 1) * spacing) * 0.5f
            for (d in 0 until dots) {
                drawCircle(
                    color = col,
                    radius = if (i == activeBar) dotR * 1.15f else dotR,
                    center = Offset(cx, topY + d * spacing),
                )
            }
        }
    }
}

private fun formatKineticMs(ms: Long): String {
    val total = (ms / 1000L).coerceAtLeast(0L)
    val m = total / 60L
    val s = total % 60L
    return String.format("%d:%02d", m, s)
}
