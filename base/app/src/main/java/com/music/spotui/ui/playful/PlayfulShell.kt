package com.music.spotui.ui.playful

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import app.myspoti.engine.R
import com.bumptech.glide.integration.compose.ExperimentalGlideComposeApi
import com.bumptech.glide.integration.compose.GlideImage
import com.bumptech.glide.integration.compose.placeholder
import com.music.spotui.band.LoboBandManager
import com.music.spotui.data.api.LyricsApi
import com.music.spotui.di.Graph
import com.music.spotui.di.Haptics
import com.music.spotui.di.SongPlayer
import com.music.spotui.jam.LoboJamManager
import com.music.spotui.ui.navigation.PlayerSheet
import com.music.spotui.ui.navigation.Routes
import com.music.spotui.ui.navigation.TabReselect
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Floating Neo-Brutalist Playful shell mounted in [com.music.spotui.App]:
 * - Liquid-morphing bottom dock with elastic gliding indicator blob.
 * - Jelly-swipeable floating mini-player capsule above the dock.
 * - Full-screen interactive Pop-Arcade player overlay with stacked tilted cards & live mood swap.
 */
@Composable
fun PlayfulShell(navController: NavHostController) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { PlayfulJuice.ensureLoaded(context) }

    val backEntry by navController.currentBackStackEntryAsState()
    val route = backEntry?.destination?.route.orEmpty()
    val hideChrome = route == Routes.Player.route || route == Routes.Queue.route
    val parallaxTilt = LocalPlayfulTilt.current

    Box(Modifier.fillMaxSize()) {
        if (!hideChrome) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .balatroShakeHost()
                    .graphicsLayer {
                        translationX = parallaxTilt.x * 3.5.dp.toPx()
                        translationY = parallaxTilt.y * 2.5.dp.toPx()
                    }
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PlayfulMiniPlayer()
                PlayfulBottomDock(navController, currentRoute = route)
            }
        }
        PlayfulPlayerOverlay(navController)
        // Animated retro CRT scanlines + phosphor refresh beam over the entire Playful experience
        PlayfulCrtOverlay()
    }
}

private data class PlayfulTab(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector,
    val accent: Color,
)

