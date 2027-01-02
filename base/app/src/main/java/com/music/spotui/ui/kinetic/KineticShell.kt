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
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import com.music.spotui.data.entity.SongsModel
import com.music.spotui.data.preferences.EqualizerPref
import com.music.spotui.di.Graph
import com.music.spotui.di.Haptics
import com.music.spotui.di.LocalRepeat
import com.music.spotui.di.SongPlayer
import com.music.spotui.jam.LoboJamManager
import com.music.spotui.ui.look.LocalSpatialParallax
import com.music.spotui.ui.look.ParallaxTuning
import com.music.spotui.ui.look.SpatialZLayer
import com.music.spotui.ui.look.offAxisDynamicShadow
import com.music.spotui.ui.look.offAxisParallaxLayer
import com.music.spotui.ui.navigation.PlayerSheet
import com.music.spotui.ui.navigation.Routes
import com.music.spotui.ui.navigation.TabReselect
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * **Lobo Kinetic 3D Shell**:
 * - Minimalist 3-Tab floating monochrome capsule dock (**Home · Search · Library** — Band kept out of nav).
 * - Sleek swipeable monochrome Mini Player capsule.
 * - **EXACT Ref 3 (`DISC™ Archive`) Full Player**: pure pitch black void, centered **interactive 360°
 *   draggable 3D polycarbonate CD jewel case** with `Drag to rotate` callout, centered crisp title,
 *   **high-density symmetrical fine dot-matrix waveform** (`60` columns), and **minimal monochrome
 *   circular transport controls**.
 * - **EXACT Ref 5 (`Kirill Epler`) Pure-Black Viewfinder Landing Page** on cold launch.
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
                    .offAxisParallaxLayer(
                        layer = SpatialZLayer.FOREGROUND_WIDGET,
                        cornerRadius = 28.dp,
                        depthMultiplier = 0.28f,
                        shadowAlpha = 0.22f,
                        enabled = KineticPref.parallax3d && pose.active,
                    )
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
 * Ultra-clean 3-tab floating monochrome studio capsule dock (Home · Search · Library).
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
            .height(54.dp)
            .clip(shape)
            .background(Kinetic.SurfaceGlass)
            .border(Kinetic.BorderWidth, Kinetic.Hairline, shape)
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
                    targetValue = if (selected) 1.03f else 0.96f,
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
                            if (PlayerSheet.open.value) PlayerSheet.close()
                            if (tab.route == selectedTab.value) {
                                if (currentRoute != tab.route) {
                                    // Exiting a sub-page (Artist/Album/Playlist/Settings) back to this tab's root:
                                    // NEVER emit TabReselect on the 1st tap so Home keeps its exact scroll spot!
                                    if (!navController.popBackStack(tab.route, inclusive = false)) {
                                        navController.navigate(tab.route) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                inclusive = false
                                                saveState = false
                                            }
                                            launchSingleTop = true
                                        }
                                    }
                                } else {
                                    // Already on the root tab (2nd tap): smooth scroll back to top
                                    TabReselect.emit(tab.route)
                                }
                            } else {
                                selectedTab.value = tab.route
                                if (tab.route == Routes.Home.route) {
                                    // Always exit cleanly to Home root (never trapped on an old sub-page!)
                                    if (!navController.popBackStack(Routes.Home.route, inclusive = false)) {
                                        navController.navigate(Routes.Home.route) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                inclusive = false
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = false
                                        }
                                    }
                                } else {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            }
                        },
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = stringResource(tab.labelRes),
                        tint = tint,
                        modifier = Modifier
                            .size(18.dp)
                            .graphicsLayer { scaleX = scale; scaleY = scale },
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(tab.labelRes),
                        color = tint,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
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
    val shape = RoundedCornerShape(16.dp)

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
                            if (dx < -115f) {
                                Haptics.click()
                                SongPlayer.next()
                            } else if (dx > 115f) {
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
            .border(Kinetic.BorderWidth, Kinetic.Hairline, shape)
            .clickable {
                Haptics.click()
                PlayerSheet.show()
            }
            .padding(horizontal = 10.dp, vertical = 7.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            GlideImage(
                model = cover,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                loading = placeholder(R.drawable.placeholder),
                failure = placeholder(R.drawable.placeholder),
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Kinetic.SurfaceRaised),
            )
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = Kinetic.Ink, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(singer, color = Kinetic.Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(8.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Kinetic.SurfaceRaised)
                    .border(Kinetic.BorderWidth, Kinetic.Hairline, CircleShape)
                    .clickable {
                        Haptics.click()
                        if (playing) SongPlayer.pause() else SongPlayer.play()
                    },
            ) {
                Icon(
                    imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (playing) "Pause" else "Play",
                    tint = Kinetic.Ink,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(4.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .clickable {
                        Haptics.click()
                        SongPlayer.next()
                    },
            ) {
                Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = Kinetic.Muted, modifier = Modifier.size(20.dp))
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
        enter = slideInVertically(Kinetic.morphSpring()) { (it * 0.22f).toInt() } +
            scaleIn(initialScale = 0.92f, animationSpec = Kinetic.morphSpring()) +
            fadeIn(tween(240)),
        exit = slideOutVertically(tween(240)) { (it * 0.20f).toInt() } +
            scaleOut(targetScale = 0.94f, animationSpec = tween(240)) +
            fadeOut(tween(200)),
    ) {
        KineticPlayerContent(navController)
    }
}

/**
 * **EXACT Ref 3 (`DISC™ Archive`) Full-Screen Player**:
 * Pure pitch black `#000000` (or Studio Light `#E6E6E8`), zero distracting background noise,
 * centered **360° interactive rotatable 3D CD Jewel Case** with `Drag to rotate` hairline callout,
 * centered editorial title + artist metadata, **60-column fine symmetrical dot-matrix waveform**,
 * and **minimal monochrome circular transport buttons**!
 */
@Composable
private fun KineticPlayerContent(navController: NavHostController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pose = LocalSpatialParallax.current
    val parallaxOn = KineticPref.parallax3d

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

    // Interactive 360° CD Jewel Case rotation state (Ref 3 signature!)
    val caseRotY = remember { Animatable(-12f) }
    val caseRotX = remember { Animatable(5f) }
    var isRotatingCase by remember { mutableStateOf(false) }

    val dismissY = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        while (true) {
            if (!seeking) {
                posMs = SongPlayer.getCurrentPosition().coerceAtLeast(0L)
                durMs = SongPlayer.getDuration().coerceAtLeast(0L)
            }
            if (playing) pulsePhase = (pulsePhase + 0.20f) % 628f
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
            .background(Kinetic.Bg),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp),
        ) {
            // ── Minimal Top Row (Swipe down here to dismiss) ──
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragEnd = {
                                scope.launch {
                                    if (dismissY.value > 150f) {
                                        PlayerSheet.close()
                                        dismissY.snapTo(0f)
                                    } else {
                                        dismissY.animateTo(0f, Kinetic.morphSpring())
                                    }
                                }
                            },
                            onDragCancel = { scope.launch { dismissY.animateTo(0f, Kinetic.morphSpring()) } },
                            onVerticalDrag = { change, amount ->
                                if (amount > 0f || dismissY.value > 0f) {
                                    change.consume()
                                    scope.launch { dismissY.snapTo((dismissY.value + amount).coerceAtLeast(0f)) }
                                }
                            },
                        )
                    },
            ) {
                KineticIconButton(
                    icon = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Close",
                    size = 38.dp,
                    onClick = { PlayerSheet.close() },
                )

                // Quiet monochrome Dolby Atmos toggle pill (zero neon!)
                KineticPill(
                    text = if (atmosOn) "ATMOS · ${EqualizerPref.dolbyAtmosMode.label.uppercase()}" else "DOLBY ATMOS",
                    selected = atmosOn,
                    icon = Icons.Rounded.SurroundSound,
                    onClick = { EqualizerPref.setDolbyAtmos(context, !atmosOn) },
                )

                KineticIconButton(
                    icon = Icons.Rounded.Groups,
                    contentDescription = "Lobo Jam",
                    size = 38.dp,
                    tint = if (jamState.isConnected) Kinetic.Ink else Kinetic.Muted,
                    onClick = { LoboJamManager.openSheet() },
                )
            }

            // ── Center Stage: Interactive 360° Draggable 3D CD Jewel Case (EXACT Ref 3!) OR Synced Lyrics ──
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(vertical = 10.dp),
            ) {
                Crossfade(targetState = showLyrics, animationSpec = tween(260), label = "discPlayerStage") { lyricsOpen ->
                    if (lyricsOpen) {
                        val listState = rememberLazyListState()
                        val activeIdx = remember(posMs, lyricsLines) {
                            lyricsLines.indexOfLast { it.first <= posMs }.coerceAtLeast(-1)
                        }
                        LaunchedEffect(activeIdx) {
                            if (activeIdx >= 0) runCatching { listState.animateScrollToItem((activeIdx - 2).coerceAtLeast(0)) }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(16.dp))
                                .background(Kinetic.Surface)
                                .border(Kinetic.BorderWidth, Kinetic.Hairline, RoundedCornerShape(16.dp)),
                        ) {
                            if (lyricsLoading) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text("LOADING LYRICS…", color = Kinetic.Muted, fontFamily = Kinetic.Mono, fontSize = 10.sp, letterSpacing = 1.4.sp)
                                }
                            } else if (lyricsLines.isEmpty()) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text("NO SYNCED LYRICS", color = Kinetic.Muted, fontFamily = Kinetic.Mono, fontSize = 10.sp, letterSpacing = 1.4.sp)
                                }
                            } else {
                                LazyColumn(
                                    state = listState,
                                    contentPadding = PaddingValues(20.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.fillMaxSize(),
                                ) {
                                    itemsIndexed(lyricsLines) { idx, (ts, line) ->
                                        val isNow = idx == activeIdx
                                        Text(
                                            text = line.ifBlank { "—" },
                                            color = if (isNow) Kinetic.Ink else Kinetic.Muted.copy(alpha = 0.45f),
                                            fontSize = if (isNow) 22.sp else 16.sp,
                                            fontWeight = if (isNow) FontWeight.SemiBold else FontWeight.Normal,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { if (ts > 0L) SongPlayer.seekTo(ts) }
                                                .padding(vertical = 3.dp),
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        val playScale by animateFloatAsState(
                            targetValue = if (playing) 1f else 0.93f,
                            animationSpec = Kinetic.morphSpring(),
                            label = "discPlayScale",
                        )
                        val hintAlpha by animateFloatAsState(
                            targetValue = if (isRotatingCase) 0f else 0.62f,
                            animationSpec = tween(220),
                            label = "dragHintAlpha",
                        )

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(width = 276.dp, height = 250.dp)
                                    .pointerInput(Unit) {
                                        detectDragGestures(
                                            onDragStart = { isRotatingCase = true },
                                            onDragEnd = {
                                                isRotatingCase = false
                                                scope.launch {
                                                    // Snap gracefully back to poised 3D showcase tilt
                                                    launch { caseRotY.animateTo(-12f, Kinetic.morphSpring()) }
                                                    launch { caseRotX.animateTo(5f, Kinetic.morphSpring()) }
                                                }
                                            },
                                            onDragCancel = {
                                                isRotatingCase = false
                                                scope.launch {
                                                    launch { caseRotY.animateTo(-12f, Kinetic.morphSpring()) }
                                                    launch { caseRotX.animateTo(5f, Kinetic.morphSpring()) }
                                                }
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                scope.launch {
                                                    caseRotY.snapTo((caseRotY.value + dragAmount.x * 0.45f).coerceIn(-180f, 180f))
                                                    caseRotX.snapTo((caseRotX.value - dragAmount.y * 0.32f).coerceIn(-48f, 48f))
                                                }
                                            },
                                        )
                                    },
                            ) {
                                DiscJewelCase3d(
                                    imageUrl = cover,
                                    contentDescription = title,
                                    lightShift = caseRotY.value / 45f,
                                    showDiscSpindle = true,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .offAxisDynamicShadow(
                                            zDp = SpatialZLayer.FOREGROUND_CARD.zDp,
                                            cornerRadius = 10.dp,
                                            shadowAlpha = 0.42f,
                                            enabled = parallaxOn && pose.active,
                                        )
                                        .graphicsLayer {
                                            var txPx = 0f
                                            var tyPx = 0f
                                            var ryParallax = 0f
                                            var rxParallax = 0f
                                            var rzParallax = 0f
                                            var zScale = 1f
                                            var camDist = 9.5f
                                            if (parallaxOn && pose.active) {
                                                val strength = pose.depthStrength.coerceIn(0.4f, 2.4f)
                                                val eyeZ = (ParallaxTuning.EYE_DISTANCE_NEUTRAL_DP / strength.coerceAtLeast(0.65f)) *
                                                    pose.eyeDistanceNorm.coerceIn(0.52f, 1.54f)
                                                val zVal = SpatialZLayer.FOREGROUND_CARD.zDp.value * strength.coerceIn(0.65f, 1.75f)
                                                val denom = (eyeZ - zVal).coerceAtLeast(135f)
                                                val projRatio = -zVal / denom
                                                val closeness = (1f / pose.eyeDistanceNorm.coerceIn(0.65f, 1.40f))
                                                val effYaw = pose.headX + pose.headYaw * ParallaxTuning.YAW_TILT_BLEND
                                                val effPitch = pose.headY + pose.headPitch * ParallaxTuning.PITCH_TILT_BLEND
                                                txPx = (projRatio * pose.headX * ParallaxTuning.MAX_HEAD_TRAVEL_DP).dp.toPx()
                                                tyPx = (projRatio * pose.headY * ParallaxTuning.MAX_HEAD_TRAVEL_DP * 0.85f).dp.toPx()
                                                ryParallax = -effYaw * 14.5f * closeness
                                                rxParallax = effPitch * 11.8f * closeness
                                                rzParallax = (-pose.headRollDeg * ParallaxTuning.ROLL_HORIZON_WEIGHT).coerceIn(-8.5f, 8.5f)
                                                zScale = (1f + (0.14f + (zVal / denom) * 0.90f) * pose.z * ParallaxTuning.Z_DISTANCE_ZOOM_GAIN)
                                                    .coerceIn(0.88f, 1.22f)
                                                camDist = 9.5f * pose.eyeDistanceNorm.coerceIn(0.64f, 1.42f)
                                            }
                                            translationX = txPx
                                            translationY = tyPx
                                            rotationY = caseRotY.value + ryParallax
                                            rotationX = caseRotX.value + rxParallax
                                            rotationZ = rzParallax
                                            val sc = playScale * zScale
                                            scaleX = sc
                                            scaleY = sc
                                            cameraDistance = camDist * this.density
                                            shadowElevation = 24.dp.toPx()
                                        },
                                )
                            }

                            Spacer(Modifier.height(16.dp))

                            // Exact Ref 3 delicate hairline "Drag to rotate" callout!
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.graphicsLayer { alpha = hintAlpha },
                            ) {
                                Box(Modifier.width(18.dp).height(0.75.dp).background(Kinetic.Muted))
                                Text(
                                    text = "Drag to rotate",
                                    color = Kinetic.Muted,
                                    fontSize = 11.sp,
                                    letterSpacing = 0.4.sp,
                                )
                                Box(Modifier.width(18.dp).height(0.75.dp).background(Kinetic.Muted))
                            }
                        }
                    }
                }
            }

            // ── Centered Crisp Editorial Track Info (EXACT Ref 3!) ──
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            ) {
                Text(
                    text = title.ifBlank { "No Track" },
                    color = Kinetic.Ink,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = (-0.5).sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                val meta = if (album.isNotBlank()) "$singer · $album" else singer
                Text(
                    text = meta,
                    color = Kinetic.Muted,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.height(18.dp))

            // ── High-Density Fine Symmetrical Dot-Matrix Waveform Scrubber (EXACT Ref 3!) ──
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = formatKineticMs(if (seeking) (seekFraction * durMs).toLong() else posMs),
                    color = Kinetic.Muted,
                    fontFamily = Kinetic.Mono,
                    fontSize = 10.sp,
                )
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
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = formatKineticMs(durMs),
                    color = Kinetic.Muted,
                    fontFamily = Kinetic.Mono,
                    fontSize = 10.sp,
                )
            }

            Spacer(Modifier.height(22.dp))

            // ── Minimal Monochrome Circular Transport Controls (EXACT Ref 3 `step_50`!) ──
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shuffle,
                    contentDescription = "Shuffle",
                    tint = if (shuffle) Kinetic.Ink else Kinetic.Subtle,
                    modifier = Modifier
                        .size(20.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            Haptics.click()
                            val next = !shuffle
                            Graph.currentSongState.shuffle.value = next
                            SongPlayer.setShuffle(next)
                        },
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    KineticIconButton(
                        icon = Icons.Rounded.SkipPrevious,
                        contentDescription = "Previous",
                        size = 48.dp,
                        onClick = { SongPlayer.previous() },
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .background(Kinetic.SurfaceRaised)
                            .border(1.dp, Kinetic.StrongBorder, CircleShape)
                            .clickable {
                                Haptics.click()
                                if (playing) SongPlayer.pause() else SongPlayer.play()
                            },
                    ) {
                        Icon(
                            imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (playing) "Pause" else "Play",
                            tint = Kinetic.Ink,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                    KineticIconButton(
                        icon = Icons.Rounded.SkipNext,
                        contentDescription = "Next",
                        size = 48.dp,
                        onClick = { SongPlayer.next() },
                    )
                }

                val repIcon = if (repeatMode == LocalRepeat.ONCE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat
                Icon(
                    imageVector = repIcon,
                    contentDescription = "Repeat",
                    tint = if (repeatMode != LocalRepeat.OFF) Kinetic.Ink else Kinetic.Subtle,
                    modifier = Modifier
                        .size(20.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            Haptics.click()
                            SongPlayer.cycleRepeat()
                        },
                )
            }

            Spacer(Modifier.height(18.dp))

            // ── Discreet Monochrome Bottom Strip (Lyrics · EQ · Band · Queue · Like — ZERO heavy pills!) ──
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceAround,
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
            ) {
                PlayerMicroAction(
                    icon = Icons.Rounded.Lyrics,
                    label = "Lyrics",
                    active = showLyrics,
                    onClick = { showLyrics = !showLyrics },
                )
                PlayerMicroAction(
                    icon = Icons.Rounded.Equalizer,
                    label = "EQ",
                    active = EqualizerPref.enabled || EqualizerPref.vocalReduction > 0.01f,
                    onClick = {
                        PlayerSheet.close()
                        navController.navigate(Routes.Equalizer.route)
                    },
                )
                PlayerMicroAction(
                    icon = Icons.Rounded.GraphicEq,
                    label = "Band",
                    active = false,
                    onClick = {
                        val activeSong = Graph.currentSongState.queue.value.firstOrNull { it.title == title }
                            ?: SongsModel(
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
                PlayerMicroAction(
                    icon = Icons.Rounded.QueueMusic,
                    label = "Queue",
                    active = false,
                    onClick = {
                        PlayerSheet.close()
                        navController.navigate(Routes.Queue.route)
                    },
                )
                PlayerMicroAction(
                    icon = if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    label = "Like",
                    active = liked,
                    activeTint = Kinetic.ElectricCrimson,
                    onClick = {
                        val next = !liked
                        Graph.currentSongState.updateLikeState(next)
                        if (np.uri.isNotBlank()) SongPlayer.setSaved(np.uri, next)
                    },
                )
            }
        }
    }
}

