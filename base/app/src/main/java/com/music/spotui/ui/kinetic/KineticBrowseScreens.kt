package com.music.spotui.ui.kinetic

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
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
import com.music.spotui.ui.look.SpatialParallaxPref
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

internal val KINETIC_BOTTOM_CLEARANCE = 166.dp

// ──────────────────────────────────────────────────────────────────────────
// 1. KINETIC HOME SCREEN — Ref 2 (3D Wireframe Z-Corridor) + Ref 3 (3D Wave)
// ──────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
fun KineticHomeScreen(navController: NavController) {
    val vm: HomeViewModel = viewModel()
    val state by vm.home.collectAsState()
    val jam by LoboJamManager.state.collectAsState()
    val listState = rememberLazyListState()
    val context = LocalContext.current
    val likedLabel = stringResource(R.string.collection_liked_songs_title)

    LaunchedEffect(Unit) {
        KineticPref.ensureLoaded(context)
        vm.refreshIfStale()
    }
    LaunchedEffect(Unit) {
        TabReselect.home.collect {
            runCatching { listState.animateScrollToItem(0) }
            vm.refresh()
        }
    }

    val totalItemsCount = remember(state) {
        val s = (state as? Response.Success)?.data?.sections?.size ?: 0
        (s + 3).coerceAtLeast(1)
    }

    Box(Modifier.fillMaxSize()) {
        // Hollow-Box 3D perspective wireframe corridor reacting to scroll + 3D Eye Tracker!
        KineticCorridorBackground(
            scrollOffsetPx = { listState.firstVisibleItemIndex * 220f + listState.firstVisibleItemScrollOffset },
        )

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = 10.dp, bottom = KINETIC_BOTTOM_CLEARANCE),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // ── Minimalist Spatial HUD Header ──
            item(key = "kinetic:home:header") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF0A0A0D))
                                .border(Kinetic.BorderWidth, Kinetic.StrongBorder, RoundedCornerShape(10.dp)),
                        ) {
                            Image(
                                painter = painterResource(R.drawable.ic_launcher_foreground),
                                contentDescription = "Lobo",
                                modifier = Modifier.size(40.dp),
                            )
                        }
                        Column {
                            Text(
                                text = "LOBO",
                                color = Kinetic.Ink,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 1.6.sp,
                            )
                            Text(
                                text = if (SpatialParallaxPref.faceLocked) "KINETIC · EYE 3D" else "KINETIC 3D",
                                color = if (SpatialParallaxPref.faceLocked) Kinetic.Accent else Kinetic.Muted,
                                fontFamily = Kinetic.Mono,
                                fontSize = 9.sp,
                                letterSpacing = 1.1.sp,
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                        // Replay Viewfinder Landing Page (Ref 5)
                        KineticIconButton(
                            icon = Icons.Rounded.CropFree,
                            contentDescription = "Landing Spotlight",
                            size = 36.dp,
                            onClick = { KineticLandingController.replay() },
                        )
                        // Quick Dark Obsidian <-> Studio Light switch
                        KineticIconButton(
                            icon = if (Kinetic.isLight) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                            contentDescription = "Switch Theme",
                            size = 36.dp,
                            onClick = { KineticPref.toggleThemeMode(context) },
                        )
                        // Lobo Jam
                        KineticIconButton(
                            icon = Icons.Rounded.Groups,
                            contentDescription = "Lobo Jam",
                            size = 36.dp,
                            tint = if (jam.isConnected) Kinetic.Accent else Kinetic.Ink,
                            onClick = { LoboJamManager.openSheet() },
                        )
                        // Settings
                        KineticIconButton(
                            icon = Icons.Rounded.Settings,
                            contentDescription = "Settings",
                            size = 36.dp,
                            onClick = { navController.navigate(Routes.Settings.route) },
                        )
                    }
                }
            }

            // ── Wave | Shelf 3D Carousel Mode Switcher + Facets (Ref 3) ──
            when (val res = state) {
                is Response.Loading -> {
                    item(key = "kinetic:home:loading") {
                        Box(Modifier.fillMaxWidth().padding(vertical = 84.dp), contentAlignment = Alignment.Center) {
                            KineticCard(containerColor = Kinetic.SurfaceGlass, cornerRadius = 50.dp) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 14.dp),
                                ) {
                                    CircularProgressIndicator(color = Kinetic.Accent, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = "LOADING CORRIDOR…",
                                        color = Kinetic.Ink,
                                        fontFamily = Kinetic.Mono,
                                        fontSize = 11.sp,
                                        letterSpacing = 1.2.sp,
                                    )
                                }
                            }
                        }
                    }
                }
                is Response.Error -> {
                    item(key = "kinetic:home:error") {
                        KineticCard(
                            containerColor = Kinetic.SurfaceGlass,
                            modifier = Modifier.padding(horizontal = 20.dp),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth().padding(24.dp),
                            ) {
                                Text(stringResource(R.string.page_load_failed), color = Kinetic.Ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                KineticPill(text = "RETRY", selected = true, icon = Icons.Rounded.Refresh) { vm.retry() }
                            }
                        }
                    }
                }
                is Response.Success -> {
                    val feed: HomeFeedModel = res.data
                    val cleaned = feed.sections
                        .withoutPodcastShows()
                        .let { if (HideDjPref.on) it.withoutDj() else it }
                    val untitledGrid = cleaned.firstOrNull { it.title.isBlank() }?.items
                    val shortcuts = homeShortcuts(
                        grid = untitledGrid,
                        feedEmpty = cleaned.isEmpty(),
                        facet = vm.facet.value,
                        likedName = likedLabel,
                    ).orEmpty()
                    val shelves = cleaned.filter { it.title.isNotBlank() }

                    // Facets + DISC™ Wave/Shelf switcher pill
                    item(key = "kinetic:home:controls") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 20.dp),
                        ) {
                            KineticPill(
                                text = "All",
                                selected = vm.facet.value.isBlank(),
                                onClick = { if (vm.facet.value.isNotBlank()) vm.selectFacet(vm.facet.value) },
                            )
                            feed.facets.forEach { f ->
                                KineticPill(
                                    text = f.label,
                                    selected = vm.facet.value == f.id,
                                    onClick = { vm.selectFacet(f.id) },
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                            // Ref 3 Mode Toggle: Wave | Shelf
                            KineticCarouselMode.entries.forEach { m ->
                                KineticPill(
                                    text = m.label,
                                    selected = KineticPref.carouselMode == m,
                                    accentDot = if (KineticPref.carouselMode == m) Kinetic.Accent else null,
                                    onClick = { KineticPref.setCarouselMode(context, m) },
                                )
                            }
                        }
                    }

                    // 2-column spatial shortcut tiles
                    if (shortcuts.isNotEmpty()) {
                        item(key = "kinetic:home:shortcuts") {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .padding(horizontal = 20.dp)
                                    .kineticCorridorRow(listState, itemIndex = 2, tiltFactor = 0.7f),
                            ) {
                                shortcuts.chunked(2).forEach { pair ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        pair.forEach { item ->
                                            KineticCard(
                                                containerColor = Kinetic.SurfaceGlass,
                                                cornerRadius = 14.dp,
                                                modifier = Modifier.weight(1f),
                                                onClick = { openKineticHomeItem(navController, context, item) },
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.fillMaxWidth().padding(6.dp),
                                                ) {
                                                    GlideImage(
                                                        model = item.imageUrl,
                                                        contentDescription = item.name,
                                                        contentScale = ContentScale.Crop,
                                                        failure = placeholder(R.drawable.placeholder),
                                                        loading = placeholder(R.drawable.placeholder),
                                                        modifier = Modifier
                                                            .size(44.dp)
                                                            .clip(RoundedCornerShape(10.dp))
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

                    // 3D Corridor Shelves with Lightweight 3D Wave/Shelf Horizontal Carousels!
                    val baseOffset = if (shortcuts.isNotEmpty()) 3 else 2
                    itemsIndexed(shelves, key = { idx, s -> "kshelf:$idx:${s.title}" }) { sIdx, section ->
                        KineticHomeShelf(
                            displayIndex = sIdx + 1,
                            section = section,
                            listState = listState,
                            rowIndex = baseOffset + sIdx,
                            navController = navController,
                            context = context,
                        )
                    }
                }
            }
        }

        // Right-edge minimal vertical Z-depth tick ruler HUD (Ref 2)
        KineticDepthRuler(
            listState = listState,
            totalCount = totalItemsCount,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 6.dp),
        )
    }
}

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
private fun KineticHomeShelf(
    displayIndex: Int,
    section: HomeSection,
    listState: androidx.compose.foundation.lazy.LazyListState,
    rowIndex: Int,
    navController: NavController,
    context: android.content.Context,
) {
    LaunchedEffect(section.title, section.items.size) {
        section.items.filterIsInstance<HomeItem.Artist>().take(5).forEach { a ->
            val uri = if (a.id.isBlank()) "" else if (a.id.contains(':')) a.id else "spotify:artist:${a.id}"
            ArtistLogoResolver.prefetch(context, Artwork.ARTIST_LOGO, uri, a.name)
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.kineticCorridorRow(listState, itemIndex = rowIndex),
    ) {
        KineticSectionHeader(
            index = displayIndex,
            title = section.title,
            trailing = {
                Text(
                    text = "${section.items.size} ITEMS",
                    color = Kinetic.Subtle,
                    fontFamily = Kinetic.Mono,
                    fontSize = 9.sp,
                    letterSpacing = 1.sp,
                )
            },
        )
        Kinetic3dCarousel(
            items = section.items,
            key = { i, it -> "${section.title}:$i:${it.name}" },
        ) { _, item, focus ->
            val isArtist = item is HomeItem.Artist
            val artShape = if (isArtist) CircleShape else RoundedCornerShape(14.dp)
            Column(
                horizontalAlignment = if (isArtist) Alignment.CenterHorizontally else Alignment.Start,
                modifier = Modifier
                    .width(152.dp)
                    .clickable {
                        Haptics.click()
                        openKineticHomeItem(navController, context, item)
                    },
            ) {
                Box(
                    modifier = Modifier
                        .size(152.dp)
                        .clip(artShape)
                        .background(Kinetic.Surface)
                        .then(
                            if (isArtist) Modifier.border(Kinetic.BorderWidth, Kinetic.StrongBorder, CircleShape)
                            else Modifier.kineticJewelSheen(cornerRadius = 14.dp, focus = focus),
                        ),
                ) {
                    GlideImage(
                        model = item.imageUrl,
                        contentDescription = item.name,
                        contentScale = ContentScale.Crop,
                        failure = placeholder(R.drawable.placeholder),
                        loading = placeholder(R.drawable.placeholder),
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = item.name,
                    color = Kinetic.Ink,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = if (isArtist) TextAlign.Center else TextAlign.Start,
                    modifier = Modifier.fillMaxWidth(),
                )
                val sub = when (item) {
                    is HomeItem.Artist -> "ARTIST"
                    is HomeItem.Album -> item.artists.ifBlank { item.subtitle }
                    is HomeItem.Playlist -> item.subtitle
                    is HomeItem.Song -> item.song.singer
                    is HomeItem.Show -> item.subtitle
                }
                if (sub.isNotBlank()) {
                    Text(
                        text = sub,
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

// ──────────────────────────────────────────────────────────────────────────
// 2. KINETIC SEARCH SCREEN — Ref 4 (Under the Radar Curved Circular Arc Wheel!)
// ──────────────────────────────────────────────────────────────────────────

private data class ArcGenreCard(
    val title: String,
    val tag: String,
    val genre: String,
    val bgTop: Color,
    val bgBottom: Color,
    val fg: Color,
)

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
fun KineticSearchScreen(navController: NavController) {
    val vm: SearchViewModel = viewModel()
    val resultsState by vm.results.collectAsState()
    val listState = rememberLazyListState()
    val context = LocalContext.current
    var filterTab by remember { mutableIntStateOf(0) }
    var menuSong by remember { mutableStateOf<SongsModel?>(null) }

    LaunchedEffect(Unit) {
        TabReselect.search.collect {
            runCatching { listState.animateScrollToItem(0) }
            if (vm.query.isNotBlank()) vm.retry()
        }
    }

    menuSong?.let { sel ->
        SongOptionsSheet(song = sel, navController = navController, context = context, onDismiss = { menuSong = null })
    }

    val arcGenres = remember {
        listOf(
            ArcGenreCard("Pop", "01 · CHARTS", "pop", Color(0xFF1D4ED8), Color(0xFF0B1F5C), Color.White),
            ArcGenreCard("Indie", "02 · ALT", "indie", Color(0xFFD9FF3B), Color(0xFF8FB818), Color(0xFF0A0A0C)),
            ArcGenreCard("Rock", "03 · AMP", "rock", Color(0xFFE11D48), Color(0xFF6B0A22), Color.White),
            ArcGenreCard("Hip-Hop", "04 · 808", "hip-hop", Color(0xFFFF7A18), Color(0xFF7A2E05), Color.White),
            ArcGenreCard("Lo-Fi", "05 · CHILL", "lofi", Color(0xFF6366F1), Color(0xFF24215E), Color.White),
            ArcGenreCard("Jazz", "06 · BLUE", "jazz", Color(0xFF3E2723), Color(0xFF1A100E), Color(0xFFFFD54F)),
            ArcGenreCard("Electronic", "07 · SYNTH", "electronic", Color(0xFF00C2A8), Color(0xFF06403A), Color.White),
            ArcGenreCard("R&B", "08 · SOUL", "r-n-b", Color(0xFF9333EA), Color(0xFF3B0E66), Color.White),
            ArcGenreCard("Acoustic", "09 · LIVE", "acoustic", Color(0xFF18181B), Color(0xFF070709), Color(0xFF1EFF9C)),
            ArcGenreCard("Classical", "10 · HALL", "classical", Color(0xFFC29B61), Color(0xFF4D381B), Color.White),
        )
    }

    Box(Modifier.fillMaxSize()) {
        KineticCorridorBackground(
            scrollOffsetPx = { listState.firstVisibleItemIndex * 180f + listState.firstVisibleItemScrollOffset },
            showWireframe = vm.query.isNotBlank() || !Kinetic.isLight,
        )

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = 12.dp, bottom = KINETIC_BOTTOM_CLEARANCE),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // ── Search Bar HUD ──
            item(key = "kinetic:search:bar") {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(horizontal = 20.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "SEARCH",
                            color = Kinetic.Ink,
                            fontFamily = Kinetic.Mono,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.sp,
                        )
                        Text(
                            text = if (vm.query.isBlank()) "SPIN ARC TO EXPLORE" else "INSTANT INDEX",
                            color = Kinetic.Muted,
                            fontFamily = Kinetic.Mono,
                            fontSize = 10.sp,
                            letterSpacing = 1.sp,
                        )
                    }
                    KineticCard(containerColor = Kinetic.SurfaceGlass, cornerRadius = 50.dp) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp),
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = null, tint = Kinetic.Muted, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Box(Modifier.weight(1f)) {
                                if (vm.query.isBlank()) {
                                    Text("Artists, tracks, albums, vibes…", color = Kinetic.Muted, fontSize = 14.sp)
                                }
                                BasicTextField(
                                    value = vm.query,
                                    onValueChange = { vm.search(it) },
                                    singleLine = true,
                                    textStyle = TextStyle(color = Kinetic.Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium),
                                    cursorBrush = SolidColor(Kinetic.Accent),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            if (vm.query.isNotBlank()) {
                                Icon(
                                    Icons.Rounded.Clear,
                                    contentDescription = "Clear",
                                    tint = Kinetic.Ink,
                                    modifier = Modifier.size(20.dp).clickable { Haptics.click(); vm.search("") },
                                )
                            }
                        }
                    }
                }
            }

            if (vm.query.isBlank()) {
                // ── Ref 4: Under the Radar — Curved Circular Arc Wheel with Giant Layered Typography! ──
                item(key = "kinetic:search:arc") {
                    KineticSearchArcWheel(
                        genres = arcGenres,
                        onSelect = { g -> navController.navigate(categoryRoute(g.genre, g.title)) },
                    )
                }

                // Quick vertical index below the arc wheel for effortless 1-tap browsing
                item(key = "kinetic:search:quickgrid") {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(horizontal = 20.dp),
                    ) {
                        Text(
                            text = "INDEX · ALL FREQUENCIES",
                            color = Kinetic.Muted,
                            fontFamily = Kinetic.Mono,
                            fontSize = 10.sp,
                            letterSpacing = 1.4.sp,
                        )
                        arcGenres.chunked(2).forEach { pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                pair.forEach { g ->
                                    KineticCard(
                                        containerColor = Kinetic.SurfaceGlass,
                                        cornerRadius = 14.dp,
                                        modifier = Modifier.weight(1f),
                                        onClick = { navController.navigate(categoryRoute(g.genre, g.title)) },
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                                        ) {
                                            Box(
                                                Modifier
                                                    .size(10.dp)
                                                    .clip(CircleShape)
                                                    .background(g.bgTop),
                                            )
                                            Column {
                                                Text(g.title, color = Kinetic.Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                                Text(g.tag, color = Kinetic.Subtle, fontFamily = Kinetic.Mono, fontSize = 9.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // ── Search Filter Pills ──
                item(key = "kinetic:search:filters") {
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
                        item(key = "kinetic:search:loading") {
                            Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = Kinetic.Accent, strokeWidth = 2.dp, modifier = Modifier.size(26.dp))
                            }
                        }
                    }
                    is Response.Error -> {
                        item(key = "kinetic:search:err") {
                            Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                                KineticPill(text = "RETRY", selected = true, icon = Icons.Rounded.Refresh) { vm.retry() }
                            }
                        }
                    }
                    is Response.Success -> {
                        val data = res.data

                        // Artists in 3D Carousel + fast logo prefetch
                        if ((filterTab == 0 || filterTab == 2) && data.artists.isNotEmpty()) {
                            item(key = "kinetic:search:artists") {
                                LaunchedEffect(data.artists) {
                                    data.artists.take(6).forEach { a ->
                                        val uri = if (a.id.isBlank()) "" else if (a.id.contains(':')) a.id else "spotify:artist:${a.id}"
                                        ArtistLogoResolver.prefetch(context, Artwork.ARTIST_LOGO, uri, a.name)
                                    }
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    KineticSectionHeader(index = 1, title = "Artists")
                                    Kinetic3dCarousel(
                                        items = data.artists.take(12),
                                        key = { _, a: ArtistsModel -> "ka:${a.id}:${a.name}" },
                                    ) { _, artist, _ ->
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier
                                                .width(108.dp)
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
                                                    .size(92.dp)
                                                    .clip(CircleShape)
                                                    .background(Kinetic.Surface)
                                                    .border(Kinetic.BorderWidth, Kinetic.StrongBorder, CircleShape),
                                            )
                                            Spacer(Modifier.height(7.dp))
                                            Text(
                                                artist.name,
                                                color = Kinetic.Ink,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                textAlign = TextAlign.Center,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Songs
                        if ((filterTab == 0 || filterTab == 1) && data.songs.isNotEmpty()) {
                            item(key = "kinetic:search:songs:hdr") {
                                KineticSectionHeader(index = 2, title = "Songs")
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

                        // Albums in 3D Carousel
                        if ((filterTab == 0 || filterTab == 3) && data.albums.isNotEmpty()) {
                            item(key = "kinetic:search:albums") {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    KineticSectionHeader(index = 3, title = "Albums")
                                    Kinetic3dCarousel(
                                        items = data.albums.take(12),
                                        key = { _, a: AlbumsModel -> "kalb:${a.spotifyId}:${a.name}" },
                                    ) { _, alb, focus ->
                                        Column(
                                            modifier = Modifier
                                                .width(142.dp)
                                                .clickable {
                                                    Haptics.click()
                                                    navController.navigate(albumRoute(alb.name, alb.artists, alb.spotifyId))
                                                },
                                        ) {
                                            Box(
                                                Modifier
                                                    .fillMaxWidth()
                                                    .aspectRatio(1f)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(Kinetic.Surface)
                                                    .kineticJewelSheen(cornerRadius = 14.dp, focus = focus),
                                            ) {
                                                GlideImage(
                                                    model = alb.coverUri,
                                                    contentDescription = alb.name,
                                                    contentScale = ContentScale.Crop,
                                                    failure = placeholder(R.drawable.placeholder),
                                                    loading = placeholder(R.drawable.placeholder),
                                                    modifier = Modifier.fillMaxSize(),
                                                )
                                            }
                                            Spacer(Modifier.height(6.dp))
                                            Text(alb.name, color = Kinetic.Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(alb.artists, color = Kinetic.Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        }

                        // Playlists
                        if ((filterTab == 0 || filterTab == 4) && data.playlists.isNotEmpty()) {
                            item(key = "kinetic:search:playlists:hdr") {
                                KineticSectionHeader(index = 4, title = "Playlists")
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

/**
 * **Ref 4 ("Under the Radar") Curved Circular Arc Genre Wheel**:
 * Cards ride along a true convex circular wheel centered below the viewport (`polar (R, θ)` with
 * `rotationZ = θ`), gracefully overlapping oversized editorial typography behind them!
 * Smooth drag + inertial momentum fling + live Eye-Tracking 3D depth!
 */
@Composable
private fun KineticSearchArcWheel(
    genres: List<ArcGenreCard>,
    onSelect: (ArcGenreCard) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val pose = LocalSpatialParallax.current
    val wheelPos = remember { Animatable(2f) } // float index along the circular arc

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(370.dp)
            .pointerInput(genres.size) {
                val tracker = VelocityTracker()
                detectHorizontalDragGestures(
                    onDragStart = { tracker.resetTracking() },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        tracker.addPosition(change.uptimeMillis, change.position)
                        scope.launch {
                            val next = (wheelPos.value - dragAmount / 170f).coerceIn(0f, (genres.size - 1).toFloat())
                            wheelPos.snapTo(next)
                        }
                    },
                    onDragEnd = {
                        val vx = tracker.calculateVelocity().x
                        scope.launch {
                            val target = (wheelPos.value - vx / 1400f).roundToInt().coerceIn(0, genres.size - 1).toFloat()
                            wheelPos.animateTo(target, Kinetic.morphSpring())
                        }
                    },
                )
            },
    ) {
        val wPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val hPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        // Giant layered editorial display headline BEHIND the arc wheel (Ref 4 signature!)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 8.dp)
                .graphicsLayer {
                    translationX = -pose.x * 16.dp.toPx()
                    translationY = -pose.y * 12.dp.toPx()
                },
        ) {
            Text(
                text = "EXPLORE\nTHE SOUND",
                color = Kinetic.Ink.copy(alpha = if (Kinetic.isLight) 0.90f else 0.16f),
                fontSize = 42.sp,
                lineHeight = 40.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-1.5).sp,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "KINETIC\nARCHIVE",
                color = Kinetic.Ink.copy(alpha = if (Kinetic.isLight) 0.88f else 0.15f),
                fontSize = 42.sp,
                lineHeight = 40.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-1.5).sp,
                textAlign = TextAlign.Center,
            )
        }

        // Circular arc cards riding in front of the headline!
        val radiusPx = maxOf(wPx * 0.92f, 340f)
        val stepAngleDeg = 20f
        val cur = wheelPos.value

        genres.forEachIndexed { idx, card ->
            val rel = idx - cur
            if (abs(rel) > 3.2f) return@forEachIndexed
            val angleDeg = rel * stepAngleDeg
            val angleRad = angleDeg * (PI / 180.0)
            val dx = (sin(angleRad) * radiusPx).toFloat()
            val dy = ((1.0 - cos(angleRad)) * radiusPx).toFloat()
            val focus = (1f - (abs(rel) / 2.6f).coerceIn(0f, 1f))
            val cardShape = RoundedCornerShape(20.dp)

            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(width = 166.dp, height = 224.dp)
                    .offset { IntOffset(dx.roundToInt(), (dy - 6.dp.toPx()).roundToInt()) }
                    .graphicsLayer {
                        rotationZ = angleDeg
                        rotationY = -rel * 10f + pose.x * 9f
                        rotationX = -pose.y * 8f
                        val sc = 0.84f + 0.18f * focus
                        scaleX = sc
                        scaleY = sc
                        alpha = (0.35f + 0.65f * focus).coerceIn(0f, 1f)
                        cameraDistance = 11.5f * this.density
                        shadowElevation = (6 + 16 * focus).dp.toPx()
                        shape = cardShape
                        clip = true
                    }
                    .background(Brush.verticalGradient(listOf(card.bgTop, card.bgBottom)))
                    .kineticJewelSheen(cornerRadius = 20.dp, focus = focus)
                    .clickable {
                        Haptics.click()
                        onSelect(card)
                    }
                    .padding(16.dp),
            ) {
                Text(
                    text = card.tag,
                    color = card.fg.copy(alpha = 0.78f),
                    fontFamily = Kinetic.Mono,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    modifier = Modifier.align(Alignment.TopStart),
                )
                // Geometric graphic emblem inside card (editorial Ref 4 aesthetic)
                Canvas(Modifier.align(Alignment.Center).size(78.dp)) {
                    drawCircle(
                        color = card.fg.copy(alpha = 0.16f),
                        radius = size.minDimension * 0.45f,
                    )
                    drawCircle(
                        color = card.fg.copy(alpha = 0.32f),
                        radius = size.minDimension * 0.22f,
                    )
                }
                Text(
                    text = card.title,
                    color = card.fg,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-0.5).sp,
                    modifier = Modifier.align(Alignment.BottomStart),
                )
            }
        }
    }
}

// ──────────────────────────────────────────────────────────────────────────
// 3. KINETIC LIBRARY SCREEN — Ref 2 (3D Corridor Depth)
// ──────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
fun KineticLibraryScreen(navController: NavController) {
    val vm: LibraryViewModel = viewModel()
    val entriesRes by vm.entries.collectAsState()
    val artists by vm.followedArtists.collectAsState()
    val listState = rememberLazyListState()
    val context = LocalContext.current
    var filter by remember { mutableIntStateOf(0) } // 0=All, 1=Playlists, 2=Albums, 3=Artists

    LaunchedEffect(Unit) {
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
    val shownEntries = when (filter) {
        1 -> allEntries.filter { it.isPlaylist || it.isFolder }
        2 -> allEntries.filter { !it.isPlaylist && !it.isFolder }
        3 -> emptyList()
        else -> allEntries
    }

    Box(Modifier.fillMaxSize()) {
        KineticCorridorBackground(
            scrollOffsetPx = { listState.firstVisibleItemIndex * 180f + listState.firstVisibleItemScrollOffset },
        )

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = 12.dp, bottom = KINETIC_BOTTOM_CLEARANCE),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            item(key = "kinetic:lib:header") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                ) {
                    Column {
                        Text(
                            text = "LIBRARY",
                            color = Kinetic.Ink,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.sp,
                        )
                        Text(
                            text = "${allEntries.size + artists.size} SAVED RECORDS",
                            color = Kinetic.Muted,
                            fontFamily = Kinetic.Mono,
                            fontSize = 10.sp,
                            letterSpacing = 1.1.sp,
                        )
                    }
                    KineticIconButton(
                        icon = Icons.Rounded.Refresh,
                        contentDescription = "Refresh",
                        size = 38.dp,
                        onClick = { vm.refresh() },
                    )
                }
            }

            // Quick studio access grid
            item(key = "kinetic:lib:quick") {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 20.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        KineticQuickTile(
                            title = stringResource(R.string.collection_liked_songs_title),
                            icon = Icons.Rounded.Favorite,
                            accent = Kinetic.ElectricCrimson,
                            modifier = Modifier.weight(1f),
                            onClick = { navController.navigate(Routes.Liked.route) },
                        )
                        KineticQuickTile(
                            title = "Lobo Jam",
                            icon = Icons.Rounded.Groups,
                            accent = Kinetic.ElectricMint,
                            modifier = Modifier.weight(1f),
                            onClick = { LoboJamManager.openSheet() },
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        KineticQuickTile(
                            title = "Downloads",
                            icon = Icons.Rounded.Download,
                            accent = Kinetic.ElectricCyan,
                            modifier = Modifier.weight(1f),
                            onClick = { navController.navigate(Routes.Downloads.route) },
                        )
                        KineticQuickTile(
                            title = "Local Files",
                            icon = Icons.Rounded.Folder,
                            accent = Kinetic.ElectricAmber,
                            modifier = Modifier.weight(1f),
                            onClick = { navController.navigate(Routes.LocalFiles.route) },
                        )
                    }
                }
            }

            // Filter Pills
            item(key = "kinetic:lib:filters") {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp),
                ) {
                    listOf("All", "Playlists", "Albums", "Artists").forEachIndexed { idx, label ->
                        KineticPill(text = label, selected = filter == idx) { filter = idx }
                    }
                }
            }

            if (filter == 0 || filter == 3) {
                itemsIndexed(artists, key = { _, a -> "klibA:${a.id}:${a.name}" }) { idx, artist ->
                    KineticCard(
                        containerColor = Kinetic.SurfaceGlass,
                        cornerRadius = 14.dp,
                        modifier = Modifier
                            .padding(horizontal = 20.dp)
                            .kineticCorridorRow(listState, itemIndex = 3 + idx, tiltFactor = 0.6f),
                        onClick = { navController.navigate(artistRoute(artist.name, artist.id)) },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                        ) {
                            GlideImage(
                                model = artist.coverUri,
                                contentDescription = artist.name,
                                contentScale = ContentScale.Crop,
                                failure = placeholder(R.drawable.placeholder),
                                loading = placeholder(R.drawable.placeholder),
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(Kinetic.SurfaceRaised)
                                    .border(Kinetic.BorderWidth, Kinetic.StrongBorder, CircleShape),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(artist.name, color = Kinetic.Ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("ARTIST", color = Kinetic.Muted, fontFamily = Kinetic.Mono, fontSize = 10.sp, letterSpacing = 0.8.sp)
                            }
                            Icon(Icons.Rounded.Person, contentDescription = null, tint = Kinetic.Muted, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            val artistOffset = if (filter == 0 || filter == 3) artists.size else 0
            itemsIndexed(shownEntries, key = { _, e -> "klibE:${e.uri}:${e.spotifyId}:${e.name}" }) { idx, entry ->
                KineticLibraryEntryRow(
                    entry = entry,
                    modifier = Modifier
                        .padding(horizontal = 20.dp)
                        .kineticCorridorRow(listState, itemIndex = 3 + artistOffset + idx, tiltFactor = 0.6f),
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

        KineticDepthRuler(
            listState = listState,
            totalCount = (allEntries.size + artists.size + 3).coerceAtLeast(1),
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 6.dp),
        )
    }
}

// ──────────────────────────────────────────────────────────────────────────
// SHARED KINETIC ROW WIDGETS
// ──────────────────────────────────────────────────────────────────────────

@Composable
private fun KineticQuickTile(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    KineticCard(containerColor = Kinetic.SurfaceGlass, cornerRadius = 14.dp, modifier = modifier, onClick = onClick) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 13.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.16f))
                    .border(Kinetic.BorderWidth, accent.copy(alpha = 0.45f), CircleShape),
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
            }
            Text(
                text = title,
                color = Kinetic.Ink,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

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
    KineticCard(
        containerColor = if (isActive) Kinetic.Accent.copy(alpha = 0.14f) else Kinetic.SurfaceGlass,
        cornerRadius = 14.dp,
        modifier = modifier,
        onClick = onClick,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            if (index != null) {
                Text(
                    text = String.format("%02d", index),
                    color = if (isActive) Kinetic.Accent else Kinetic.Subtle,
                    fontFamily = Kinetic.Mono,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(26.dp),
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
                    .clip(RoundedCornerShape(9.dp))
                    .background(Kinetic.SurfaceRaised),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    color = if (isActive) Kinetic.Accent else Kinetic.Ink,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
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
                Icon(Icons.Rounded.MoreVert, contentDescription = "More", tint = Kinetic.Muted, modifier = Modifier.size(19.dp))
            }
        }
    }
}

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
private fun KineticLibraryEntryRow(
    entry: LibraryEntry,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    KineticCard(containerColor = Kinetic.SurfaceGlass, cornerRadius = 14.dp, modifier = modifier, onClick = onClick) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(10.dp),
        ) {
            GlideImage(
                model = entry.coverUri,
                contentDescription = entry.name,
                contentScale = ContentScale.Crop,
                failure = placeholder(R.drawable.placeholder),
                loading = placeholder(R.drawable.placeholder),
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Kinetic.SurfaceRaised),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(entry.name, color = Kinetic.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                tint = Kinetic.Muted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
