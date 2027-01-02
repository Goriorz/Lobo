package com.music.spotui.ui.kinetic

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.zIndex
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import app.myspoti.engine.R
import app.myspoti.extensions.Artwork
import com.bumptech.glide.integration.compose.ExperimentalGlideComposeApi
import com.bumptech.glide.integration.compose.GlideImage
import com.bumptech.glide.integration.compose.placeholder
import com.music.spotui.data.api.ArtistLogoResolver
import com.music.spotui.data.api.Response
import com.music.spotui.data.entity.AlbumsModel
import com.music.spotui.data.entity.ArtistsModel
import com.music.spotui.data.entity.HomeFeedModel
import com.music.spotui.data.entity.HomeItem
import com.music.spotui.data.entity.HomeSection
import com.music.spotui.data.entity.LibraryEntry
import com.music.spotui.data.entity.SongsModel
import com.music.spotui.data.entity.homeShortcuts
import com.music.spotui.data.entity.withoutDj
import com.music.spotui.data.entity.withoutPodcastShows
import com.music.spotui.data.preferences.HideDjPref
import com.music.spotui.di.Graph
import com.music.spotui.di.Haptics
import com.music.spotui.di.SongPlayer
import com.music.spotui.jam.LoboJamManager
import com.music.spotui.ui.components.SongOptionsSheet
import com.music.spotui.ui.look.LocalSpatialParallax
import com.music.spotui.ui.look.SpatialZLayer
import com.music.spotui.ui.look.offAxisDynamicShadow
import com.music.spotui.ui.navigation.Routes
import com.music.spotui.ui.navigation.TabReselect
import com.music.spotui.ui.navigation.albumRoute
import com.music.spotui.ui.navigation.artistRoute
import com.music.spotui.ui.navigation.categoryRoute
import com.music.spotui.ui.navigation.folderRoute
import com.music.spotui.ui.navigation.playlistRoute
import com.music.spotui.ui.viewmodel.HomeViewModel
import com.music.spotui.ui.viewmodel.LibraryViewModel
import com.music.spotui.ui.viewmodel.SearchViewModel
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

internal val KINETIC_BOTTOM_CLEARANCE = 160.dp

private data class HomeGalleryItem(
    val item: HomeItem,
    val subtitle: String,
    val shelfTitle: String,
)

// ──────────────────────────────────────────────────────────────────────────
// 1. KINETIC HOME — FLUID 3D FLOW (VERTICAL + HORIZONTAL 3D SHELVES) + CORRIDOR / DISC
// ──────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalGlideComposeApi::class, ExperimentalMaterial3Api::class)
@Composable
fun KineticHomeScreen(navController: NavController) {
    val vm: HomeViewModel = viewModel()
    val state by vm.home.collectAsState()
    val refreshing by vm.refreshing.collectAsState()
    val jam by LoboJamManager.state.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val likedLabel = stringResource(R.string.collection_liked_songs_title)

    var showIndexSheet by remember { mutableStateOf(false) }
    var jumpCorridorIndex by remember { mutableStateOf<Int?>(null) }
    val flowListState = rememberLazyListState()

    val hasMini = Graph.currentSongState.title.value.isNotBlank()
    val stageBottomInset = if (hasMini) 146.dp else 86.dp

    LaunchedEffect(Unit) {
        KineticPref.ensureLoaded(context)
        vm.refreshIfStale()
    }
    // 2nd tap on Home tab: close Index if open, otherwise smoothly glide back to top WITHOUT wiping/reloading Home!
    LaunchedEffect(Unit) {
        TabReselect.home.collect {
            if (showIndexSheet) {
                showIndexSheet = false
            } else if (KineticPref.homeMode == KineticHomeMode.FLOW) {
                if (flowListState.firstVisibleItemIndex > 0 || flowListState.firstVisibleItemScrollOffset > 0) {
                    flowListState.animateScrollToItem(0)
                } else {
                    vm.refreshIfStale()
                }
            } else {
                jumpCorridorIndex = 0
            }
        }
    }

    val homeMode = KineticPref.homeMode
    val carouselMode = KineticPref.carouselMode

    val feed = (state as? Response.Success)?.data
    val cleanedSections = remember(state, HideDjPref.on) {
        val f = (state as? Response.Success)?.data ?: return@remember emptyList<HomeSection>()
        f.sections
            .withoutPodcastShows()
            .let { if (HideDjPref.on) it.withoutDj() else it }
    }
    val shortcuts = remember(cleanedSections, vm.facet.value, likedLabel) {
        val untitled = cleanedSections.firstOrNull { it.title.isBlank() }?.items
        homeShortcuts(
            grid = untitled,
            feedEmpty = cleanedSections.isEmpty(),
            facet = vm.facet.value,
            likedName = likedLabel,
        ).orEmpty()
    }
    val shelves = remember(cleanedSections) { cleanedSections.filter { it.title.isNotBlank() } }

    val galleryItems = remember(shortcuts, shelves) {
        val seen = HashSet<String>()
        val out = mutableListOf<HomeGalleryItem>()
        fun push(item: HomeItem, shelf: String) {
            if (item.imageUrl.isBlank()) return
            if (!seen.add("${item.name}|${item.imageUrl}")) return
            val sub = when (item) {
                is HomeItem.Artist -> "Artist"
                is HomeItem.Album -> item.artists.ifBlank { shelf }
                is HomeItem.Playlist -> item.subtitle.ifBlank { shelf }
                is HomeItem.Song -> item.song.singer.ifBlank { shelf }
                is HomeItem.Show -> item.subtitle.ifBlank { shelf }
            }
            out += HomeGalleryItem(item, sub.ifBlank { "Featured" }, shelf)
        }
        shortcuts.forEach { push(it, "Quick Rotation") }
        shelves.forEach { sec ->
            sec.items.take(8).forEach { push(it, sec.title) }
        }
        out.take(30)
    }

    // Fast background prefetch of official band/artist logos for visible artists
    LaunchedEffect(galleryItems.size) {
        galleryItems.map { it.item }.filterIsInstance<HomeItem.Artist>().take(10).forEach { a ->
            val uri = if (a.id.isBlank()) "" else if (a.id.contains(':')) a.id else "spotify:artist:${a.id}"
            ArtistLogoResolver.prefetch(context, Artwork.ARTIST_LOGO, uri, a.name)
        }
    }

    BackHandler(enabled = showIndexSheet) { showIndexSheet = false }

    Box(Modifier.fillMaxSize().background(Kinetic.Bg)) {
        when (state) {
            is Response.Loading -> {
                KineticCorridorBackground(scrollOffsetPx = { 0f })
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Kinetic.Ink, strokeWidth = 1.5.dp, modifier = Modifier.size(24.dp))
                }
            }
            is Response.Error -> {
                KineticCorridorBackground(scrollOffsetPx = { 0f })
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 32.dp),
                ) {
                    Text(
                        text = stringResource(R.string.page_load_failed),
                        color = Kinetic.Ink,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                    )
                    KineticPill(text = "Retry", selected = true, icon = Icons.Rounded.Refresh) { vm.retry() }
                }
            }
            is Response.Success -> {
                when (homeMode) {
                    KineticHomeMode.FLOW -> {
                        // Living 1-point perspective wireframe tunnel reacting smoothly to vertical scroll + 6-DOF head tracking!
                        KineticCorridorBackground(
                            scrollOffsetPx = {
                                flowListState.firstVisibleItemIndex * 280f + flowListState.firstVisibleItemScrollOffset.toFloat()
                            },
                        )
                        PullToRefreshBox(
                            isRefreshing = refreshing,
                            onRefresh = { vm.refresh() },
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            KineticFlowHomeBody(
                                listState = flowListState,
                                feed = feed,
                                activeFacet = vm.facet.value,
                                shortcuts = shortcuts,
                                featuredItems = galleryItems.take(14),
                                shelves = shelves,
                                carouselMode = carouselMode,
                                bottomClearance = stageBottomInset + 22.dp,
                                onSelectFacet = { vm.selectFacet(it) },
                                onSelectCarouselMode = { KineticPref.setCarouselMode(context, it) },
                                onOpenItem = { openKineticHomeItem(navController, context, it) },
                            )
                        }
                    }
                    KineticHomeMode.CORRIDOR -> {
                        Kinetic3dCorridorGallery(
                            items = galleryItems,
                            titleOf = { it.item.name },
                            subtitleOf = { it.subtitle },
                            imageOf = { it.item.imageUrl },
                            isCircleOf = { it.item is HomeItem.Artist },
                            onItemClick = { openKineticHomeItem(navController, context, it.item) },
                            bottomInset = stageBottomInset,
                            externalJumpIndex = jumpCorridorIndex,
                            onJumpConsumed = { jumpCorridorIndex = null },
                        )
                    }
                    KineticHomeMode.DISC -> {
                        DiscArchiveStage(
                            items = galleryItems,
                            titleOf = { it.item.name },
                            subtitleOf = { it.subtitle },
                            imageOf = { it.item.imageUrl },
                            mode = carouselMode,
                            onItemClick = { openKineticHomeItem(navController, context, it.item) },
                            bottomInset = stageBottomInset,
                        )
                    }
                }
            }
        }

        // ── Minimalist Top Studio HUD (Clean mode cycle · Theme · Jam · Settings — ZERO accidental START replay!) ──
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        0f to Kinetic.Bg.copy(alpha = if (homeMode == KineticHomeMode.FLOW) 0.92f else 0.72f),
                        0.72f to Kinetic.Bg.copy(alpha = if (homeMode == KineticHomeMode.FLOW) 0.56f else 0.20f),
                        1f to Color.Transparent,
                    ),
                )
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    Text(
                        text = "LOBO",
                        color = Kinetic.Ink,
                        fontFamily = Kinetic.Mono,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 2.4.sp,
                    )
                    val greeting = feed?.greeting?.takeIf { it.isNotBlank() && homeMode == KineticHomeMode.FLOW }
                    if (greeting != null) {
                        Text(
                            text = greeting,
                            color = Kinetic.Muted,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (homeMode != KineticHomeMode.FLOW) {
                        Text(
                            text = "Index",
                            color = if (showIndexSheet) Kinetic.Ink else Kinetic.Muted,
                            fontSize = 12.sp,
                            fontWeight = if (showIndexSheet) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                Haptics.click()
                                showIndexSheet = !showIndexSheet
                            },
                        )
                    }
                    // Clean 1-tap studio stage cycle pill: Flow · Corridor · Disc
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Kinetic.SurfaceGlass)
                            .border(Kinetic.BorderWidth, Kinetic.Hairline, RoundedCornerShape(50))
                            .clickable {
                                Haptics.click()
                                val modes = KineticHomeMode.entries
                                val next = modes[(modes.indexOf(homeMode) + 1) % modes.size]
                                KineticPref.setHomeMode(context, next)
                            }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = homeMode.label,
                            color = Kinetic.Ink,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    Icon(
                        imageVector = if (Kinetic.isLight) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                        contentDescription = "Theme",
                        tint = Kinetic.Muted,
                        modifier = Modifier.size(18.dp).clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            Haptics.click()
                            KineticPref.toggleThemeMode(context)
                        },
                    )
                    Icon(
                        imageVector = Icons.Rounded.Groups,
                        contentDescription = "Lobo Jam",
                        tint = if (jam.isConnected) Kinetic.Ink else Kinetic.Muted,
                        modifier = Modifier.size(19.dp).clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            Haptics.click()
                            LoboJamManager.openSheet()
                        },
                    )
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Settings",
                        tint = Kinetic.Muted,
                        modifier = Modifier.size(18.dp).clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            Haptics.click()
                            navController.navigate(Routes.Settings.route)
                        },
                    )
                }
            }

            // When in Ref 3 Disc mode, show exact Ref 3 top-right `Wave | Shelf` hairline switcher!
            if (homeMode == KineticHomeMode.DISC && !showIndexSheet) {
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                ) {
                    WaveShelfMiniToggle(
                        selected = carouselMode,
                        onSelect = { KineticPref.setCarouselMode(context, it) },
                    )
                }
            }
        }

        // ── Editorial Index Slide-Up Sheet (for Corridor / Disc modes) ──
        AnimatedVisibility(
            visible = showIndexSheet,
            enter = slideInVertically(Kinetic.morphSpring()) { it / 3 } + fadeIn(tween(220)),
            exit = slideOutVertically(tween(220)) { it / 3 } + fadeOut(tween(180)),
        ) {
            HomeIndexOverlay(
                feed = feed,
                activeFacet = vm.facet.value,
                shortcuts = shortcuts,
                shelves = shelves,
                onSelectFacet = { vm.selectFacet(it) },
                onClose = { showIndexSheet = false },
                onOpenItem = { item ->
                    showIndexSheet = false
                    openKineticHomeItem(navController, context, item)
                },
            )
        }
    }
}