@Composable
private fun PlayerMicroAction(
    icon: ImageVector,
    label: String,
    active: Boolean,
    activeTint: Color = Kinetic.Ink,
    onClick: () -> Unit,
) {
    val tint = if (active) activeTint else Kinetic.Muted
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                Haptics.click()
                onClick()
            }
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
        Text(
            text = label,
            color = tint,
            fontSize = 9.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            letterSpacing = 0.3.sp,
        )
    }
}

/**
 * **High-Density Symmetrical Fine Dot-Matrix Waveform Scrubber** (EXACT Ref 3 `step_50` / `step_51`):
 * 60 crisp columns × up to 9 tiny monochrome dots centered vertically — pure white played, soft dim unplayed.
 */
@Composable
private fun DotMatrixWaveformScrubber(
    fraction: Float,
    playing: Boolean,
    pulsePhase: Float,
    onSeekStart: (Float) -> Unit,
    onSeekChange: (Float) -> Unit,
    onSeekEnd: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val playedCol = Kinetic.Ink
    val idleCol = Kinetic.Ink.copy(alpha = 0.22f)
    val bars = 60

    Canvas(
        modifier = modifier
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
        val dotR = (colStep * 0.26f).coerceIn(1.0.dp.toPx(), 1.55.dp.toPx())
        val activeBar = (fraction * bars).toInt().coerceIn(0, bars - 1)
        val maxDots = 9
        val spacing = h / (maxDots + 0.5f)

        for (i in 0 until bars) {
            // Musical envelope silhouette with natural peaks/valleys like Ref 3's fine waveform
            val env = 0.20f +
                0.44f * abs(sin(i * 0.31 + 0.6)).toFloat() +
                0.24f * abs(sin(i * 0.77 + 1.2)).toFloat() +
                0.12f * abs(sin(i * 1.43)).toFloat()
            val dance = if (playing && i <= activeBar) 0.10f * sin(pulsePhase + i * 0.45).toFloat() else 0f
            val hFrac = (env + dance).coerceIn(0.14f, 1f)
            // Odd count keeps waveform strictly symmetrical about center horizontal axis
            val rawDots = (hFrac * maxDots).roundToInt().coerceIn(1, maxDots)
            val dots = if (rawDots % 2 == 0) (rawDots - 1).coerceAtLeast(1) else rawDots
            val cx = i * colStep + colStep * 0.5f
            val col = if (i <= activeBar) playedCol else idleCol
            val topY = (h - (dots - 1) * spacing) * 0.5f
            for (d in 0 until dots) {
                drawCircle(
                    color = col,
                    radius = dotR,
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
