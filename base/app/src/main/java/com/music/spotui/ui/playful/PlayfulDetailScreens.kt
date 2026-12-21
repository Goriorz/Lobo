package com.music.spotui.ui.playful

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Vibration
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import app.myspoti.engine.R
import app.myspoti.extensions.Artwork
import com.bumptech.glide.integration.compose.ExperimentalGlideComposeApi
import com.bumptech.glide.integration.compose.GlideImage
import com.bumptech.glide.integration.compose.placeholder
import com.music.spotui.band.LoboBandManager
import com.music.spotui.data.api.ArtistLogoResolver
import com.music.spotui.data.api.Response
import com.music.spotui.data.entity.ArtistOverviewModel
import com.music.spotui.data.entity.ContextPageModel
import com.music.spotui.data.entity.SongsModel
import com.music.spotui.data.preferences.EntityLogoPref
import com.music.spotui.data.preferences.Look
import com.music.spotui.data.preferences.LookPref
import com.music.spotui.di.Graph
import com.music.spotui.di.Haptics
import com.music.spotui.di.SongPlayer
import com.music.spotui.jam.LoboJamManager
import com.music.spotui.ui.components.PageArtworkTitle
import com.music.spotui.ui.components.SongOptionsSheet
import com.music.spotui.ui.components.rememberPageArtwork
import com.music.spotui.ui.navigation.albumRoute
import com.music.spotui.ui.navigation.artistRoute
import com.music.spotui.ui.screens.ContextViewModel
import com.music.spotui.ui.screens.SettingsScreen
import com.music.spotui.ui.viewmodel.ArtistViewModel
import java.io.File

private val PLAYFUL_DETAIL_BOTTOM = 168.dp