@Composable
private fun WaveShelfMiniToggle(
    selected: KineticCarouselMode,
    onSelect: (KineticCarouselMode) -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Kinetic.SurfaceGlass)
            .border(Kinetic.BorderWidth, Kinetic.Hairline, RoundedCornerShape(50))
            .padding(2.dp),
    ) {
        KineticCarouselMode.entries.forEach { m ->
            val sel = selected == m
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (sel) Kinetic.PillActiveBg else Color.Transparent)
                    .clickable {
                        Haptics.click()
                        onSelect(m)
                    }
                    .padding(horizontal = 10.dp, vertical = 3.dp),
            ) {
                Text(
                    text = m.label,
                    color = if (sel) Kinetic.PillActiveFg else Kinetic.Muted,
                    fontSize = 10.sp,
                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                )
            }
        }
    }
}

/**
 * **Unified Fluid 3D Hybrid Home (`KineticHomeMode.FLOW`)**:
 * - Smooth vertical `LazyColumn` diving over the live 6-DOF perspective wireframe corridor.
 * - Native 120FPS horizontal left-right 3D scrolling across BOTH the Featured DISC™ 3D CD showcase
 *   AND every Spotify Home shelf (zero recomposition lag, zero fighting between vertical & horizontal drag!).
 */
@OptIn(ExperimentalGlideComposeApi::class)
@Composable
private fun KineticFlowHomeBody(
    listState: androidx.compose.foundation.lazy.LazyListState,
    feed: HomeFeedModel?,
    activeFacet: String,
    shortcuts: List<HomeItem>,
    featuredItems: List<HomeGalleryItem>,
    shelves: List<HomeSection>,
    carouselMode: KineticCarouselMode,
    bottomClearance: androidx.compose.ui.unit.Dp,
    onSelectFacet: (String) -> Unit,
    onSelectCarouselMode: (KineticCarouselMode) -> Unit,
    onOpenItem: (HomeItem) -> Unit,
) {
    val pose = LocalSpatialParallax.current
    val parallaxOn = KineticPref.parallax3d

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(top = 82.dp, bottom = bottomClearance),
        verticalArrangement = Arrangement.spacedBy(22.dp),
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
    ) {
        // 1) Horizontal Facet Filter Pills (All · Music · Podcasts)
        if (feed != null && feed.facets.isNotEmpty()) {
            item(key = "flow:facets") {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp),
                ) {
                    KineticPill(
                        text = "All",
                        selected = activeFacet.isBlank(),
                        onClick = { if (activeFacet.isNotBlank()) onSelectFacet(activeFacet) },
                    )
                    feed.facets.forEach { f ->
                        KineticPill(
                            text = f.label,
                            selected = activeFacet == f.id,
                            onClick = { onSelectFacet(f.id) },
                        )
                    }
                }
            }
        }

        // 2) Quick Rotation — Compact 2-Column 3D Glass Shortcuts (instant Spotify thumb access!)
        if (shortcuts.isNotEmpty()) {
            item(key = "flow:shortcuts") {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .kineticCorridorRow(listState, itemIndex = 1, tiltFactor = 0.65f)
                        .padding(horizontal = 20.dp),
                ) {
                    shortcuts.take(6).chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            pair.forEach { item ->
                                KineticCard(
                                    containerColor = Kinetic.SurfaceGlass,
                                    cornerRadius = 10.dp,
                                    onClick = { onOpenItem(item) },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth().padding(6.dp),
                                    ) {
                                        GlideImage(
                                            model = item.imageUrl,
                                            contentDescription = item.name,
                                            contentScale = ContentScale.Crop,
                                            loading = placeholder(R.drawable.placeholder),
                                            failure = placeholder(R.drawable.placeholder),
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(if (item is HomeItem.Artist) CircleShape else RoundedCornerShape(6.dp))
                                                .background(Kinetic.SurfaceRaised),
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            text = item.name,
                                            color = Kinetic.Ink,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // 3) Featured 3D DISC™ Horizontal Swipe Showcase (Left <-> Right 120FPS 3D CD Jewel Cases!)
        if (featuredItems.isNotEmpty()) {
            item(key = "flow:featured3d") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                    ) {
                        Column {
                            Text(
                                text = "FEATURED IN 3D",
                                color = Kinetic.Muted,
                                fontFamily = Kinetic.Mono,
                                fontSize = 10.sp,
                                letterSpacing = 1.6.sp,
                            )
                            Text(
                                text = "Swipe Left · Right",
                                color = Kinetic.Ink,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = (-0.4).sp,
                            )
                        }
                        WaveShelfMiniToggle(
                            selected = carouselMode,
                            onSelect = onSelectCarouselMode,
                        )
                    }

                    Kinetic3dCarousel(
                        items = featuredItems,
                        key = { i, g -> "f3d:$i:${g.item.name}:${g.item.imageUrl}" },
                        mode = carouselMode,
                        contentPadding = PaddingValues(horizontal = 24.dp),
                        itemSpacing = 16.dp,
                    ) { _, entry, _ ->
                        val isArtist = entry.item is HomeItem.Artist
                        Column(
                            horizontalAlignment = if (isArtist) Alignment.CenterHorizontally else Alignment.Start,
                            modifier = Modifier
                                .width(196.dp)
                                .clickable {
                                    Haptics.click()
                                    onOpenItem(entry.item)
                                },
                        ) {
                            if (isArtist) {
                                Box(
                                    modifier = Modifier
                                        .size(182.dp)
                                        .offAxisDynamicShadow(
                                            zDp = SpatialZLayer.FOREGROUND_CARD.zDp,
                                            cornerRadius = 91.dp,
                                            depthMultiplier = 0.55f,
                                            shadowAlpha = 0.30f,
                                            enabled = parallaxOn && pose.active,
                                        )
                                        .clip(CircleShape)
                                        .background(Kinetic.Surface)
                                        .border(1.dp, Kinetic.StrongBorder, CircleShape),
                                ) {
                                    GlideImage(
                                        model = entry.item.imageUrl,
                                        contentDescription = entry.item.name,
                                        contentScale = ContentScale.Crop,
                                        loading = placeholder(R.drawable.placeholder),
                                        failure = placeholder(R.drawable.placeholder),
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            } else {
                                DiscJewelCase3d(
                                    imageUrl = entry.item.imageUrl,
                                    contentDescription = entry.item.name,
                                    showDiscSpindle = true,
                                    modifier = Modifier
                                        .size(width = 196.dp, height = 178.dp)
                                        .offAxisDynamicShadow(
                                            zDp = SpatialZLayer.FOREGROUND_CARD.zDp,
                                            cornerRadius = 10.dp,
                                            depthMultiplier = 0.62f,
                                            shadowAlpha = 0.34f,
                                            enabled = parallaxOn && pose.active,
                                        ),
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = entry.item.name,
                                color = Kinetic.Ink,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = if (isArtist) TextAlign.Center else TextAlign.Start,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Text(
                                text = entry.subtitle,
                                color = Kinetic.Muted,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = if (isArtist) TextAlign.Center else TextAlign.Start,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }

        // 4) Every Spotify Home Shelf — Smooth Vertical Glide + Left/Right 3D Horizontal Scroll!
        itemsIndexed(shelves, key = { i, s -> "flowshelf:$i:${s.title}" }) { sIdx, section ->
            val listItemIndex = sIdx + 3
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .kineticCorridorRow(listState, itemIndex = listItemIndex, tiltFactor = 0.72f),
            ) {
                KineticSectionHeader(title = section.title)
                Kinetic3dCarousel(
                    items = section.items,
                    key = { i, it -> "fsi:$sIdx:$i:${it.name}:${it.imageUrl}" },
                    mode = carouselMode,
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    itemSpacing = 14.dp,
                ) { _, item, _ ->
                    val isArtist = item is HomeItem.Artist
                    Column(
                        horizontalAlignment = if (isArtist) Alignment.CenterHorizontally else Alignment.Start,
                        modifier = Modifier
                            .width(142.dp)
                            .clickable {
                                Haptics.click()
                                onOpenItem(item)
                            },
                    ) {
                        if (isArtist) {
                            GlideImage(
                                model = item.imageUrl,
                                contentDescription = item.name,
                                contentScale = ContentScale.Crop,
                                loading = placeholder(R.drawable.placeholder),
                                failure = placeholder(R.drawable.placeholder),
                                modifier = Modifier
                                    .size(136.dp)
                                    .clip(CircleShape)
                                    .background(Kinetic.Surface)
                                    .border(0.85.dp, Kinetic.Hairline, CircleShape),
                            )
                        } else {
                            DiscJewelCase3d(
                                imageUrl = item.imageUrl,
                                contentDescription = item.name,
                                showDiscSpindle = false,
                                modifier = Modifier.size(width = 142.dp, height = 130.dp),
                            )
                        }
                        Spacer(Modifier.height(7.dp))
                        Text(
                            text = item.name,
                            color = Kinetic.Ink,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = if (isArtist) TextAlign.Center else TextAlign.Start,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        val sub = when (item) {
                            is HomeItem.Artist -> "Artist"
                            is HomeItem.Album -> item.artists
                            is HomeItem.Playlist -> item.subtitle
                            is HomeItem.Song -> item.song.singer
                            is HomeItem.Show -> item.subtitle
                        }
                        if (sub.isNotBlank()) {
                            Text(
                                text = sub,
                                color = Kinetic.Muted,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = if (isArtist) TextAlign.Center else TextAlign.Start,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
private fun HomeIndexOverlay(
    feed: HomeFeedModel?,
    activeFacet: String,
    shortcuts: List<HomeItem>,
    shelves: List<HomeSection>,
    onSelectFacet: (String) -> Unit,
    onClose: () -> Unit,
    onOpenItem: (HomeItem) -> Unit,
) {
    val listState = rememberLazyListState()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Kinetic.Bg.copy(alpha = 0.96f))
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = 12.dp, bottom = KINETIC_BOTTOM_CLEARANCE),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "idx:hdr") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                ) {
                    Text(
                        text = "INDEX",
                        color = Kinetic.Ink,
                        fontFamily = Kinetic.Mono,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 2.sp,
                    )
                    KineticIconButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = "Close Index",
                        size = 34.dp,
                        onClick = onClose,
                    )
                }
            }

            if (feed != null && feed.facets.isNotEmpty()) {
                item(key = "idx:facets") {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp),
                    ) {
                        KineticPill(
                            text = "All",
                            selected = activeFacet.isBlank(),
                            onClick = { if (activeFacet.isNotBlank()) onSelectFacet(activeFacet) },
                        )
                        feed.facets.forEach { f ->
                            KineticPill(
                                text = f.label,
                                selected = activeFacet == f.id,
                                onClick = { onSelectFacet(f.id) },
                            )
                        }
                    }
                }
            }

            if (shortcuts.isNotEmpty()) {
                item(key = "idx:shortcuts") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 20.dp)) {
                        Text(
                            text = "QUICK ACCESS",
                            color = Kinetic.Muted,
                            fontFamily = Kinetic.Mono,
                            fontSize = 10.sp,
                            letterSpacing = 1.4.sp,
                        )
                        shortcuts.chunked(2).forEach { pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                pair.forEach { item ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Kinetic.Surface)
                                            .border(Kinetic.BorderWidth, Kinetic.Hairline, RoundedCornerShape(8.dp))
                                            .clickable { Haptics.click(); onOpenItem(item) }
                                            .padding(6.dp),
                                    ) {
                                        GlideImage(
                                            model = item.imageUrl,
                                            contentDescription = item.name,
                                            contentScale = ContentScale.Crop,
                                            loading = placeholder(R.drawable.placeholder),
                                            failure = placeholder(R.drawable.placeholder),
                                            modifier = Modifier.size(40.dp).clip(RoundedCornerShape(5.dp)),
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            text = item.name,
                                            color = Kinetic.Ink,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            itemsIndexed(shelves, key = { i, s -> "idxshelf:$i:${s.title}" }) { _, section ->
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    KineticSectionHeader(title = section.title)
                    Kinetic3dCarousel(
                        items = section.items,
                        key = { i, it -> "idxitem:${section.title}:$i:${it.name}" },
                    ) { _, item, _ ->
                        val isArtist = item is HomeItem.Artist
                        Column(
                            horizontalAlignment = if (isArtist) Alignment.CenterHorizontally else Alignment.Start,
                            modifier = Modifier
                                .width(136.dp)
                                .clickable { Haptics.click(); onOpenItem(item) },
                        ) {
                            if (isArtist) {
                                GlideImage(
                                    model = item.imageUrl,
                                    contentDescription = item.name,
                                    contentScale = ContentScale.Crop,
                                    loading = placeholder(R.drawable.placeholder),
                                    failure = placeholder(R.drawable.placeholder),
                                    modifier = Modifier
                                        .size(136.dp)
                                        .clip(CircleShape)
                                        .background(Kinetic.Surface),
                                )
                            } else {
                                DiscJewelCase3d(
                                    imageUrl = item.imageUrl,
                                    contentDescription = item.name,
                                    showDiscSpindle = false,
                                    modifier = Modifier.size(width = 136.dp, height = 124.dp),
                                )
                            }
                            Spacer(Modifier.height(7.dp))
                            Text(
                                text = item.name,
                                color = Kinetic.Ink,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = if (isArtist) TextAlign.Center else TextAlign.Start,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }
}

// ──────────────────────────────────────────────────────────────────────────
// 2. KINETIC SEARCH — EXACT REF 4 ("UNDER THE RADAR" RADIAL ARC WHEEL!)
// ──────────────────────────────────────────────────────────────────────────

private data class RadarCategory(
    val displayLines: String,
    val title: String,
    val genre: String,
    val fallbackTop: Color,
    val fallbackBottom: Color,
)

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
fun KineticSearchScreen(navController: NavController) {
    val vm: SearchViewModel = viewModel()
    val homeVm: HomeViewModel = viewModel()
    val resultsState by vm.results.collectAsState()
    val homeState by homeVm.home.collectAsState()
    val listState = rememberLazyListState()
    val context = LocalContext.current
    var filterTab by remember { mutableIntStateOf(0) }
    var menuSong by remember { mutableStateOf<SongsModel?>(null) }

    val hasMini = Graph.currentSongState.title.value.isNotBlank()
    val arcBottomPad = if (hasMini) 142.dp else 82.dp

    LaunchedEffect(Unit) {
        homeVm.refreshIfStale()
        TabReselect.search.collect {
            runCatching { listState.animateScrollToItem(0) }
            if (vm.query.isNotBlank()) vm.retry()
        }
    }

    menuSong?.let { sel ->
        SongOptionsSheet(song = sel, navController = navController, context = context, onDismiss = { menuSong = null })
    }

    val categories = remember {
        listOf(
            RadarCategory("Pop\nHits", "Pop", "pop", Color(0xFF1D4ED8), Color(0xFF0A163A)),
            RadarCategory("Indie\n& Alt", "Indie", "indie", Color(0xFF3F6212), Color(0xFF142407)),
            RadarCategory("Rock\nAnthems", "Rock", "rock", Color(0xFF9F1239), Color(0xFF330612)),
            RadarCategory("Hip-Hop\n& Rap", "Hip-Hop", "hip-hop", Color(0xFFB45309), Color(0xFF3B1904)),
            RadarCategory("Lo-Fi\nChill", "Lo-Fi", "lofi", Color(0xFF4338CA), Color(0xFF17134A)),
            RadarCategory("Jazz\nSessions", "Jazz", "jazz", Color(0xFF78350F), Color(0xFF261206)),
            RadarCategory("Electronic\nPulse", "Electronic", "electronic", Color(0xFF0F766E), Color(0xFF062C29)),
            RadarCategory("R&B\nSoul", "R&B", "r-n-b", Color(0xFF6B21A8), Color(0xFF230A3A)),
            RadarCategory("Acoustic\nLive", "Acoustic", "acoustic", Color(0xFF334155), Color(0xFF0F172A)),
            RadarCategory("Classical\nHall", "Classical", "classical", Color(0xFF713F12), Color(0xFF251506)),
        )
    }

    // Pull REAL vibrant artwork covers from the user's live Home feed so the Ref 4 Arc cards look editorial & authentic!
    val realArtworks = remember(homeState) {
        val res = homeState
        if (res is Response.Success) {
            res.data.sections
                .withoutPodcastShows()
                .flatMap { it.items }
                .map { it.imageUrl }
                .filter { it.isNotBlank() }
                .distinct()
                .take(categories.size)
        } else emptyList()
    }

    Box(Modifier.fillMaxSize().background(Kinetic.Bg)) {
        if (vm.query.isBlank()) {
            // ── EXACT Ref 4 Full-Screen Studio Canvas: Minimal Search Bar + Edge-to-Edge Radial Arc overlapping Giant Type! ──
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(bottom = arcBottomPad),
            ) {
                KineticSearchBar(
                    query = vm.query,
                    onQueryChange = { vm.search(it) },
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                )
                UnderTheRadarArcStage(
                    categories = categories,
                    artworks = realArtworks,
                    onSelect = { c -> navController.navigate(categoryRoute(c.genre, c.title)) },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            }
        } else {
            // ── Ultra-Clean Monochrome Search Results (ZERO neon borders, ZERO sci-fi clutter) ──
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(top = 10.dp, bottom = KINETIC_BOTTOM_CLEARANCE),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            ) {
                item(key = "ksearch:bar") {
                    KineticSearchBar(
                        query = vm.query,
                        onQueryChange = { vm.search(it) },
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                }

                item(key = "ksearch:filters") {
                    val labels = listOf("All", "Songs", "Artists", "Albums", "Playlists")
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp),
                    ) {
                        labels.forEachIndexed { idx, label ->
                            KineticPill(text = label, selected = filterTab == idx) { filterTab = idx }
                        }
                    }
                }

                when (val res = resultsState) {
                    is Response.Loading -> {
                        item(key = "ksearch:loading") {
                            Box(Modifier.fillMaxWidth().padding(vertical = 56.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = Kinetic.Ink, strokeWidth = 1.5.dp, modifier = Modifier.size(24.dp))
                            }
                        }
                    }
                    is Response.Error -> {
                        item(key = "ksearch:err") {
                            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                                KineticPill(text = "Retry", selected = true, icon = Icons.Rounded.Refresh) { vm.retry() }
                            }
                        }
                    }
                    is Response.Success -> {
                        val data = res.data

                        if ((filterTab == 0 || filterTab == 2) && data.artists.isNotEmpty()) {
                            item(key = "ksearch:artists") {
                                LaunchedEffect(data.artists) {
                                    data.artists.take(6).forEach { a ->
                                        val uri = if (a.id.isBlank()) "" else if (a.id.contains(':')) a.id else "spotify:artist:${a.id}"
                                        ArtistLogoResolver.prefetch(context, Artwork.ARTIST_LOGO, uri, a.name)
                                    }
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    KineticSectionHeader(title = "Artists")
                                    Kinetic3dCarousel(
                                        items = data.artists.take(12),
                                        key = { _, a: ArtistsModel -> "ka:${a.id}:${a.name}" },
                                    ) { _, artist, _ ->
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier
                                                .width(102.dp)
                                                .clickable {
                                                    Haptics.click()
                                                    navController.navigate(artistRoute(artist.name, artist.id))
                                                },
                                        ) {
                                            GlideImage(
                                                model = artist.coverUri,
                                                contentDescription = artist.name,
                                                contentScale = ContentScale.Crop,
                                                failure = placeholder(R.drawable.placeholder),
                                                loading = placeholder(R.drawable.placeholder),
                                                modifier = Modifier
                                                    .size(88.dp)
                                                    .clip(CircleShape)
                                                    .background(Kinetic.Surface),
                                            )
                                            Spacer(Modifier.height(7.dp))
                                            Text(
                                                artist.name,
                                                color = Kinetic.Ink,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                textAlign = TextAlign.Center,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if ((filterTab == 0 || filterTab == 1) && data.songs.isNotEmpty()) {
                            item(key = "ksearch:songs:hdr") {
                                KineticSectionHeader(title = "Songs")
                            }
                            itemsIndexed(data.songs.take(if (filterTab == 0) 10 else 30), key = { i, s -> "ks:$i:${s.id}:${s.url}" }) { idx, song ->
                                KineticSongRow(
                                    song = song,
                                    index = idx + 1,
                                    isActive = Graph.currentSongState.songId.value == song.id && Graph.currentSongState.title.value == song.title,
                                    isPlaying = Graph.currentSongState.playingState.value,
                                    modifier = Modifier.padding(horizontal = 20.dp),
                                    onClick = {
                                        vm.startRadioFromSong(song)
                                        SongPlayer.playSong(song.url, context, songs = listOf(song))
                                        Graph.currentSongState.updateSongState(song.coverUri, song.title, song.singer, true, song.id, 0, song.album)
                                    },
                                    onMore = { menuSong = song },
                                )
                            }
                        }

                        if ((filterTab == 0 || filterTab == 3) && data.albums.isNotEmpty()) {
                            item(key = "ksearch:albums") {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    KineticSectionHeader(title = "Albums")
                                    Kinetic3dCarousel(
                                        items = data.albums.take(12),
                                        key = { _, a: AlbumsModel -> "kalb:${a.spotifyId}:${a.name}" },
                                    ) { _, alb, _ ->
                                        Column(
                                            modifier = Modifier
                                                .width(146.dp)
                                                .clickable {
                                                    Haptics.click()
                                                    navController.navigate(albumRoute(alb.name, alb.artists, alb.spotifyId))
                                                },
                                        ) {
                                            DiscJewelCase3d(
                                                imageUrl = alb.coverUri,
                                                contentDescription = alb.name,
                                                showDiscSpindle = false,
                                                modifier = Modifier.size(width = 146.dp, height = 132.dp),
                                            )
                                            Spacer(Modifier.height(7.dp))
                                            Text(alb.name, color = Kinetic.Ink, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(alb.artists, color = Kinetic.Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        }

                        if ((filterTab == 0 || filterTab == 4) && data.playlists.isNotEmpty()) {
                            item(key = "ksearch:pl:hdr") {
                                KineticSectionHeader(title = "Playlists")
                            }
                            items(data.playlists.take(10), key = { "kpl:${it.spotifyId}:${it.name}" }) { pl ->
                                KineticLibraryEntryRow(
                                    entry = pl,
                                    modifier = Modifier.padding(horizontal = 20.dp),
                                    onClick = { navController.navigate(playlistRoute(pl.spotifyId, pl.name)) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KineticSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(50)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Kinetic.Surface)
            .border(Kinetic.BorderWidth, Kinetic.Hairline, shape)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Icon(Icons.Rounded.Search, contentDescription = null, tint = Kinetic.Muted, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (query.isBlank()) {
                Text("Search artists, tracks, albums…", color = Kinetic.Muted, fontSize = 14.sp)
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(color = Kinetic.Ink, fontSize = 14.sp, fontWeight = FontWeight.Normal),
                cursorBrush = SolidColor(Kinetic.Ink),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isNotBlank()) {
            Icon(
                Icons.Rounded.Clear,
                contentDescription = "Clear",
                tint = Kinetic.Ink,
                modifier = Modifier.size(18.dp).clickable { Haptics.click(); onQueryChange("") },
            )
        }
    }
}

/**
 * **EXACT Ref 4 (`Under The Radar — Motion Designers`)**:
 * - **Layer 1 (BEHIND CARDS)**: Massive tight-tracked editorial display typography (`54sp`, `-2.4sp`
 *   tracking) at top (`"Explore\nThe Sound"`) and bottom (live active genre name) so the tall vertical
 *   cards physically overlap and partially cover the giant letters!
 * - **Layer 2 (IN FRONT)**: Large edge-to-edge vertical portrait cards (`178×248 dp`, `16dp` radius)
 *   showing real vibrant full-bleed artwork riding along a wide convex circular arc (`rotZ -38°..+38°`).
 */
@OptIn(ExperimentalGlideComposeApi::class)
@Composable
private fun UnderTheRadarArcStage(
    categories: List<RadarCategory>,
    artworks: List<String>,
    onSelect: (RadarCategory) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val pose = LocalSpatialParallax.current
    val parallaxOn = KineticPref.parallax3d
    val wheelPos = remember { Animatable(2f) }

    BoxWithConstraints(
        modifier = modifier
            .pointerInput(categories.size) {
                val tracker = VelocityTracker()
                detectHorizontalDragGestures(
                    onDragStart = { tracker.resetTracking() },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        tracker.addPosition(change.uptimeMillis, change.position)
                        scope.launch {
                            val next = (wheelPos.value - dragAmount / 175f).coerceIn(0f, (categories.size - 1).toFloat())
                            wheelPos.snapTo(next)
                        }
                    },
                    onDragEnd = {
                        val vx = tracker.calculateVelocity().x
                        scope.launch {
                            val target = (wheelPos.value - vx / 1450f).roundToInt().coerceIn(0, categories.size - 1).toFloat()
                            wheelPos.animateTo(target, Kinetic.morphSpring())
                        }
                    },
                )
            },
    ) {
        val wPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val cur = wheelPos.value
        val activeIdx = cur.roundToInt().coerceIn(0, categories.lastIndex)
        val activeCategory = categories[activeIdx]
        val px = if (parallaxOn) pose.x else 0f
        val py = if (parallaxOn) pose.y else 0f

        // ── LAYER 1 (BEHIND): Massive crisp editorial display typography overlapped by the cards! ──
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 18.dp, bottom = 14.dp, start = 14.dp, end = 14.dp)
                .graphicsLayer {
                    translationX = -px * 18.dp.toPx()
                    translationY = -py * 14.dp.toPx()
                },
        ) {
            Text(
                text = "Explore\nThe Sound",
                color = Kinetic.Ink,
                fontSize = 54.sp,
                lineHeight = 49.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = (-2.4).sp,
                textAlign = TextAlign.Center,
            )
            Crossfade(targetState = activeCategory.displayLines, animationSpec = tween(220), label = "radarBottomType") { lines ->
                Text(
                    text = lines,
                    color = Kinetic.Ink,
                    fontSize = 52.sp,
                    lineHeight = 47.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = (-2.3).sp,
                    textAlign = TextAlign.Center,
                )
            }
        }

        // ── LAYER 2 (IN FRONT): Large edge-to-edge vertical portrait cards along convex circular arc! ──
        val radiusPx = maxOf(wPx * 1.18f, 410f)
        val stepAngleDeg = 21f

        val visibleOrder = remember(categories.size, (cur * 4f).roundToInt()) {
            val minI = (cur - 3.2f).toInt().coerceAtLeast(0)
            val maxI = (cur + 3.2f).toInt().coerceAtMost(categories.lastIndex)
            (minI..maxI).sortedByDescending { abs(it - cur) }
        }

        visibleOrder.forEach { idx ->
            androidx.compose.runtime.key(idx) {
                val cat = categories[idx]
                val rel = idx - cur
                val angleDeg = rel * stepAngleDeg
                val angleRad = angleDeg * (PI / 180.0)
                val dx = (sin(angleRad) * radiusPx).toFloat() + px * 14f
                val dy = ((1.0 - cos(angleRad)) * radiusPx).toFloat() + py * 10f
                val focus = (1f - (abs(rel) / 2.2f).coerceIn(0f, 1f))
                val cardShape = RoundedCornerShape(16.dp)
                val artUrl = artworks.getOrNull(idx % artworks.size.coerceAtLeast(1)).orEmpty()

                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(width = 178.dp, height = 248.dp)
                        .offset { IntOffset(dx.roundToInt(), (dy - 4.dp.toPx()).roundToInt()) }
                        .graphicsLayer {
                            rotationZ = angleDeg
                            rotationY = -rel * 6f + px * 8f
                            rotationX = -py * 7f
                            val sc = 0.90f + 0.12f * focus
                            scaleX = sc
                            scaleY = sc
                            cameraDistance = 12f * this.density
                            shadowElevation = (10 + 18 * focus).dp.toPx()
                            shape = cardShape
                            clip = true
                        }
                        .background(Brush.verticalGradient(listOf(cat.fallbackTop, cat.fallbackBottom)))
                        .clickable {
                            Haptics.click()
                            if (abs(rel) > 0.35f) {
                                scope.launch { wheelPos.animateTo(idx.toFloat(), Kinetic.morphSpring()) }
                            } else {
                                onSelect(cat)
                            }
                        },
                ) {
                    if (artUrl.isNotBlank()) {
                        GlideImage(
                            model = artUrl,
                            contentDescription = cat.title,
                            contentScale = ContentScale.Crop,
                            loading = placeholder(R.drawable.placeholder),
                            failure = placeholder(R.drawable.placeholder),
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    // Subtle bottom scrim ONLY for clean quiet corner label on centered card
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    0.65f to Color.Transparent,
                                    1f to Color.Black.copy(alpha = 0.56f),
                                ),
                            ),
                    )
                    Text(
                        text = cat.title.uppercase(),
                        color = Color.White.copy(alpha = (0.55f + 0.45f * focus).coerceIn(0f, 1f)),
                        fontFamily = Kinetic.Mono,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.4.sp,
                        modifier = Modifier.align(Alignment.BottomStart).padding(14.dp),
                    )
                }
            }
        }
    }
}

// ──────────────────────────────────────────────────────────────────────────
// 3. KINETIC LIBRARY — EXACT REF 6 ("AWSMD" 4-MODE MORPHING GALLERY!)
// ──────────────────────────────────────────────────────────────────────────

private data class LibraryMorphCard(
    val id: String,
    val title: String,
    val subtitle: String,
    val imageUrl: String,
    val isCircle: Boolean,
    val onOpen: () -> Unit,
)

private data class LibraryCardPose(
    val index: Int,
    val tx: Float,
    val ty: Float,
    val zDepth: Float,
    val rotX: Float,
    val rotY: Float,
    val rotZ: Float,
    val scale: Float,
    val alpha: Float,
)

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
fun KineticLibraryScreen(navController: NavController) {
    val vm: LibraryViewModel = viewModel()
    val entriesRes by vm.entries.collectAsState()
    val artists by vm.followedArtists.collectAsState()
    val context = LocalContext.current
    val likedTitle = stringResource(R.string.collection_liked_songs_title)

    val mode = KineticPref.libraryMode
    val listState = rememberLazyListState()
    var listFilter by remember { mutableIntStateOf(0) } // 0=All, 1=Playlists, 2=Albums, 3=Artists
    val hasMini = Graph.currentSongState.title.value.isNotBlank()
    val stageBottomInset = if (hasMini) 146.dp else 86.dp

    LaunchedEffect(Unit) {
        KineticPref.ensureLoaded(context)
        TabReselect.library.collect {
            runCatching { listState.animateScrollToItem(0) }
            vm.refresh()
        }
    }
    LaunchedEffect(artists) {
        artists.take(8).forEach { a ->
            val uri = if (a.id.isBlank()) "" else if (a.id.contains(':')) a.id else "spotify:artist:${a.id}"
            ArtistLogoResolver.prefetch(context, Artwork.ARTIST_LOGO, uri, a.name)
        }
    }

    val allEntries = (entriesRes as? Response.Success)?.data.orEmpty()

    // Unified visual gallery items for Ref 6's Flat / Tilt / Ring continuous morph!
    val morphCards = remember(allEntries, artists, likedTitle) {
        val out = mutableListOf<LibraryMorphCard>()
        allEntries.forEach { e ->
            if (out.size >= 16) return@forEach
            val sub = e.subtitle.ifBlank { e.artists }.ifBlank { if (e.isPlaylist) "Playlist" else "Album" }
            out += LibraryMorphCard(
                id = "e:${e.uri}:${e.spotifyId}:${e.name}",
                title = e.name,
                subtitle = sub,
                imageUrl = e.coverUri,
                isCircle = false,
                onOpen = {
                    when {
                        e.isFolder -> navController.navigate(folderRoute(e.folderUri, e.name))
                        e.isPlaylist -> navController.navigate(playlistRoute(e.spotifyId, e.name))
                        else -> navController.navigate(albumRoute(e.name, e.artists, e.spotifyId))
                    }
                },
            )
        }
        artists.forEach { a ->
            if (out.size >= 16) return@forEach
            out += LibraryMorphCard(
                id = "a:${a.id}:${a.name}",
                title = a.name,
                subtitle = "Artist",
                imageUrl = a.coverUri,
                isCircle = true,
                onOpen = { navController.navigate(artistRoute(a.name, a.id)) },
            )
        }
        out
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Kinetic.Bg, Kinetic.Bg, Kinetic.BgVignette))),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // ── EXACT Ref 6 ("AWSMD") Top Bar: `YOUR LIBRARY` left · `[ Flat | Tilt | Ring | List ]` right! ──
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
            ) {
                Text(
                    text = "YOUR LIBRARY",
                    color = Kinetic.Muted,
                    fontFamily = Kinetic.Mono,
                    fontSize = 10.sp,
                    letterSpacing = 1.4.sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    KineticLibraryMode.entries.forEach { m ->
                        val sel = mode == m
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (sel) Kinetic.PillActiveBg else Color.Transparent)
                                .border(Kinetic.BorderWidth, if (sel) Color.Transparent else Kinetic.StrongBorder, RoundedCornerShape(50))
                                .clickable {
                                    Haptics.click()
                                    KineticPref.setLibraryMode(context, m)
                                }
                                .padding(horizontal = 11.dp, vertical = 5.dp),
                        ) {
                            Text(
                                text = m.label,
                                color = if (sel) Kinetic.PillActiveFg else Kinetic.Ink,
                                fontSize = 11.sp,
                                fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }

            if (mode == KineticLibraryMode.LIST) {
                // ── Clean Editorial Spotify-Style List Mode (Liked, Downloads, Local, Jam + full catalog) ──
                val shownEntries = when (listFilter) {
                    1 -> allEntries.filter { it.isPlaylist || it.isFolder }
                    2 -> allEntries.filter { !it.isPlaylist && !it.isFolder }
                    3 -> emptyList()
                    else -> allEntries
                }

                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(top = 6.dp, bottom = KINETIC_BOTTOM_CLEARANCE),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                ) {
                    item(key = "klib:shortcuts") {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 20.dp),
                        ) {
                            KineticPill(text = likedTitle, icon = Icons.Rounded.Favorite) { navController.navigate(Routes.Liked.route) }
                            KineticPill(text = "Downloads", icon = Icons.Rounded.Download) { navController.navigate(Routes.Downloads.route) }
                            KineticPill(text = "Local Files", icon = Icons.Rounded.Folder) { navController.navigate(Routes.LocalFiles.route) }
                            KineticPill(text = "Lobo Jam", icon = Icons.Rounded.Groups) { LoboJamManager.openSheet() }
                        }
                    }

                    item(key = "klib:filters") {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 20.dp, vertical = 4.dp),
                        ) {
                            listOf("All", "Playlists", "Albums", "Artists").forEachIndexed { idx, label ->
                                KineticPill(text = label, selected = listFilter == idx) { listFilter = idx }
                            }
                        }
                    }

                    if (listFilter == 0 || listFilter == 3) {
                        items(artists, key = { "klibA:${it.id}:${it.name}" }) { artist ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { Haptics.click(); navController.navigate(artistRoute(artist.name, artist.id)) }
                                    .padding(horizontal = 20.dp, vertical = 7.dp),
                            ) {
                                GlideImage(
                                    model = artist.coverUri,
                                    contentDescription = artist.name,
                                    contentScale = ContentScale.Crop,
                                    failure = placeholder(R.drawable.placeholder),
                                    loading = placeholder(R.drawable.placeholder),
                                    modifier = Modifier.size(48.dp).clip(CircleShape).background(Kinetic.Surface),
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(artist.name, color = Kinetic.Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("Artist", color = Kinetic.Muted, fontSize = 12.sp)
                                }
                                Icon(Icons.Rounded.Person, contentDescription = null, tint = Kinetic.Subtle, modifier = Modifier.size(16.dp))
                            }
                        }
                    }

                    items(shownEntries, key = { "klibE:${it.uri}:${it.spotifyId}:${it.name}" }) { entry ->
                        KineticLibraryEntryRow(
                            entry = entry,
                            modifier = Modifier.padding(horizontal = 20.dp),
                            onClick = {
                                when {
                                    entry.isFolder -> navController.navigate(folderRoute(entry.folderUri, entry.name))
                                    entry.isPlaylist -> navController.navigate(playlistRoute(entry.spotifyId, entry.name))
                                    else -> navController.navigate(albumRoute(entry.name, entry.artists, entry.spotifyId))
                                }
                            },
                        )
                    }
                }
            } else {
                // ── Subtle Quick-Access Strip (Liked · Downloads · Local) + Continuous AWSMD Morph Stage! ──
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = likedTitle,
                        color = Kinetic.Muted,
                        fontSize = 11.sp,
                        modifier = Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { Haptics.click(); navController.navigate(Routes.Liked.route) },
                    )
                    Text(
                        text = "Downloads",
                        color = Kinetic.Muted,
                        fontSize = 11.sp,
                        modifier = Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { Haptics.click(); navController.navigate(Routes.Downloads.route) },
                    )
                    Text(
                        text = "Local Files",
                        color = Kinetic.Muted,
                        fontSize = 11.sp,
                        modifier = Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { Haptics.click(); navController.navigate(Routes.LocalFiles.route) },
                    )
                }

                AwsmdMorphLibraryStage(
                    cards = morphCards,
                    mode = mode,
                    bottomInset = stageBottomInset,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * **EXACT Ref 6 (`AWSMD`) Continuous Shared-Element 3D Morph Stage**:
 * The EXACT SAME library cards smoothly spring-morph in real time between:
 * - **`FLAT`**: Rotating 2D circular gallery ring of covers.
 * - **`TILT`**: Horizontal undulating tilted 3D perspective wave.
 * - **`RING`**: Dramatic angled 3D perspective orbital halo ring with depth scaling & live Eye Tracking!
 */
@OptIn(ExperimentalGlideComposeApi::class)
@Composable
private fun AwsmdMorphLibraryStage(
    cards: List<LibraryMorphCard>,
    mode: KineticLibraryMode,
    bottomInset: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val pose = LocalSpatialParallax.current
    val parallaxOn = KineticPref.parallax3d
    val spinPos = remember { Animatable(0f) }

    if (cards.isEmpty()) {
        Box(modifier, contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Kinetic.Ink, strokeWidth = 1.5.dp, modifier = Modifier.size(22.dp))
        }
        return
    }

    BoxWithConstraints(
        modifier = modifier
            .pointerInput(cards.size) {
                val tracker = VelocityTracker()
                detectHorizontalDragGestures(
                    onDragStart = { tracker.resetTracking() },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        tracker.addPosition(change.uptimeMillis, change.position)
                        scope.launch {
                            spinPos.snapTo(spinPos.value - dragAmount / 135f)
                        }
                    },
                    onDragEnd = {
                        val vx = tracker.calculateVelocity().x
                        scope.launch {
                            val target = (spinPos.value - vx / 1200f).roundToInt().toFloat()
                            spinPos.animateTo(target, Kinetic.morphSpring())
                        }
                    },
                )
            },
    ) {
        val wPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val hPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val bottomInsetPx = with(LocalDensity.current) { bottomInset.toPx() }
        val n = cards.size
        val cur = spinPos.value
        val activeIdx = ((cur.roundToInt() % n) + n) % n
        val px = if (parallaxOn) pose.x else 0f
        val py = if (parallaxOn) pose.y else 0f

        // Compute target 3D spatial pose per card for the current mode (fixed order + zIndex for silky morph!)
        val poses = (0 until n).map { i ->
            // Signed shortest circular distance from current active slot
            var delta = (i - cur) % n
            if (delta > n * 0.5f) delta -= n
            if (delta < -n * 0.5f) delta += n
            val theta = (delta / n.coerceAtLeast(1)) * (2.0 * PI) // 0 = front bottom/center

            when (mode) {
                KineticLibraryMode.FLAT -> {
                    // Exact Ref 6 Flat: crisp 2D circular orbit ring around center!
                    val r = minOf(wPx * 0.34f, (hPx - bottomInsetPx) * 0.32f).coerceAtLeast(95f)
                    val cx = (sin(theta) * r).toFloat()
                    val cy = (cos(theta) * r).toFloat() - hPx * 0.08f
                    val focus = (1f - (abs(delta) / 2.5f)).coerceIn(0f, 1f)
                    LibraryCardPose(
                        index = i,
                        tx = cx + px * 10f,
                        ty = cy + py * 8f,
                        zDepth = focus,
                        rotX = -py * 6f,
                        rotY = px * 6f,
                        rotZ = -(theta * 180.0 / PI).toFloat() * 0.08f,
                        scale = 0.72f + 0.34f * focus,
                        alpha = 0.78f + 0.22f * focus,
                    )
                }
                KineticLibraryMode.TILT -> {
                    // Exact Ref 6 Tilt: horizontal undulating 3D tilted wave!
                    val focus = (1f - (abs(delta) / 2.2f)).coerceIn(0f, 1f)
                    val tx = delta * (wPx * 0.27f) + px * 14f
                    val ty = sin(delta * 0.85).toFloat() * 44f - hPx * 0.08f + py * 10f
                    val vis = if (abs(delta) > 3.6f) 0f else (1f - abs(delta) / 3.8f).coerceIn(0.18f, 1f)
                    LibraryCardPose(
                        index = i,
                        tx = tx,
                        ty = ty,
                        zDepth = focus,
                        rotX = 12f - py * 8f,
                        rotY = -28f - delta * 5f + px * 10f,
                        rotZ = 7f * cos(delta * 0.7).toFloat(),
                        scale = 0.78f + 0.34f * focus,
                        alpha = vis,
                    )
                }
                else -> {
                    // Exact Ref 6 Ring: dramatic angled 3D perspective orbital halo!
                    val rx = wPx * 0.41f
                    val ry = hPx * 0.145f
                    val depthZ = cos(theta).toFloat() // +1 = closest front, -1 = farthest back
                    val tx = (sin(theta) * rx).toFloat() + px * (16f * (0.6f + 0.4f * depthZ))
                    val ty = (depthZ * ry - hPx * 0.08f) + py * (12f * (0.6f + 0.4f * depthZ))
                    val sc = (0.56f + 0.56f * ((depthZ + 1f) * 0.5f)).coerceIn(0.46f, 1.16f)
                    LibraryCardPose(
                        index = i,
                        tx = tx,
                        ty = ty,
                        zDepth = depthZ,
                        rotX = 16f - py * 11f,
                        rotY = (-sin(theta).toFloat() * 52f) + px * 11f,
                        rotZ = (-sin(theta).toFloat() * 6f),
                        scale = sc,
                        alpha = (0.34f + 0.66f * ((depthZ + 1f) * 0.5f)).coerceIn(0.28f, 1f),
                    )
                }
            }
        }

        // Keep stable composition order (0 until n) and apply dynamic zIndex so spring animations never reset!
        poses.forEach { p ->
            androidx.compose.runtime.key(p.index) {
                val card = cards[p.index]
                val animTx by animateFloatAsState(p.tx, Kinetic.morphSpring(), label = "amx${p.index}")
                val animTy by animateFloatAsState(p.ty, Kinetic.morphSpring(), label = "amy${p.index}")
                val animRx by animateFloatAsState(p.rotX, Kinetic.morphSpring(), label = "amrx${p.index}")
                val animRy by animateFloatAsState(p.rotY, Kinetic.morphSpring(), label = "amry${p.index}")
                val animRz by animateFloatAsState(p.rotZ, Kinetic.morphSpring(), label = "amrz${p.index}")
                val animSc by animateFloatAsState(p.scale, Kinetic.morphSpring(), label = "amsc${p.index}")
                val animAl by animateFloatAsState(p.alpha, tween(220), label = "amal${p.index}")

                if (animAl > 0.02f) {
                    val shape = if (card.isCircle) CircleShape else RoundedCornerShape(8.dp)
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .zIndex(p.zDepth + 2f)
                            .size(116.dp)
                            .offset { IntOffset(animTx.roundToInt(), animTy.roundToInt()) }
                            .graphicsLayer {
                                rotationX = animRx
                                rotationY = animRy
                                rotationZ = animRz
                                scaleX = animSc
                                scaleY = animSc
                                alpha = animAl
                                cameraDistance = 10.5f * this.density
                                shadowElevation = if (p.index == activeIdx) 18.dp.toPx() else 6.dp.toPx()
                                this.shape = shape
                                clip = true
                            }
                            .background(Kinetic.Surface)
                            .clickable {
                                Haptics.click()
                                if (p.index != activeIdx) {
                                    var d = (p.index - cur) % n
                                    if (d > n * 0.5f) d -= n
                                    if (d < -n * 0.5f) d += n
                                    scope.launch { spinPos.animateTo(cur + d, Kinetic.morphSpring()) }
                                } else {
                                    card.onOpen()
                                }
                            },
                    ) {
                        GlideImage(
                            model = card.imageUrl,
                            contentDescription = card.title,
                            contentScale = ContentScale.Crop,
                            loading = placeholder(R.drawable.placeholder),
                            failure = placeholder(R.drawable.placeholder),
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }

        // ── Active Card Title + Exact Ref 6 Bottom HUD (`SCROLL TO EXPLORE` left · `01 — 16` right) ──
        val activeCard = cards[activeIdx]
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = bottomInset + 8.dp),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {
                    Haptics.click()
                    activeCard.onOpen()
                },
            ) {
                Text(
                    text = activeCard.title,
                    color = Kinetic.Ink,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = (-0.4).sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = activeCard.subtitle,
                    color = Kinetic.Muted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "SCROLL TO EXPLORE",
                    color = Kinetic.Subtle,
                    fontFamily = Kinetic.Mono,
                    fontSize = 9.sp,
                    letterSpacing = 1.4.sp,
                )
                Text(
                    text = "${String.format("%02d", activeIdx + 1)} — ${String.format("%02d", n)}",
                    color = Kinetic.Muted,
                    fontFamily = Kinetic.Mono,
                    fontSize = 10.sp,
                    letterSpacing = 1.sp,
                )
            }
        }
    }
}

// ──────────────────────────────────────────────────────────────────────────
// SHARED CLEAN HAIRLINE EDITORIAL ROWS (ZERO CHUNKY BOXED CARDS!)
// ──────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
internal fun KineticSongRow(
    song: SongsModel,
    index: Int? = null,
    isActive: Boolean = false,
    isPlaying: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onMore: () -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(if (isActive) Kinetic.SurfaceRaised else Color.Transparent)
                .clickable {
                    Haptics.click()
                    onClick()
                }
                .padding(horizontal = 6.dp, vertical = 8.dp),
        ) {
            if (index != null) {
                Text(
                    text = String.format("%02d", index),
                    color = if (isActive) Kinetic.Ink else Kinetic.Subtle,
                    fontFamily = Kinetic.Mono,
                    fontSize = 10.sp,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(24.dp),
                )
            }
            GlideImage(
                model = song.coverUri,
                contentDescription = song.title,
                contentScale = ContentScale.Crop,
                failure = placeholder(R.drawable.placeholder),
                loading = placeholder(R.drawable.placeholder),
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Kinetic.Surface),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    color = Kinetic.Ink,
                    fontSize = 14.sp,
                    fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (isActive && isPlaying) "▶  ${song.singer}" else song.singer,
                    color = Kinetic.Muted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable {
                        Haptics.click()
                        onMore()
                    },
            ) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "More", tint = Kinetic.Muted, modifier = Modifier.size(18.dp))
            }
        }
        HorizontalDivider(color = Kinetic.Hairline, thickness = 0.5.dp)
    }
}

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
private fun KineticLibraryEntryRow(
    entry: LibraryEntry,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    Haptics.click()
                    onClick()
                }
                .padding(vertical = 8.dp),
        ) {
            GlideImage(
                model = entry.coverUri,
                contentDescription = entry.name,
                contentScale = ContentScale.Crop,
                failure = placeholder(R.drawable.placeholder),
                loading = placeholder(R.drawable.placeholder),
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Kinetic.Surface),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(entry.name, color = Kinetic.Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = entry.subtitle.ifBlank { entry.artists }.ifBlank { if (entry.isPlaylist) "Playlist" else "Album" }
                Text(sub, color = Kinetic.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(
                imageVector = when {
                    entry.isFolder -> Icons.Rounded.Folder
                    entry.isPlaylist -> Icons.Rounded.LibraryMusic
                    else -> Icons.Rounded.Album
                },
                contentDescription = null,
                tint = Kinetic.Subtle,
                modifier = Modifier.size(16.dp),
            )
        }
        HorizontalDivider(color = Kinetic.Hairline, thickness = 0.5.dp)
    }
}