@Composable
private fun PlayfulBottomDock(navController: NavHostController, currentRoute: String) {
    val tabs = remember {
        listOf(
            PlayfulTab(Routes.Home.route, Routes.Home.labelRes, Icons.Rounded.Home, Playful.SunYellow),
            PlayfulTab(Routes.Search.route, Routes.Search.labelRes, Icons.Rounded.Search, Playful.Sky),
            PlayfulTab(Routes.Library.route, Routes.Library.labelRes, Icons.Rounded.LibraryMusic, Playful.Pink),
            PlayfulTab(Routes.Band.route, Routes.Band.labelRes, Icons.Rounded.GraphicEq, Playful.Lime),
        )
    }
    val tabRoutes = remember(tabs) { tabs.map { it.route }.toSet() }
    // Persist the active root tab across sub-pages (Artist, Playlist, Album, Settings...) so
    // opening an artist/playlist from Library NEVER falsely snaps the dock back to Home!
    val selectedTab = rememberSaveable { mutableStateOf(Routes.Home.route) }
    if (currentRoute in tabRoutes) {
        selectedTab.value = currentRoute
    }

    val activeIdx = tabs.indexOfFirst { it.route == selectedTab.value }.coerceAtLeast(0)
    val blobColor by animateColorAsState(
        targetValue = tabs[activeIdx].accent,
        animationSpec = tween(260),
        label = "dockBlobColor",
    )
    val parallaxTilt = LocalPlayfulTilt.current

    val shape = RoundedCornerShape(26.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(end = 4.dp, bottom = 4.dp),
    ) {
        // Hard ink shadow shifting opposite to tilt for 3D floating depth
        Box(
            Modifier
                .matchParentSize()
                .offset(x = 4.dp - (parallaxTilt.x * 2.5f).dp, y = 4.dp - (parallaxTilt.y * 2.0f).dp)
                .clip(shape)
                .background(Playful.Ink),
        )
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
                .clip(shape)
                .background(Playful.Card)
                .border(Playful.BorderWidth, Playful.Ink, shape)
                .padding(5.dp),
        ) {
            val slotW = maxWidth / tabs.size
            // Elastic liquid pill sliding smoothly between tabs with juicy overshoot!
            val indicatorX by animateDpAsState(
                targetValue = slotW * activeIdx,
                animationSpec = spring(dampingRatio = 0.54f, stiffness = 340f),
                label = "liquidIndicatorX",
            )
            Box(
                Modifier
                    .offset(x = indicatorX)
                    .width(slotW)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(20.dp))
                    .background(blobColor)
                    .border(2.dp, Playful.Ink, RoundedCornerShape(20.dp)),
            )

            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                tabs.forEachIndexed { idx, tab ->
                    val selected = idx == activeIdx
                    val iconScale by animateFloatAsState(
                        targetValue = if (selected) 1.16f else 0.94f,
                        animationSpec = Playful.jellySpring(),
                        label = "tabScale$idx",
                    )
                    val tilt by animateFloatAsState(
                        targetValue = if (selected) -5f else 0f,
                        animationSpec = Playful.liquidSpring(),
                        label = "tabTilt$idx",
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                Haptics.click()
                                PlayfulJuice.triggerShake(0.8f)
                                if (tab.route == selectedTab.value) {
                                    // 2nd+ tap on active tab: return to tab root page (if on a sub-page) AND refresh + scroll top!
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
                                    // 1st tap on another tab: switch directly to that tab cleanly!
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
                            tint = if (selected) Playful.Ink else Playful.MutedInk,
                            modifier = Modifier
                                .size(22.dp)
                                .graphicsLayer {
                                    scaleX = iconScale
                                    scaleY = iconScale
                                    rotationZ = tilt
                                },
                        )
                        Text(
                            text = stringResource(tab.labelRes),
                            color = if (selected) Playful.Ink else Playful.MutedInk,
                            fontSize = 10.sp,
                            fontWeight = if (selected) FontWeight.Black else FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Interactive jelly-swipeable Playful mini-player:
 * - Drag left/right stretches and tilts the capsule like liquid to skip Next / Previous!
 * - Tap or drag upward pops open the full-screen Playful Player!
 */
@OptIn(ExperimentalGlideComposeApi::class)
@Composable
private fun PlayfulMiniPlayer() {
    val title = Graph.currentSongState.title.value
    if (title.isBlank()) return
    val singer = Graph.currentSongState.singer.value
    val cover = Graph.currentSongState.coverUri.value
    val playing = Graph.currentSongState.playingState.value

    val scope = rememberCoroutineScope()
    val dragX = remember { Animatable(0f) }
    val shape = RoundedCornerShape(22.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                translationX = dragX.value
                rotationZ = (dragX.value / 42f).coerceIn(-4f, 4f)
                val stretch = (abs(dragX.value) / 600f).coerceIn(0f, 0.06f)
                scaleX = 1f + stretch
                scaleY = 1f - stretch * 0.6f
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        val dx = dragX.value
                        scope.launch {
                            if (dx < -130f) {
                                Haptics.click()
                                SongPlayer.next()
                            } else if (dx > 130f) {
                                Haptics.click()
                                SongPlayer.previous()
                            }
                            dragX.animateTo(0f, Playful.jellySpring())
                        }
                    },
                    onDragCancel = {
                        scope.launch { dragX.animateTo(0f, Playful.jellySpring()) }
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        scope.launch {
                            dragX.snapTo((dragX.value + dragAmount * 0.72f).coerceIn(-220f, 220f))
                        }
                    },
                )
            }
            .padding(end = 4.dp, bottom = 4.dp),
    ) {
        Box(
            Modifier
                .matchParentSize()
                .offset(x = 4.dp, y = 4.dp)
                .clip(shape)
                .background(Playful.Ink),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(Playful.SunYellow)
                .border(Playful.BorderWidth, Playful.Ink, shape)
                .clickable {
                    Haptics.click()
                    PlayerSheet.show()
                }
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            GlideImage(
                model = cover,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                failure = placeholder(R.drawable.placeholder),
                loading = placeholder(R.drawable.placeholder),
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(2.dp, Playful.Ink, RoundedCornerShape(12.dp)),
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = Playful.Ink,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PlayfulEqualizerBars(playing = playing, color = Playful.Ink)
                    Text(
                        text = singer,
                        color = Playful.Ink.copy(alpha = 0.78f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            PlayfulIconButton(
                icon = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = null,
                size = 38.dp,
                iconSize = 22.dp,
                containerColor = Playful.Lime,
                cornerRadius = 12.dp,
                shadowOffset = 2.5.dp,
                onClick = {
                    PlayfulJuice.triggerShake(1.25f)
                    if (playing) SongPlayer.pause() else SongPlayer.play()
                },
            )
            Spacer(Modifier.width(6.dp))
            PlayfulIconButton(
                icon = Icons.Rounded.SkipNext,
                contentDescription = null,
                size = 38.dp,
                iconSize = 22.dp,
                containerColor = Playful.Card,
                cornerRadius = 12.dp,
                shadowOffset = 2.5.dp,
                onClick = {
                    PlayfulJuice.triggerShake(1.1f)
                    SongPlayer.next()
                },
            )
        }
    }
}

/**
 * Full-screen interactive Pop-Arcade Playful Player:
 * - Liquid spring open/close + drag-down-to-dismiss.
 * - Live mood color switcher (Sunburst Yellow / Pop Coral / Cream Pop / Arcade Rose).
 * - Stacked tilted album deck with liquid drag-to-skip & playful tap wobble.
 * - Segmented arcade seek slider, bouncy controls, inline synced lyrics, Lobo Jam & Band buttons.
 */
@OptIn(ExperimentalGlideComposeApi::class)
@Composable
private fun PlayfulPlayerOverlay(navController: NavHostController) {
    LaunchedEffect(navController) {
        navController.currentBackStackEntryFlow.drop(1).collect { PlayerSheet.close() }
    }
    val isOpen = PlayerSheet.open.value
    BackHandler(enabled = isOpen) { PlayerSheet.close() }

    AnimatedVisibility(
        visible = isOpen,
        enter = scaleIn(
            initialScale = 0.24f,
            transformOrigin = TransformOrigin(0.5f, 0.88f),
            animationSpec = spring(dampingRatio = 0.72f, stiffness = 320f),
        ) + slideInVertically(spring(dampingRatio = 0.76f, stiffness = 340f)) { (it * 0.28f).toInt() } + fadeIn(tween(170)),
        exit = scaleOut(
            targetScale = 0.24f,
            transformOrigin = TransformOrigin(0.5f, 0.88f),
            animationSpec = tween(230),
        ) + slideOutVertically(tween(230)) { (it * 0.25f).toInt() } + fadeOut(tween(180)),
    ) {
        PlayfulPlayerContent(navController)
    }
}

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
private fun PlayfulPlayerContent(navController: NavHostController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mood = Playful.activeMood
    val bgColor by animateColorAsState(mood.bg, tween(340), label = "playerMoodBg")
    val onBgColor = mood.onBg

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

    var posMs by remember { mutableLongStateOf(0L) }
    var durMs by remember { mutableLongStateOf(0L) }
    var seeking by remember { mutableStateOf(false) }
    var seekFraction by remember { mutableFloatStateOf(0f) }
    var showLyrics by remember { mutableStateOf(false) }
    var lyricsLines by remember { mutableStateOf<List<Pair<Long, String>>>(emptyList()) }
    var lyricsLoading by remember { mutableStateOf(false) }

    val dismissY = remember { Animatable(0f) }
    val cardDragX = remember { Animatable(0f) }
    val cardWobble = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        while (true) {
            if (!seeking) {
                posMs = SongPlayer.getCurrentPosition().coerceAtLeast(0L)
                durMs = SongPlayer.getDuration().coerceAtLeast(0L)
            }
            delay(250)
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
    val likeScale by animateFloatAsState(
        targetValue = if (liked) 1.18f else 1f,
        animationSpec = Playful.jellySpring(),
        label = "likeScale",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .offset { IntOffset(0, dismissY.value.roundToInt()) }
            .balatroShakeHost()
            .background(bgColor)
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        scope.launch {
                            if (dismissY.value > 220f) {
                                PlayerSheet.close()
                                dismissY.snapTo(0f)
                            } else {
                                dismissY.animateTo(0f, Playful.liquidSpring())
                            }
                        }
                    },
                    onDragCancel = {
                        scope.launch { dismissY.animateTo(0f, Playful.liquidSpring()) }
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
        PlayfulBackgroundDoodles(
            color = onBgColor.copy(alpha = 0.12f),
            gearPattern = false,
            active = playing,
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // ── Top Bar: Dismiss + Mood Color Dots + Lobo Jam ──
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                PlayfulIconButton(
                    icon = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Close",
                    size = 42.dp,
                    containerColor = Playful.Card,
                    onClick = { PlayerSheet.close() },
                )

                // Live Mood Color Switcher pills!
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Playful.Card)
                        .border(2.dp, Playful.Ink, RoundedCornerShape(50))
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                ) {
                    Playful.PlayerMood.entries.forEach { m ->
                        val selected = m == mood
                        Box(
                            Modifier
                                .size(if (selected) 22.dp else 18.dp)
                                .clip(CircleShape)
                                .background(m.bg)
                                .border(if (selected) 2.5.dp else 1.5.dp, Playful.Ink, CircleShape)
                                .clickable {
                                    Haptics.click()
                                    PlayfulJuice.setPlayerMood(context, m)
                                },
                        )
                    }
                }

                PlayfulIconButton(
                    icon = Icons.Rounded.Groups,
                    contentDescription = "Lobo Jam",
                    size = 42.dp,
                    containerColor = if (jamState.isConnected) Playful.LoboMint else Playful.Card,
                    onClick = { LoboJamManager.openSheet() },
                )
            }

            // ── Centerpiece: Stacked Tilted Interactive Album Deck OR Synced Lyrics Card ──
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(vertical = 12.dp),
            ) {
                Crossfade(targetState = showLyrics, animationSpec = tween(240), label = "playerDeckLyrics") { lyricsOpen ->
                    if (lyricsOpen) {
                        PlayfulCard(
                            containerColor = Playful.Card,
                            cornerRadius = 24.dp,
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
                                    Text("Loading lyrics…", color = Playful.MutedInk, fontWeight = FontWeight.Bold)
                                }
                            } else if (lyricsLines.isEmpty()) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text("No lyrics for this track", color = Playful.MutedInk, fontWeight = FontWeight.Bold)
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
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(if (isNow) Playful.Lime else Color.Transparent)
                                                .then(if (isNow) Modifier.border(2.dp, Playful.Ink, RoundedCornerShape(14.dp)) else Modifier)
                                                .clickable { if (ts > 0L) SongPlayer.seekTo(ts) }
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                        ) {
                                            Text(
                                                text = line.ifBlank { "♪" },
                                                color = if (isNow) Playful.Ink else Playful.MutedInk,
                                                fontSize = if (isNow) 20.sp else 16.sp,
                                                fontWeight = if (isNow) FontWeight.Black else FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // Fanned stacked neo-brutalist card deck (inspired directly by Reference #3!)
                        val playSpread by animateFloatAsState(
                            targetValue = if (playing) 1f else 0.45f,
                            animationSpec = Playful.liquidSpring(),
                            label = "deckSpread",
                        )
                        val deckTilt = LocalPlayfulTilt.current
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
                                                    PlayfulJuice.triggerShake(1.1f)
                                                    SongPlayer.next()
                                                } else if (dx > 130f) {
                                                    Haptics.click()
                                                    PlayfulJuice.triggerShake(1.1f)
                                                    SongPlayer.previous()
                                                }
                                                cardDragX.animateTo(0f, Playful.jellySpring())
                                            }
                                        },
                                        onDragCancel = {
                                            scope.launch { cardDragX.animateTo(0f, Playful.jellySpring()) }
                                        },
                                        onHorizontalDrag = { change, amount ->
                                            change.consume()
                                            scope.launch { cardDragX.snapTo((cardDragX.value + amount * 0.85f).coerceIn(-260f, 260f)) }
                                        },
                                    )
                                },
                        ) {
                            // Back card 1 (Lime — deep Z layer shifting strongly opposite to phone tilt)
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        translationX = -deckTilt.x * 16.dp.toPx()
                                        translationY = -deckTilt.y * 14.dp.toPx()
                                        rotationZ = -7f * playSpread + cardDragX.value / 70f - deckTilt.x * 4f
                                        rotationY = deckTilt.x * 5f
                                        rotationX = -deckTilt.y * 4f
                                        cameraDistance = 12f * density
                                        scaleX = 0.94f
                                        scaleY = 0.94f
                                    }
                                    .clip(RoundedCornerShape(26.dp))
                                    .background(Playful.Lime)
                                    .border(Playful.BorderWidth, Playful.Ink, RoundedCornerShape(26.dp)),
                            )
                            // Back card 2 (Sky — mid Z layer)
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        translationX = -deckTilt.x * 7.dp.toPx()
                                        translationY = -deckTilt.y * 6.dp.toPx()
                                        rotationZ = 6f * playSpread - cardDragX.value / 70f + deckTilt.x * 3f
                                        rotationY = deckTilt.x * 7f
                                        rotationX = -deckTilt.y * 5.5f
                                        cameraDistance = 12f * density
                                        scaleX = 0.96f
                                        scaleY = 0.96f
                                    }
                                    .clip(RoundedCornerShape(26.dp))
                                    .background(Playful.Sky)
                                    .border(Playful.BorderWidth, Playful.Ink, RoundedCornerShape(26.dp)),
                            )
                            // Front Hero Album Cover Card (Foreground 3D hologram pop + tilt sheen!)
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        translationX = cardDragX.value + deckTilt.x * 11.dp.toPx()
                                        translationY = deckTilt.y * 9.dp.toPx()
                                        rotationZ = (cardDragX.value / 28f) + cardWobble.value
                                        rotationY = deckTilt.x * 10.5f + (cardDragX.value / 35f)
                                        rotationX = -deckTilt.y * 8.5f
                                        cameraDistance = 11f * density
                                        val s = 0.95f + 0.05f * playSpread
                                        scaleX = s
                                        scaleY = s
                                    }
                                    .padding(end = 5.dp, bottom = 5.dp)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) {
                                        Haptics.click()
                                        PlayfulJuice.triggerShake(1.1f)
                                        scope.launch {
                                            cardWobble.animateTo(6f, tween(90))
                                            cardWobble.animateTo(0f, Playful.jellySpring())
                                        }
                                    },
                            ) {
                                Box(
                                    Modifier
                                        .matchParentSize()
                                        .offset(x = 5.dp - (deckTilt.x * 4f).dp, y = 5.dp - (deckTilt.y * 4f).dp)
                                        .clip(RoundedCornerShape(26.dp))
                                        .background(Playful.Ink),
                                )
                                Box(
                                    Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(26.dp))
                                        .background(Playful.Card)
                                        .border(3.dp, Playful.Ink, RoundedCornerShape(26.dp)),
                                ) {
                                    GlideImage(
                                        model = cover,
                                        contentDescription = title,
                                        contentScale = ContentScale.Crop,
                                        failure = placeholder(R.drawable.placeholder),
                                        loading = placeholder(R.drawable.placeholder),
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    // Subtle glossy 3D holographic light sheen moving with device tilt
                                    val sheenAlpha = (kotlin.math.abs(deckTilt.x) + kotlin.math.abs(deckTilt.y)).coerceIn(0f, 1f) * 0.22f
                                    if (sheenAlpha > 0.015f) {
                                        Box(
                                            Modifier
                                                .fillMaxSize()
                                                .background(
                                                    Brush.linearGradient(
                                                        colors = listOf(
                                                            Color.Transparent,
                                                            Color.White.copy(alpha = sheenAlpha),
                                                            Playful.Sky.copy(alpha = sheenAlpha * 0.45f),
                                                            Color.Transparent,
                                                        ),
                                                        start = androidx.compose.ui.geometry.Offset(
                                                            x = (0.5f + deckTilt.x * 0.8f) * 400f,
                                                            y = (0.2f + deckTilt.y * 0.8f) * 400f,
                                                        ),
                                                        end = androidx.compose.ui.geometry.Offset(
                                                            x = (1.1f + deckTilt.x * 0.8f) * 600f,
                                                            y = (1.1f + deckTilt.y * 0.8f) * 600f,
                                                        ),
                                                    ),
                                                ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ── Track Info + Like Heart ──
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = title.ifBlank { "Lobo" },
                        color = onBgColor,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = singer,
                        color = onBgColor.copy(alpha = 0.8f),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable {
                            val primary = singer.substringBefore(',').trim()
                            if (primary.isNotBlank()) {
                                PlayerSheet.close()
                                navController.navigate(com.music.spotui.ui.navigation.artistRoute(primary, ""))
                            }
                        },
                    )
                }
                Spacer(Modifier.width(10.dp))
                PlayfulIconButton(
                    icon = if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Like",
                    size = 46.dp,
                    containerColor = if (liked) Playful.Pink else Playful.Card,
                    contentColor = Playful.Ink,
                    modifier = Modifier.graphicsLayer { scaleX = likeScale; scaleY = likeScale },
                    onClick = {
                        val next = !liked
                        Graph.currentSongState.updateLikeState(next)
                        if (np.uri.isNotBlank()) SongPlayer.setSaved(np.uri, next)
                    },
                )
            }

            // ── Segmented Pop-Arcade Seek Bar ──
            PlayfulSegmentedSlider(
                value = liveFraction,
                onValueChange = { frac ->
                    seeking = true
                    seekFraction = frac
                },
                onValueChangeFinished = {
                    val target = (seekFraction * durMs).toLong()
                    SongPlayer.seekTo(target)
                    posMs = target
                    seeking = false
                },
                activeColor = if (mood == Playful.PlayerMood.CREAM) Playful.Lime else Color.White,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatClock(if (seeking) (seekFraction * durMs).toLong() else posMs), color = onBgColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(formatClock(durMs), color = onBgColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.height(10.dp))

            // ── Chunky Transport Controls ──
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                PlayfulIconButton(
                    icon = Icons.Rounded.Shuffle,
                    contentDescription = "Shuffle",
                    size = 44.dp,
                    containerColor = if (shuffle) Playful.Lime else Playful.Card,
                    onClick = {
                        val next = !shuffle
                        Graph.currentSongState.shuffle.value = next
                        SongPlayer.setShuffle(next)
                    },
                )
                PlayfulIconButton(
                    icon = Icons.Rounded.SkipPrevious,
                    contentDescription = "Previous",
                    size = 52.dp,
                    iconSize = 28.dp,
                    containerColor = Playful.Card,
                    onClick = { SongPlayer.previous() },
                )
                PlayfulIconButton(
                    icon = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "Play/Pause",
                    size = 68.dp,
                    iconSize = 36.dp,
                    cornerRadius = 22.dp,
                    shadowOffset = 4.5.dp,
                    containerColor = Playful.Lime,
                    onClick = {
                        PlayfulJuice.triggerShake(1.35f)
                        if (playing) SongPlayer.pause() else SongPlayer.play()
                    },
                )
                PlayfulIconButton(
                    icon = Icons.Rounded.SkipNext,
                    contentDescription = "Next",
                    size = 52.dp,
                    iconSize = 28.dp,
                    containerColor = Playful.Card,
                    onClick = {
                        PlayfulJuice.triggerShake(1.1f)
                        SongPlayer.next()
                    },
                )
                PlayfulIconButton(
                    icon = if (repeatMode == 2) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    contentDescription = "Repeat",
                    size = 44.dp,
                    containerColor = if (repeatMode > 0) Playful.Sky else Playful.Card,
                    onClick = { SongPlayer.cycleRepeat() },
                )
            }

            Spacer(Modifier.height(12.dp))

            // ── Bottom Quick Pills: Lyrics, Band, Queue ──
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                PlayfulPillButton(
                    text = "Lyrics",
                    icon = Icons.Rounded.Lyrics,
                    containerColor = if (showLyrics) Playful.Lime else Playful.Card,
                    modifier = Modifier.weight(1f),
                    onClick = { showLyrics = !showLyrics },
                )
                PlayfulPillButton(
                    text = "Band",
                    icon = Icons.Rounded.GraphicEq,
                    containerColor = Playful.Sky,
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
                PlayfulPillButton(
                    text = "Queue",
                    icon = Icons.Rounded.QueueMusic,
                    containerColor = Playful.Card,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        PlayerSheet.close()
                        navController.navigate(Routes.Queue.route) { launchSingleTop = true }
                    },
                )
            }
        }
    }
}

internal fun formatClock(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "$min:${if (sec < 10) "0" else ""}$sec"
}