// ──────────────────────────────────────────────────────────────
// PLAYFUL ARTIST SCREEN (Reference #3 inspired: framed banner,
// bold Ink official-logo sticker, 3 stat boxes, Lime Play/Follow)
// ──────────────────────────────────────────────────────────────

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
fun PlayfulArtistScreen(navController: NavController, artistName: String, artistId: String = "") {
    val vm: ArtistViewModel = viewModel()
    val overviewState by vm.overview.collectAsState()
    val context = LocalContext.current
    var menuSong by remember { mutableStateOf<SongsModel?>(null) }

    LaunchedEffect(artistName, artistId) {
        val uri = artistId.let { if (it.isBlank()) "" else if (it.contains(':')) it else "spotify:artist:$it" }
        ArtistLogoResolver.prefetch(context, Artwork.ARTIST_LOGO, uri, artistName)
        vm.loadArtistOverview(artistName, artistId)
    }

    menuSong?.let { sel ->
        SongOptionsSheet(song = sel, navController = navController, context = context, onDismiss = { menuSong = null })
    }

    Box(Modifier.fillMaxSize().background(Playful.Cream)) {
        PlayfulBackgroundDoodles(color = Playful.Ink.copy(alpha = 0.06f), gearPattern = false)

        when (val state = overviewState) {
            is Response.Loading -> {
                Column(Modifier.fillMaxSize().statusBarsPadding().padding(16.dp)) {
                    PlayfulIconButton(icon = Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", onClick = { navController.navigateUp() })
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        PlayfulCard(containerColor = Playful.SunYellow) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                            ) {
                                CircularProgressIndicator(color = Playful.Ink, strokeWidth = 3.dp, modifier = Modifier.size(20.dp))
                                Text(artistName, color = Playful.Ink, fontWeight = FontWeight.Black, fontSize = 15.sp)
                            }
                        }
                    }
                }
            }
            is Response.Error -> {
                Column(Modifier.fillMaxSize().statusBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    PlayfulIconButton(icon = Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", onClick = { navController.navigateUp() })
                    PlayfulCard(containerColor = Playful.Card) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth().padding(20.dp),
                        ) {
                            Text(stringResource(R.string.page_load_failed), color = Playful.Ink, fontWeight = FontWeight.Black)
                            PlayfulPillButton(text = "Retry", icon = Icons.Rounded.Refresh, onClick = { vm.loadArtistOverview(artistName, artistId) })
                        }
                    }
                }
            }
            is Response.Success -> {
                PlayfulArtistContent(
                    navController = navController,
                    vm = vm,
                    overview = state.data,
                    fallbackName = artistName,
                    onMenuSong = { menuSong = it },
                )
            }
        }
    }
}

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
private fun PlayfulArtistContent(
    navController: NavController,
    vm: ArtistViewModel,
    overview: ArtistOverviewModel,
    fallbackName: String,
    onMenuSong: (SongsModel) -> Unit,
) {
    val context = LocalContext.current
    val name = overview.name.ifBlank { fallbackName }
    val artistUri = overview.id.let { if (it.isBlank()) "" else if (it.contains(':')) it else "spotify:artist:$it" }
    val logoFile = rememberPageArtwork(Artwork.ARTIST_LOGO, artistUri, name)

    var following by remember(artistUri) { mutableStateOf(false) }
    LaunchedEffect(artistUri) {
        if (artistUri.isNotBlank() && !artistUri.startsWith("ytmusic:")) {
            following = artistUri in runCatching { SongPlayer.libraryContains(listOf(artistUri)) }.getOrDefault(emptySet())
        }
    }
    LaunchedEffect(overview.id) {
        val prefetches = buildList {
            overview.popularReleases.take(6).forEach { rel ->
                val uri = rel.spotifyId.let { if (it.isBlank()) "" else if (it.contains(':')) it else "spotify:album:$it" }
                add(ArtistLogoResolver.PrefetchRequest(Artwork.ALBUM_LOGO, uri, rel.name, name))
            }
            overview.relatedArtists.take(4).forEach { rel ->
                val uri = rel.id.let { if (it.isBlank()) "" else if (it.contains(':')) it else "spotify:artist:$it" }
                add(ArtistLogoResolver.PrefetchRequest(Artwork.ARTIST_LOGO, uri, rel.name))
            }
        }
        if (prefetches.isNotEmpty()) ArtistLogoResolver.prefetchAll(context, prefetches, maxItems = 8)
    }

    val songs = remember(overview.topTracks) { overview.topTracks.map { it.song } }
    fun playAt(index: Int) {
        val s = songs.getOrNull(index) ?: return
        PlayfulJuice.triggerShake(1.25f)
        vm.updateQueue(songs)
        SongPlayer.playSong(s.url, context, contextUri = artistUri.ifBlank { null }, songs = songs)
        vm.updateSongState(s.coverUri, s.title, s.singer, true, s.id, index, s.album)
    }

    LazyColumn(
        contentPadding = PaddingValues(top = 12.dp, bottom = PLAYFUL_DETAIL_BOTTOM),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
    ) {
        // ── Banner + Overlapping Framed Avatar (Reference #3) ──
        item(key = "playful:artist:hero") {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            ) {
                Box(Modifier.fillMaxWidth().height(190.dp)) {
                    // Panoramic header card
                    PlayfulCard(
                        containerColor = Playful.Sky,
                        cornerRadius = 22.dp,
                        shadowOffset = 4.dp,
                        modifier = Modifier.fillMaxWidth().height(152.dp),
                    ) {
                        GlideImage(
                            model = overview.headerImage.ifBlank { overview.avatarImage },
                            contentDescription = name,
                            contentScale = ContentScale.Crop,
                            failure = placeholder(R.drawable.placeholder),
                            loading = placeholder(R.drawable.placeholder),
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    // Back button top-left
                    PlayfulIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        size = 40.dp,
                        containerColor = Playful.Card,
                        modifier = Modifier.align(Alignment.TopStart).padding(10.dp),
                        onClick = { navController.navigateUp() },
                    )
                    // Overlapping rounded square avatar centered at bottom
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .size(86.dp)
                            .padding(end = 3.dp, bottom = 3.dp),
                    ) {
                        Box(
                            Modifier
                                .matchParentSize()
                                .offset(x = 3.dp, y = 3.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(Playful.Ink),
                        )
                        GlideImage(
                            model = overview.avatarImage.ifBlank { overview.headerImage },
                            contentDescription = name,
                            contentScale = ContentScale.Crop,
                            failure = placeholder(R.drawable.placeholder),
                            loading = placeholder(R.drawable.placeholder),
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(20.dp))
                                .background(Playful.SunYellow)
                                .border(2.5.dp, Playful.Ink, RoundedCornerShape(20.dp)),
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                // ── Official Artist Logo inside High-Contrast Ink Sticker Badge! ──
                PlayfulEntityLogoSticker(
                    logo = logoFile,
                    name = name,
                    verified = overview.verified,
                )

                Spacer(Modifier.height(14.dp))

                // ── 3 Neo-Brutalist Stat Boxes (like Reference #3!) ──
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    PlayfulStatBox(
                        value = formatCompactNumber(overview.monthlyListeners),
                        label = "Listeners",
                        modifier = Modifier.weight(1f),
                    )
                    PlayfulStatBox(
                        value = "${overview.topTracks.size}",
                        label = "Top Tracks",
                        modifier = Modifier.weight(1f),
                    )
                    PlayfulStatBox(
                        value = "${overview.popularReleases.size}",
                        label = "Releases",
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(Modifier.height(12.dp))

                // ── Action Bar: Electric Lime Play + Follow + Shuffle ──
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    PlayfulPillButton(
                        text = "Play",
                        icon = Icons.Rounded.PlayArrow,
                        containerColor = Playful.Lime,
                        modifier = Modifier.weight(1f),
                        onClick = { if (songs.isNotEmpty()) playAt(0) },
                    )
                    if (artistUri.isNotBlank() && !artistUri.startsWith("ytmusic:")) {
                        PlayfulPillButton(
                            text = if (following) "Following" else "Follow",
                            icon = if (following) Icons.Rounded.Check else null,
                            containerColor = if (following) Playful.SunYellow else Playful.Card,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val next = !following
                                following = next
                                SongPlayer.setSaved(artistUri, next)
                            },
                        )
                    }
                    PlayfulIconButton(
                        icon = Icons.Rounded.Shuffle,
                        contentDescription = "Shuffle",
                        size = 44.dp,
                        containerColor = Playful.Sky,
                        onClick = {
                            if (songs.isNotEmpty()) {
                                PlayfulJuice.triggerShake(1.25f)
                                Graph.currentSongState.startShuffled(songs)
                            }
                        },
                    )
                }
            }
        }

        // ── Popular Tracks ──
        if (songs.isNotEmpty()) {
            item(key = "playful:artist:top:hdr") {
                Text("POPULAR", color = Playful.Ink, fontSize = 18.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(horizontal = 16.dp))
            }
            itemsIndexed(songs, key = { i, s -> "at:$i:${s.id}:${s.url}" }) { idx, song ->
                PlayfulSongRow(
                    song = song,
                    index = idx + 1,
                    isActive = Graph.currentSongState.songId.value == song.id && Graph.currentSongState.title.value == song.title,
                    isPlaying = Graph.currentSongState.playingState.value,
                    modifier = Modifier.padding(horizontal = 16.dp),
                    onClick = { playAt(idx) },
                    onMore = { onMenuSong(song) },
                )
            }
        }

        // ── Popular Releases ──
        if (overview.popularReleases.isNotEmpty()) {
            item(key = "playful:artist:releases") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("RELEASES", color = Playful.Ink, fontSize = 18.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(horizontal = 16.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(overview.popularReleases, key = { "rel:${it.spotifyId}:${it.name}" }) { alb ->
                            PlayfulCard(
                                containerColor = Playful.Card,
                                cornerRadius = 18.dp,
                                shadowOffset = 3.5.dp,
                                modifier = Modifier.width(142.dp),
                                onClick = { navController.navigate(albumRoute(alb.name, name, alb.spotifyId)) },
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
                                    Text(alb.name, color = Playful.Ink, fontSize = 13.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(alb.year.ifBlank { alb.type }, color = Playful.MutedInk, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }

        // ── Related Artists ──
        if (overview.relatedArtists.isNotEmpty()) {
            item(key = "playful:artist:related") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("FANS ALSO LIKE", color = Playful.Ink, fontSize = 18.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(horizontal = 16.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(overview.relatedArtists, key = { "relA:${it.id}:${it.name}" }) { rel ->
                            PlayfulCard(
                                containerColor = Playful.Card,
                                cornerRadius = 18.dp,
                                shadowOffset = 3.dp,
                                modifier = Modifier.width(120.dp),
                                onClick = { navController.navigate(artistRoute(rel.name, rel.id)) },
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                                    GlideImage(
                                        model = rel.coverUri,
                                        contentDescription = rel.name,
                                        contentScale = ContentScale.Crop,
                                        failure = placeholder(R.drawable.placeholder),
                                        loading = placeholder(R.drawable.placeholder),
                                        modifier = Modifier
                                            .size(76.dp)
                                            .clip(CircleShape)
                                            .background(Playful.Pink)
                                            .border(2.dp, Playful.Ink, CircleShape),
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(rel.name, color = Playful.Ink, fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ──────────────────────────────────────────────────────────────
// PLAYFUL ALBUM & PLAYLIST CONTEXT SCREEN
// ──────────────────────────────────────────────────────────────

@Composable
fun PlayfulAlbumByIdScreen(navController: NavController, name: String, artist: String, id: String) {
    var resolved by remember(name, artist, id) { mutableStateOf(id.ifBlank { null }) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(name, artist, id, attempt) {
        if (resolved == null) {
            resolved = Graph.api.resolveAlbumId(name, artist)
            if (resolved == null) failed = true
        }
    }
    val albumId = resolved
    when {
        albumId != null -> PlayfulContextScreen(navController, type = "album", id = albumId)
        failed -> Box(Modifier.fillMaxSize().background(Playful.Cream).statusBarsPadding().padding(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                PlayfulIconButton(icon = Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", onClick = { navController.navigateUp() })
                PlayfulCard(containerColor = Playful.Card) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                        Text(stringResource(R.string.album_not_found), color = Playful.Ink, fontWeight = FontWeight.Black)
                        PlayfulPillButton(text = "Retry", icon = Icons.Rounded.Refresh, onClick = { failed = false; attempt++ })
                    }
                }
            }
        }
        else -> Box(Modifier.fillMaxSize().background(Playful.Cream), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Playful.Ink, strokeWidth = 3.dp)
        }
    }
}

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
fun PlayfulContextScreen(navController: NavController, type: String, id: String) {
    val vm: ContextViewModel = viewModel()
    val pageState by vm.page.collectAsState()
    val context = LocalContext.current
    var menuSong by remember { mutableStateOf<SongsModel?>(null) }

    LaunchedEffect(type, id) { vm.load(type, id) }

    menuSong?.let { sel ->
        SongOptionsSheet(song = sel, navController = navController, context = context, onDismiss = { menuSong = null })
    }

    Box(Modifier.fillMaxSize().background(Playful.Cream)) {
        PlayfulBackgroundDoodles(color = Playful.Ink.copy(alpha = 0.06f), gearPattern = false)

        when (val res = pageState) {
            is Response.Loading -> {
                Column(Modifier.fillMaxSize().statusBarsPadding().padding(16.dp)) {
                    PlayfulIconButton(icon = Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", onClick = { navController.navigateUp() })
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Playful.Ink, strokeWidth = 3.dp)
                    }
                }
            }
            is Response.Error -> {
                Column(Modifier.fillMaxSize().statusBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    PlayfulIconButton(icon = Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", onClick = { navController.navigateUp() })
                    PlayfulCard(containerColor = Playful.Card) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                            Text(stringResource(R.string.page_load_failed), color = Playful.Ink, fontWeight = FontWeight.Black)
                            PlayfulPillButton(text = "Retry", icon = Icons.Rounded.Refresh, onClick = { vm.reload() })
                        }
                    }
                }
            }
            is Response.Success -> {
                val page: ContextPageModel = res.data
                val isAlbum = page.type == "album"
                val logoFile = if (isAlbum) rememberPageArtwork(Artwork.ALBUM_LOGO, page.uri, page.name, page.ownerName) else null
                val tracks = page.tracks

                fun playAt(idx: Int) {
                    val s = tracks.getOrNull(idx) ?: return
                    PlayfulJuice.triggerShake(1.2f)
                    Graph.currentSongState.updateQueue(tracks)
                    SongPlayer.playSong(s.url, context, contextUri = page.uri.ifBlank { null }, songs = tracks)
                    Graph.currentSongState.updateSongState(s.coverUri, s.title, s.singer, true, s.id, idx, s.album)
                }

                LazyColumn(
                    contentPadding = PaddingValues(top = 12.dp, bottom = PLAYFUL_DETAIL_BOTTOM),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
                ) {
                    item(key = "playful:ctx:top") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        ) {
                            PlayfulIconButton(
                                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                size = 42.dp,
                                containerColor = Playful.Card,
                                onClick = { navController.navigateUp() },
                            )
                            PlayfulBadge(
                                text = page.type.uppercase(),
                                containerColor = if (isAlbum) Playful.SunYellow else Playful.Pink,
                            )
                            if (page.uri.isNotBlank() && page.type != "liked" && !page.uri.startsWith("ytmusic:")) {
                                PlayfulIconButton(
                                    icon = if (vm.contextSaved.value) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    contentDescription = "Save",
                                    size = 42.dp,
                                    containerColor = if (vm.contextSaved.value) Playful.Pink else Playful.Card,
                                    onClick = {
                                        val next = !vm.contextSaved.value
                                        vm.contextSaved.value = next
                                        SongPlayer.setSaved(page.uri, next)
                                    },
                                )
                            } else {
                                Spacer(Modifier.size(42.dp))
                            }
                        }
                    }

                    // ── Hero Framed Album/Playlist Cover + Tilted Card Peek ──
                    item(key = "playful:ctx:hero") {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(216.dp)) {
                                Box(
                                    Modifier
                                        .size(198.dp)
                                        .graphicsLayer { rotationZ = -6f }
                                        .clip(RoundedCornerShape(22.dp))
                                        .background(Playful.Lime)
                                        .border(2.5.dp, Playful.Ink, RoundedCornerShape(22.dp)),
                                )
                                PlayfulCard(
                                    containerColor = Playful.Card,
                                    cornerRadius = 22.dp,
                                    shadowOffset = 4.5.dp,
                                    modifier = Modifier.size(204.dp),
                                ) {
                                    GlideImage(
                                        model = page.coverUri,
                                        contentDescription = page.name,
                                        contentScale = ContentScale.Crop,
                                        failure = placeholder(R.drawable.placeholder),
                                        loading = placeholder(R.drawable.placeholder),
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }

                            Spacer(Modifier.height(14.dp))

                            PlayfulEntityLogoSticker(
                                logo = logoFile,
                                name = page.name,
                                verified = false,
                            )

                            val meta = listOfNotNull(
                                page.ownerName.takeIf { it.isNotBlank() },
                                page.metaLine.takeIf { it.isNotBlank() },
                            ).joinToString(" · ")
                            if (meta.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(meta, color = Playful.MutedInk, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                            }

                            Spacer(Modifier.height(14.dp))

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                PlayfulPillButton(
                                    text = "Play",
                                    icon = Icons.Rounded.PlayArrow,
                                    containerColor = Playful.Lime,
                                    modifier = Modifier.weight(1f),
                                    onClick = { if (tracks.isNotEmpty()) playAt(0) },
                                )
                                PlayfulPillButton(
                                    text = "Shuffle",
                                    icon = Icons.Rounded.Shuffle,
                                    containerColor = Playful.SunYellow,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        if (tracks.isNotEmpty()) {
                                            PlayfulJuice.triggerShake(1.25f)
                                            Graph.currentSongState.startShuffled(tracks)
                                        }
                                    },
                                )
                                if (tracks.isNotEmpty()) {
                                    PlayfulIconButton(
                                        icon = Icons.Rounded.GraphicEq,
                                        contentDescription = "Send to Lobo Band",
                                        size = 44.dp,
                                        containerColor = Playful.Sky,
                                        onClick = { LoboBandManager.sendSongToBand(tracks.first()) },
                                    )
                                }
                            }
                        }
                    }

                    itemsIndexed(tracks, key = { i, s -> "ctx:$i:${s.id}:${s.rowUid}:${s.url}" }) { idx, song ->
                        PlayfulSongRow(
                            song = song,
                            index = idx + 1,
                            isActive = Graph.currentSongState.songId.value == song.id && Graph.currentSongState.title.value == song.title,
                            isPlaying = Graph.currentSongState.playingState.value,
                            modifier = Modifier.padding(horizontal = 16.dp),
                            onClick = { playAt(idx) },
                            onMore = { menuSong = song },
                        )
                    }
                }
            }
        }
    }
}

// ──────────────────────────────────────────────────────────────
// PLAYFUL ARCADE SETTINGS SCREEN (Direct homage to Reference #2!
// Coral-Rose bg, spinning gears, yellow outlined "Settings" title,
// glossy coral bars with chunky black pills for SCREENSHAKE, CRT,
// UI LOOK, PLAYER MOOD, ARTIST LOGOS, LOBO JAM & ALL SETTINGS!)
// ──────────────────────────────────────────────────────────────

@Composable
fun PlayfulSettingsScreen(navController: NavController) {
    val context = LocalContext.current
    var showFullSettings by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { PlayfulJuice.ensureLoaded(context) }

    if (showFullSettings) {
        Box(Modifier.fillMaxSize()) {
            SettingsScreen(navController)
            PlayfulIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back to Arcade Settings",
                size = 42.dp,
                containerColor = Playful.SunYellow,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 16.dp, bottom = 104.dp),
                onClick = { showFullSettings = false },
            )
        }
        return
    }

    val currentLook = LookPref.look
    val shake = PlayfulJuice.screenShake
    val crt = PlayfulJuice.crtMode
    val mood = Playful.activeMood
    val logosOn = EntityLogoPref.enabled

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Playful.ArcadeRose),
    ) {
        // Slowly spinning translucent white retro gears (Reference #2!)
        PlayfulBackgroundDoodles(
            color = Color.White.copy(alpha = 0.22f),
            gearPattern = true,
            active = true,
        )

        LazyColumn(
            contentPadding = PaddingValues(top = 18.dp, bottom = PLAYFUL_DETAIL_BOTTOM, start = 16.dp, end = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            item(key = "arcade:settings:title") {
                Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                    PlayfulPopTitle(
                        text = "Settings",
                        fontSize = 36.sp,
                        fillColor = Playful.SunYellow,
                        shadowColor = Playful.Ink,
                    )
                }
            }

            // 1. UI LOOK (Classic / Immersive / Playful)
            item(key = "arcade:row:look") {
                ArcadeSettingRow(
                    icon = Icons.Rounded.Palette,
                    label = "UI STYLE",
                ) {
                    ArcadeBlackPill(
                        text = "${currentLook.name} ▸",
                        accentDot = Playful.SunYellow,
                        onClick = {
                            val all = Look.entries
                            val next = all[(all.indexOf(currentLook) + 1) % all.size]
                            LookPref.set(context, next)
                        },
                    )
                }
            }

            // 2. BALATRO SCREENSHAKE (NORMAL / WILD / OFF — Reference #2!)
            item(key = "arcade:row:shake") {
                ArcadeSettingRow(
                    icon = Icons.Rounded.Vibration,
                    label = "SCREENSHAKE",
                ) {
                    ArcadeBlackPill(
                        text = shake.label,
                        accentDot = if (shake == PlayfulJuice.ShakeLevel.OFF) Color.Gray else Playful.Lime,
                        onClick = { PlayfulJuice.cycleShakeLevel(context) },
                    )
                }
            }

            // 3. ANIMATED CRT FILTER (ON / ARCADE / OFF)
            item(key = "arcade:row:crt") {
                ArcadeSettingRow(
                    icon = Icons.Rounded.Tv,
                    label = "CRT FILTER",
                ) {
                    ArcadeBlackPill(
                        text = crt.label,
                        accentDot = if (crt == PlayfulJuice.CrtMode.OFF) Color.Gray else Playful.Sky,
                        onClick = { PlayfulJuice.cycleCrtMode(context) },
                    )
                }
            }

            // 4. PLAYER MOOD COLOR PALETTE
            item(key = "arcade:row:mood") {
                ArcadeSettingRow(
                    icon = Icons.Rounded.AutoAwesome,
                    label = "PLAYER MOOD",
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Playful.PlayerMood.entries.forEach { m ->
                            val selected = m == mood
                            Box(
                                Modifier
                                    .size(if (selected) 28.dp else 22.dp)
                                    .clip(CircleShape)
                                    .background(m.bg)
                                    .border(if (selected) 3.dp else 2.dp, Playful.Ink, CircleShape)
                                    .clickable {
                                        Haptics.click()
                                        PlayfulJuice.setPlayerMood(context, m)
                                    },
                            )
                        }
                    }
                }
            }

            // 5. OFFICIAL ARTIST & ALBUM LOGOS
            item(key = "arcade:row:logos") {
                ArcadeSettingRow(
                    icon = Icons.Rounded.AutoAwesome,
                    label = "ARTIST LOGOS",
                ) {
                    PlayfulTogglePill(
                        checked = logosOn,
                        onCheckedChange = { EntityLogoPref.set(context, it) },
                    )
                }
            }

            // 6. LOBO JAM
            item(key = "arcade:row:jam") {
                ArcadeSettingRow(
                    icon = Icons.Rounded.Groups,
                    label = "LOBO JAM",
                ) {
                    ArcadeBlackPill(
                        text = "OPEN ▸",
                        accentDot = Playful.LoboMint,
                        onClick = { LoboJamManager.openSheet() },
                    )
                }
            }

            // 7. ALL ADVANCED SETTINGS (Audio, Downloads, Extensions, Language, Updates, About)
            item(key = "arcade:row:all") {
                ArcadeSettingRow(
                    icon = Icons.Rounded.Tune,
                    label = "ALL SETTINGS",
                ) {
                    ArcadeBlackPill(
                        text = "▸ ▸ ▸",
                        accentDot = Playful.ArcadeRose,
                        onClick = { showFullSettings = true },
                    )
                }
            }
        }

        // Floating back arrow bottom-left (just like Reference #2!)
        PlayfulIconButton(
            icon = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "Back",
            size = 46.dp,
            cornerRadius = 23.dp,
            containerColor = Playful.Card,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .navigationBarsPadding()
                .padding(start = 16.dp, bottom = 104.dp),
            onClick = { navController.navigateUp() },
        )
    }
}

@Composable
private fun ArcadeSettingRow(
    icon: ImageVector,
    label: String,
    trailing: @Composable () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.17f))
            .border(1.5.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White)
                    .border(2.dp, Playful.Ink, RoundedCornerShape(10.dp)),
            ) {
                Icon(icon, contentDescription = null, tint = Playful.Ink, modifier = Modifier.size(19.dp))
            }
            Text(
                text = label,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        trailing()
    }
}

@Composable
private fun ArcadeBlackPill(
    text: String,
    accentDot: Color,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Playful.Ink)
            .border(2.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(50))
            .clickable {
                Haptics.click()
                PlayfulJuice.triggerShake(1.05f)
                onClick()
            }
            .padding(horizontal = 18.dp, vertical = 9.dp),
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(accentDot))
        Text(
            text = text,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 0.6.sp,
        )
    }
}

