package com.music.spotui.ui.playful

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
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
import com.music.spotui.ui.navigation.Routes
import com.music.spotui.ui.navigation.TabReselect
import com.music.spotui.ui.navigation.albumRoute
import com.music.spotui.ui.navigation.artistRoute
import com.music.spotui.ui.navigation.categoryRoute
import com.music.spotui.ui.navigation.episodeRoute
import com.music.spotui.ui.navigation.folderRoute
import com.music.spotui.ui.navigation.playlistRoute
import com.music.spotui.ui.navigation.showRoute
import com.music.spotui.ui.viewmodel.HomeViewModel
import com.music.spotui.ui.viewmodel.LibraryViewModel
import com.music.spotui.ui.viewmodel.SearchViewModel

private val PLAYFUL_BOTTOM_CLEARANCE = 168.dp

// ──────────────────────────────────────────────────────────────
// PLAYFUL HOME SCREEN
// ──────────────────────────────────────────────────────────────

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
fun PlayfulHomeScreen(navController: NavController) {
    val vm: HomeViewModel = viewModel()
    val state by vm.home.collectAsState()
    val jam by LoboJamManager.state.collectAsState()
    val listState = rememberLazyListState()
    val context = LocalContext.current
    val likedLabel = stringResource(R.string.collection_liked_songs_title)

    LaunchedEffect(Unit) { vm.refreshIfStale() }
    LaunchedEffect(Unit) {
        TabReselect.home.collect {
            runCatching { listState.animateScrollToItem(0) }
            vm.refresh()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Playful.Cream),
    ) {
        PlayfulBackgroundDoodles(
            color = Playful.Ink.copy(alpha = 0.06f),
            gearPattern = false,
            scrollOffsetPx = { listState.firstVisibleItemIndex * 180f + listState.firstVisibleItemScrollOffset },
        )

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = 12.dp, bottom = PLAYFUL_BOTTOM_CLEARANCE),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // ── Header: LOBO Pop Sticker + Lobo Jam + Settings ──
            item(key = "playful:home:header") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.clickable {
                            Haptics.click()
                            PlayfulJuice.triggerShake(1.4f)
                        },
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Playful.Ink)
                                .border(2.dp, Playful.Ink, RoundedCornerShape(12.dp)),
                        ) {
                            Image(
                                painter = painterResource(R.drawable.ic_launcher_foreground),
                                contentDescription = "Lobo",
                                modifier = Modifier.size(44.dp),
                            )
                        }
                        PlayfulPopTitle(text = "LOBO", fontSize = 26.sp, fillColor = Playful.SunYellow)
                        PlayfulBadge(
                            text = "PLAYFUL",
                            containerColor = Playful.Lime,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        PlayfulPillButton(
                            text = if (jam.isConnected) "JAM LIVE" else "JAM",
                            icon = Icons.Rounded.Groups,
                            containerColor = if (jam.isConnected) Playful.LoboMint else Playful.SunYellow,
                            onClick = { LoboJamManager.openSheet() },
                        )
                        PlayfulIconButton(
                            icon = Icons.Rounded.Settings,
                            contentDescription = "Settings",
                            size = 42.dp,
                            containerColor = Playful.ArcadeRose,
                            contentColor = Color.White,
                            onClick = { navController.navigate(Routes.Settings.route) },
                        )
                    }
                }
            }

            when (val res = state) {
                is Response.Loading -> {
                    item(key = "playful:home:loading") {
                        Box(Modifier.fillMaxWidth().padding(vertical = 80.dp), contentAlignment = Alignment.Center) {
                            PlayfulCard(containerColor = Playful.SunYellow) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                                ) {
                                    CircularProgressIndicator(color = Playful.Ink, strokeWidth = 3.dp, modifier = Modifier.size(22.dp))
                                    Text("Loading your grooves…", color = Playful.Ink, fontWeight = FontWeight.Black, fontSize = 14.sp)
                                }
                            }
                        }
                    }
                }
                is Response.Error -> {
                    item(key = "playful:home:error") {
                        PlayfulCard(
                            containerColor = Playful.Card,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth().padding(20.dp),
                            ) {
                                Text(stringResource(R.string.page_load_failed), color = Playful.Ink, fontWeight = FontWeight.Black, fontSize = 16.sp)
                                PlayfulPillButton(
                                    text = "Retry",
                                    icon = Icons.Rounded.Refresh,
                                    containerColor = Playful.Lime,
                                    onClick = { vm.retry() },
                                )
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

                    // ── Facet Filter Chips ──
                    if (feed.facets.isNotEmpty()) {
                        item(key = "playful:home:facets") {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 16.dp),
                            ) {
                                PlayfulChip(
                                    label = "All",
                                    selected = vm.facet.value.isBlank(),
                                    selectedColor = Playful.Lime,
                                    onClick = { if (vm.facet.value.isNotBlank()) vm.selectFacet(vm.facet.value) },
                                )
                                feed.facets.forEachIndexed { idx, f ->
                                    PlayfulChip(
                                        label = f.label,
                                        selected = vm.facet.value == f.id,
                                        selectedColor = Playful.PopPalette[idx % Playful.PopPalette.size],
                                        onClick = { vm.selectFacet(f.id) },
                                    )
                                }
                            }
                        }
                    }

                    // ── 2-Column Colorful Shortcut Stickers ──
                    if (shortcuts.isNotEmpty()) {
                        item(key = "playful:home:shortcuts") {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(horizontal = 16.dp),
                            ) {
                                shortcuts.chunked(2).forEachIndexed { rIdx, pair ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        pair.forEachIndexed { cIdx, item ->
                                            val accent = Playful.PopPalette[(rIdx * 2 + cIdx) % Playful.PopPalette.size]
                                            PlayfulCard(
                                                containerColor = if (rIdx == 0 && cIdx == 0) Playful.Pink else Playful.Card,
                                                cornerRadius = 16.dp,
                                                shadowOffset = 3.dp,
                                                modifier = Modifier.weight(1f),
                                                onClick = { openHomeItem(navController, context, item) },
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
                                                            .background(accent)
                                                            .border(2.dp, Playful.Ink, RoundedCornerShape(10.dp)),
                                                    )
                                                    Spacer(Modifier.width(8.dp))
                                                    Text(
                                                        text = item.name,
                                                        color = Playful.Ink,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.ExtraBold,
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

                    // ── Horizontal Pop Shelves ──
                    itemsIndexed(shelves, key = { idx, s -> "shelf:$idx:${s.title}" }) { sIdx, section ->
                        PlayfulHomeShelf(
                            section = section,
                            accent = Playful.PopPalette[sIdx % Playful.PopPalette.size],
                            navController = navController,
                            context = context,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
private fun PlayfulHomeShelf(
    section: HomeSection,
    accent: Color,
    navController: NavController,
    context: android.content.Context,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 16.dp),
        ) {
            Box(
                Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(accent)
                    .border(2.dp, Playful.Ink, CircleShape),
            )
            Text(
                text = section.title,
                color = Playful.Ink,
                fontSize = 20.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(section.items, key = { i, it -> "${section.title}:$i:${it.name}" }) { idx, item ->
                val isArtist = item is HomeItem.Artist
                val cardAccent = Playful.PopPalette[(idx + 1) % Playful.PopPalette.size]
                PlayfulCard(
                    containerColor = Playful.Card,
                    cornerRadius = 20.dp,
                    shadowOffset = 3.5.dp,
                    modifier = Modifier.width(148.dp),
                    onClick = { openHomeItem(navController, context, item) },
                ) {
                    Column(
                        horizontalAlignment = if (isArtist) Alignment.CenterHorizontally else Alignment.Start,
                        modifier = Modifier.padding(10.dp),
                    ) {
                        val imgShape = if (isArtist) CircleShape else RoundedCornerShape(14.dp)
                        GlideImage(
                            model = item.imageUrl,
                            contentDescription = item.name,
                            contentScale = ContentScale.Crop,
                            failure = placeholder(R.drawable.placeholder),
                            loading = placeholder(R.drawable.placeholder),
                            modifier = Modifier
                                .size(124.dp)
                                .clip(imgShape)
                                .background(cardAccent)
                                .border(2.dp, Playful.Ink, imgShape),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = item.name,
                            color = Playful.Ink,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = if (isArtist) TextAlign.Center else TextAlign.Start,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        val sub = when (item) {
                            is HomeItem.Artist -> "Artist"
                            is HomeItem.Album -> item.artists.ifBlank { item.subtitle }
                            is HomeItem.Playlist -> item.subtitle
                            is HomeItem.Song -> item.song.singer
                            is HomeItem.Show -> item.subtitle
                        }
                        if (sub.isNotBlank()) {
                            Text(
                                text = sub,
                                color = Playful.MutedInk,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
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

private fun openHomeItem(navController: NavController, context: android.content.Context, item: HomeItem) {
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

// ──────────────────────────────────────────────────────────────
// PLAYFUL SEARCH SCREEN
// ──────────────────────────────────────────────────────────────

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
fun PlayfulSearchScreen(navController: NavController) {
    val vm: SearchViewModel = viewModel()
    val resultsState by vm.results.collectAsState()
    val listState = rememberLazyListState()
    val context = LocalContext.current
    var filterTab by remember { mutableIntStateOf(0) } // 0=All, 1=Songs, 2=Artists, 3=Albums, 4=Playlists
    var menuSong by remember { mutableStateOf<SongsModel?>(null) }

    LaunchedEffect(Unit) {
        TabReselect.search.collect {
            runCatching { listState.animateScrollToItem(0) }
            if (vm.query.isNotBlank()) vm.retry()
        }
    }

    menuSong?.let { sel ->
        SongOptionsSheet(
            song = sel,
            navController = navController,
            context = context,
            onDismiss = { menuSong = null },
        )
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Playful.Cream),
    ) {
        PlayfulBackgroundDoodles(
            color = Playful.Ink.copy(alpha = 0.06f),
            gearPattern = false,
            scrollOffsetPx = { listState.firstVisibleItemIndex * 160f + listState.firstVisibleItemScrollOffset },
        )

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = 12.dp, bottom = PLAYFUL_BOTTOM_CLEARANCE),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            item(key = "playful:search:title") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                ) {
                    PlayfulPopTitle(text = "SEARCH", fontSize = 28.sp, fillColor = Playful.Sky)
                    PlayfulBadge(text = "FAST LOGO PREFETCH", containerColor = Playful.SunYellow)
                }
            }

            // ── Chunky Search Box ──
            item(key = "playful:search:bar") {
                PlayfulCard(
                    containerColor = Playful.Card,
                    cornerRadius = 18.dp,
                    modifier = Modifier.padding(horizontal = 16.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = Playful.Ink, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(10.dp))
                        Box(Modifier.weight(1f)) {
                            if (vm.query.isBlank()) {
                                Text("Artists, songs, albums…", color = Playful.MutedInk, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            }
                            BasicTextField(
                                value = vm.query,
                                onValueChange = { vm.search(it) },
                                singleLine = true,
                                textStyle = TextStyle(color = Playful.Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold),
                                cursorBrush = SolidColor(Playful.Coral),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (vm.query.isNotBlank()) {
                            Icon(
                                Icons.Rounded.Clear,
                                contentDescription = "Clear",
                                tint = Playful.Ink,
                                modifier = Modifier
                                    .size(22.dp)
                                    .clickable {
                                        Haptics.click()
                                        PlayfulJuice.triggerShake(0.7f)
                                        vm.search("")
                                    },
                            )
                        }
                    }
                }
            }

            if (vm.query.isBlank()) {
                // ── Pop Genre Stickers ──
                item(key = "playful:search:genres") {
                    val genres = remember {
                        listOf(
                            Triple("Pop", "pop", Playful.Pink),
                            Triple("Indie", "indie", Playful.SunYellow),
                            Triple("Rock", "rock", Playful.Coral),
                            Triple("Hip-Hop", "hip-hop", Playful.Lime),
                            Triple("Lo-Fi", "lofi", Playful.Sky),
                            Triple("Jazz", "jazz", Playful.Lavender),
                            Triple("Electronic", "electronic", Playful.LoboMint),
                            Triple("Acoustic", "acoustic", Playful.SunYellow),
                        )
                    }
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(horizontal = 16.dp),
                    ) {
                        Text("EXPLORE VIBES", color = Playful.Ink, fontSize = 16.sp, fontWeight = FontWeight.Black)
                        genres.chunked(2).forEach { pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                pair.forEach { (title, genre, color) ->
                                    PlayfulCard(
                                        containerColor = color,
                                        cornerRadius = 18.dp,
                                        modifier = Modifier.weight(1f).height(84.dp),
                                        onClick = { navController.navigate(categoryRoute(genre, title)) },
                                    ) {
                                        Box(Modifier.fillMaxSize().padding(14.dp)) {
                                            Text(
                                                text = title,
                                                color = if (color == Playful.Coral) Color.White else Playful.Ink,
                                                fontSize = 18.sp,
                                                fontWeight = FontWeight.Black,
                                                modifier = Modifier.align(Alignment.BottomStart),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // ── Filter Tabs ──
                item(key = "playful:search:filters") {
                    val labels = listOf("All", "Songs", "Artists", "Albums", "Playlists")
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp),
                    ) {
                        labels.forEachIndexed { idx, label ->
                            PlayfulChip(
                                label = label,
                                selected = filterTab == idx,
                                selectedColor = Playful.PopPalette[idx % Playful.PopPalette.size],
                                onClick = { filterTab = idx },
                            )
                        }
                    }
                }

                when (val res = resultsState) {
                    is Response.Loading -> {
                        item(key = "playful:search:loading") {
                            Box(Modifier.fillMaxWidth().padding(vertical = 40.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = Playful.Ink, strokeWidth = 3.dp)
                            }
                        }
                    }
                    is Response.Error -> {
                        item(key = "playful:search:err") {
                            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                PlayfulPillButton(text = "Retry Search", icon = Icons.Rounded.Refresh, onClick = { vm.retry() })
                            }
                        }
                    }
                    is Response.Success -> {
                        val data = res.data

                        // Artists
                        if ((filterTab == 0 || filterTab == 2) && data.artists.isNotEmpty()) {
                            item(key = "playful:search:artists") {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("ARTISTS", color = Playful.Ink, fontSize = 15.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(horizontal = 16.dp))
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        items(data.artists.take(12), key = { "a:${it.id}:${it.name}" }) { artist: ArtistsModel ->
                                            PlayfulCard(
                                                containerColor = Playful.Card,
                                                cornerRadius = 18.dp,
                                                shadowOffset = 3.dp,
                                                modifier = Modifier.width(120.dp),
                                                onClick = { navController.navigate(artistRoute(artist.name, artist.id)) },
                                            ) {
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                                ) {
                                                    GlideImage(
                                                        model = artist.coverUri,
                                                        contentDescription = artist.name,
                                                        contentScale = ContentScale.Crop,
                                                        failure = placeholder(R.drawable.placeholder),
                                                        loading = placeholder(R.drawable.placeholder),
                                                        modifier = Modifier
                                                            .size(76.dp)
                                                            .clip(CircleShape)
                                                            .background(Playful.SunYellow)
                                                            .border(2.dp, Playful.Ink, CircleShape),
                                                    )
                                                    Spacer(Modifier.height(6.dp))
                                                    Text(artist.name, color = Playful.Ink, fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Songs
                        if ((filterTab == 0 || filterTab == 1) && data.songs.isNotEmpty()) {
                            item(key = "playful:search:songs:hdr") {
                                Text("SONGS", color = Playful.Ink, fontSize = 15.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(horizontal = 16.dp))
                            }
                            itemsIndexed(data.songs.take(if (filterTab == 0) 8 else 30), key = { i, s -> "s:$i:${s.id}:${s.url}" }) { idx, song ->
                                PlayfulSongRow(
                                    song = song,
                                    index = idx + 1,
                                    isActive = Graph.currentSongState.songId.value == song.id && Graph.currentSongState.title.value == song.title,
                                    isPlaying = Graph.currentSongState.playingState.value,
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    onClick = {
                                        vm.startRadioFromSong(song)
                                        SongPlayer.playSong(song.url, context, songs = listOf(song))
                                        Graph.currentSongState.updateSongState(song.coverUri, song.title, song.singer, true, song.id, 0, song.album)
                                    },
                                    onMore = { menuSong = song },
                                )
                            }
                        }

                        // Albums
                        if ((filterTab == 0 || filterTab == 3) && data.albums.isNotEmpty()) {
                            item(key = "playful:search:albums") {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("ALBUMS", color = Playful.Ink, fontSize = 15.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(horizontal = 16.dp))
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        items(data.albums.take(12), key = { "alb:${it.spotifyId}:${it.name}" }) { alb: AlbumsModel ->
                                            PlayfulCard(
                                                containerColor = Playful.Card,
                                                cornerRadius = 18.dp,
                                                shadowOffset = 3.dp,
                                                modifier = Modifier.width(138.dp),
                                                onClick = { navController.navigate(albumRoute(alb.name, alb.artists, alb.spotifyId)) },
                                            ) {
                                                Column(Modifier.padding(9.dp)) {
                                                    GlideImage(
                                                        model = alb.coverUri,
                                                        contentDescription = alb.name,
                                                        contentScale = ContentScale.Crop,
                                                        failure = placeholder(R.drawable.placeholder),
                                                        loading = placeholder(R.drawable.placeholder),
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .aspectRatio(1f)
                                                            .clip(RoundedCornerShape(12.dp))
                                                            .border(2.dp, Playful.Ink, RoundedCornerShape(12.dp)),
                                                    )
                                                    Spacer(Modifier.height(6.dp))
                                                    Text(alb.name, color = Playful.Ink, fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    Text(alb.artists, color = Playful.MutedInk, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Playlists
                        if ((filterTab == 0 || filterTab == 4) && data.playlists.isNotEmpty()) {
                            item(key = "playful:search:playlists:hdr") {
                                Text("PLAYLISTS", color = Playful.Ink, fontSize = 15.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(horizontal = 16.dp))
                            }
                            items(data.playlists.take(10), key = { "pl:${it.spotifyId}:${it.name}" }) { pl ->
                                PlayfulLibraryEntryRow(
                                    entry = pl,
                                    modifier = Modifier.padding(horizontal = 16.dp),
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

// ──────────────────────────────────────────────────────────────
// PLAYFUL LIBRARY SCREEN
// ──────────────────────────────────────────────────────────────

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
fun PlayfulLibraryScreen(navController: NavController) {
    val vm: LibraryViewModel = viewModel()
    val entriesRes by vm.entries.collectAsState()
    val artists by vm.followedArtists.collectAsState()
    val listState = rememberLazyListState()
    var filter by remember { mutableIntStateOf(0) } // 0=All, 1=Playlists, 2=Albums, 3=Artists

    LaunchedEffect(Unit) {
        TabReselect.library.collect {
            runCatching { listState.animateScrollToItem(0) }
            vm.refresh()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Playful.Cream),
    ) {
        PlayfulBackgroundDoodles(
            color = Playful.Ink.copy(alpha = 0.06f),
            gearPattern = false,
            scrollOffsetPx = { listState.firstVisibleItemIndex * 160f + listState.firstVisibleItemScrollOffset },
        )

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = 12.dp, bottom = PLAYFUL_BOTTOM_CLEARANCE),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            item(key = "playful:lib:header") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                ) {
                    PlayfulPopTitle(text = "LIBRARY", fontSize = 28.sp, fillColor = Playful.Pink)
                    PlayfulIconButton(
                        icon = Icons.Rounded.Refresh,
                        contentDescription = "Refresh",
                        size = 42.dp,
                        containerColor = Playful.Lime,
                        onClick = { vm.refresh() },
                    )
                }
            }

            // ── 2x2 Quick Sticker Shortcuts ──
            item(key = "playful:lib:quick") {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 16.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        PlayfulQuickSticker(
                            title = stringResource(R.string.collection_liked_songs_title),
                            icon = Icons.Rounded.Favorite,
                            color = Playful.Pink,
                            modifier = Modifier.weight(1f),
                            onClick = { navController.navigate(Routes.Liked.route) },
                        )
                        PlayfulQuickSticker(
                            title = "Lobo Jam",
                            icon = Icons.Rounded.Groups,
                            color = Playful.LoboMint,
                            modifier = Modifier.weight(1f),
                            onClick = { LoboJamManager.openSheet() },
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        PlayfulQuickSticker(
                            title = "Downloads",
                            icon = Icons.Rounded.Download,
                            color = Playful.Sky,
                            modifier = Modifier.weight(1f),
                            onClick = { navController.navigate(Routes.Downloads.route) },
                        )
                        PlayfulQuickSticker(
                            title = "Local Files",
                            icon = Icons.Rounded.Folder,
                            color = Playful.SunYellow,
                            modifier = Modifier.weight(1f),
                            onClick = { navController.navigate(Routes.LocalFiles.route) },
                        )
                    }
                }
            }

            // ── Filter Chips ──
            item(key = "playful:lib:filters") {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                ) {
                    listOf("All", "Playlists", "Albums", "Artists").forEachIndexed { idx, label ->
                        PlayfulChip(
                            label = label,
                            selected = filter == idx,
                            selectedColor = Playful.PopPalette[idx % Playful.PopPalette.size],
                            onClick = { filter = idx },
                        )
                    }
                }
            }

            val allEntries = (entriesRes as? Response.Success)?.data.orEmpty()
            val shownEntries = when (filter) {
                1 -> allEntries.filter { it.isPlaylist || it.isFolder }
                2 -> allEntries.filter { !it.isPlaylist && !it.isFolder }
                3 -> emptyList()
                else -> allEntries
            }

            if (filter == 0 || filter == 3) {
                items(artists, key = { "libArtist:${it.id}:${it.name}" }) { artist ->
                    PlayfulCard(
                        containerColor = Playful.Card,
                        cornerRadius = 16.dp,
                        shadowOffset = 3.dp,
                        modifier = Modifier.padding(horizontal = 16.dp),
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
                                    .size(50.dp)
                                    .clip(CircleShape)
                                    .background(Playful.Lavender)
                                    .border(2.dp, Playful.Ink, CircleShape),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(artist.name, color = Playful.Ink, fontSize = 15.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("Artist", color = Playful.MutedInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Icon(Icons.Rounded.Person, contentDescription = null, tint = Playful.Ink, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            items(shownEntries, key = { "libEntry:${it.uri}:${it.spotifyId}:${it.name}" }) { entry ->
                PlayfulLibraryEntryRow(
                    entry = entry,
                    modifier = Modifier.padding(horizontal = 16.dp),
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
    }
}

// ──────────────────────────────────────────────────────────────
// SHARED PLAYFUL LIST & CHIP WIDGETS
// ──────────────────────────────────────────────────────────────

@Composable
internal fun PlayfulChip(
    label: String,
    selected: Boolean,
    selectedColor: Color = Playful.Lime,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) selectedColor else Playful.Card)
            .border(2.dp, Playful.Ink, RoundedCornerShape(50))
            .clickable {
                Haptics.click()
                PlayfulJuice.triggerShake(0.6f)
                onClick()
            }
            .padding(horizontal = 14.dp, vertical = 7.dp),
    ) {
        Text(
            text = label,
            color = Playful.Ink,
            fontSize = 13.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
        )
    }
}

@Composable
private fun PlayfulQuickSticker(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    PlayfulCard(
        containerColor = color,
        cornerRadius = 16.dp,
        shadowOffset = 3.dp,
        modifier = modifier,
        onClick = onClick,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 14.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Playful.Card)
                    .border(2.dp, Playful.Ink, CircleShape),
            ) {
                Icon(icon, contentDescription = null, tint = Playful.Ink, modifier = Modifier.size(18.dp))
            }
            Text(
                text = title,
                color = Playful.Ink,
                fontSize = 13.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
internal fun PlayfulSongRow(
    song: SongsModel,
    index: Int? = null,
    isActive: Boolean = false,
    isPlaying: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onMore: () -> Unit,
) {
    PlayfulCard(
        containerColor = if (isActive) Playful.Lime else Playful.Card,
        cornerRadius = 16.dp,
        shadowOffset = 3.dp,
        modifier = modifier,
        onClick = onClick,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            if (index != null) {
                Text(
                    text = "$index",
                    color = Playful.Ink,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Black,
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
                    .size(46.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Playful.SunYellow)
                    .border(2.dp, Playful.Ink, RoundedCornerShape(10.dp)),
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    color = Playful.Ink,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (isActive) PlayfulEqualizerBars(playing = isPlaying, color = Playful.Ink)
                    Text(
                        text = song.singer,
                        color = Playful.Ink.copy(alpha = 0.72f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable {
                        Haptics.click()
                        PlayfulJuice.triggerShake(0.6f)
                        onMore()
                    },
            ) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "More", tint = Playful.Ink, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
private fun PlayfulLibraryEntryRow(
    entry: LibraryEntry,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    PlayfulCard(
        containerColor = Playful.Card,
        cornerRadius = 16.dp,
        shadowOffset = 3.dp,
        modifier = modifier,
        onClick = onClick,
    ) {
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
                    .size(50.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Playful.Sky)
                    .border(2.dp, Playful.Ink, RoundedCornerShape(12.dp)),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(entry.name, color = Playful.Ink, fontSize = 14.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = entry.subtitle.ifBlank { entry.artists }.ifBlank { if (entry.isPlaylist) "Playlist" else "Album" }
                Text(sub, color = Playful.MutedInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(
                imageVector = when {
                    entry.isFolder -> Icons.Rounded.Folder
                    entry.isPlaylist -> Icons.Rounded.LibraryMusic
                    else -> Icons.Rounded.Album
                },
                contentDescription = null,
                tint = Playful.Ink,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