// ──────────────────────────────────────────────────────────────
// SHARED PLAYFUL DETAIL HELPERS
// ──────────────────────────────────────────────────────────────

/**
 * Displays the official Artist or Album logo inside a bold streetwear Ink-Black sticker pill with
 * a hard Lime offset shadow so white/colored logos look razor-sharp on Playful's warm Cream canvas!
 * Gracefully shows a bold pop title when no logo source exists.
 */
@Composable
private fun PlayfulEntityLogoSticker(
    logo: File?,
    name: String,
    verified: Boolean,
) {
    if (logo != null && logo.isFile) {
        Box(Modifier.padding(end = 4.dp, bottom = 4.dp)) {
            Box(
                Modifier
                    .matchParentSize()
                    .offset(x = 4.dp, y = 4.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Playful.Lime)
                    .border(2.dp, Playful.Ink, RoundedCornerShape(20.dp)),
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(Playful.Ink)
                    .border(2.5.dp, Playful.Ink, RoundedCornerShape(20.dp))
                    .padding(horizontal = 18.dp, vertical = 12.dp),
            ) {
                PageArtworkTitle(
                    logo = logo,
                    name = name,
                    alignment = Alignment.CenterHorizontally,
                    maxLogoHeight = 62.dp,
                    maxLogoWidth = 240.dp,
                    subtitleColor = Playful.SunYellow,
                    showNameCaption = true,
                    fallback = {
                        Text(name, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
                    },
                )
            }
        }
    } else {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = name,
                color = Playful.Ink,
                fontSize = 26.sp,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (verified) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(Playful.Lime)
                        .border(2.dp, Playful.Ink, RoundedCornerShape(7.dp)),
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = "Verified", tint = Playful.Ink, modifier = Modifier.size(14.dp))
                }
            }
        }
    }
}

@Composable
private fun PlayfulStatBox(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    PlayfulCard(
        containerColor = Playful.Card,
        cornerRadius = 14.dp,
        shadowOffset = 2.5.dp,
        modifier = modifier,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 6.dp),
        ) {
            Text(value, color = Playful.Ink, fontSize = 16.sp, fontWeight = FontWeight.Black, maxLines = 1)
            Text(label, color = Playful.MutedInk, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

private fun formatCompactNumber(n: Long?): String {
    if (n == null || n <= 0L) return "—"
    return when {
        n >= 1_000_000L -> String.format("%.1fM", n / 1_000_000.0)
        n >= 1_000L -> String.format("%.1fK", n / 1_000.0)
        else -> n.toString()
    }
}
