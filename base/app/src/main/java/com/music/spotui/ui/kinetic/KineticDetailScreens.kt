package com.music.spotui.ui.kinetic

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.graphics.Brush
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
import com.music.spotui.data.preferences.EqualizerPref
import com.music.spotui.data.preferences.Look
import com.music.spotui.data.preferences.LookPref
import com.music.spotui.di.Graph
import com.music.spotui.di.Haptics
import com.music.spotui.di.SongPlayer
import com.music.spotui.jam.LoboJamManager
import com.music.spotui.social.SocialIntegrationsSheet
import com.music.spotui.social.rememberFaceTrackingToggle
import com.music.spotui.social.socialIntegrationsSummary
import com.music.spotui.ui.components.PageArtworkTitle
import com.music.spotui.ui.components.SongOptionsSheet
import com.music.spotui.ui.components.rememberPageArtwork
import com.music.spotui.ui.look.LocalSpatialParallax
import com.music.spotui.ui.look.SpatialParallaxPref
import com.music.spotui.ui.navigation.Routes
import com.music.spotui.ui.navigation.albumRoute
import com.music.spotui.ui.navigation.artistRoute
import com.music.spotui.ui.screens.ContextViewModel
import com.music.spotui.ui.screens.SettingsScreen
import com.music.spotui.ui.viewmodel.ArtistViewModel
import java.io.File
import java.util.Locale

// ──────────────────────────────────────────────────────────────────────────
// 1. KINETIC 3D ARTIST SCREEN (Official Artist Logo + 3D Releases Carousel)
// ──────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
fun KineticArtistScreen(navController: NavController, artistName: String, artistId: String = "") {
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

    Box(Modifier.fillMaxSize()) {
        when (val state = overviewState) {
            is Response.Loading -> {
                KineticCorridorBackground(scrollOffsetPx = { 0f })
                Column(Modifier.fillMaxSize().statusBarsPadding()) {
                    KineticTopBar(title = artistName, subtitle = "ARTIST", onBack = { navController.navigateUp() })
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Kinetic.Accent, strokeWidth = 2.dp)
                    }
                }
            }
            is Response.Error -> {
                KineticCorridorBackground(scrollOffsetPx = { 0f })
                Column(Modifier.fillMaxSize().statusBarsPadding()) {
                    KineticTopBar(title = artistName, subtitle = "ARTIST", onBack = { navController.navigateUp() })
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        KineticPill(text = "RETRY", selected = true, icon = Icons.Rounded.Refresh) {
                            vm.loadArtistOverview(artistName, artistId)
                        }
                    }
                }
            }
            is Response.Success -> {
                KineticArtistContent(navController, vm, state.data, artistName) { menuSong = it }
            }
        }
    }
}

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
private fun KineticArtistContent(
    navController: NavController,
    vm: ArtistViewModel,
    overview: ArtistOverviewModel,
    fallbackName: String,
    onMenuSong: (SongsModel) -> Unit,
) {
    val context = LocalContext.current
    val pose = LocalSpatialParallax.current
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
    val listState = rememberLazyListState()

    fun playAt(index: Int) {
        val s = songs.getOrNull(index) ?: return
        vm.updateQueue(songs)
        SongPlayer.playSong(s.url, context, contextUri = artistUri.ifBlank { null }, songs = songs)
        vm.updateSongState(s.coverUri, s.title, s.singer, true, s.id, index, s.album)
    }

    Box(Modifier.fillMaxSize()) {
        KineticCorridorBackground(
            scrollOffsetPx = { listState.firstVisibleItemIndex * 200f + listState.firstVisibleItemScrollOffset },
        )

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = 8.dp, bottom = KINETIC_BOTTOM_CLEARANCE),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
        ) {
            item(key = "kartist:top") {
                KineticTopBar(
                    title = name,
                    subtitle = if (overview.verified) "VERIFIED ARTIST" else "ARTIST",
                    onBack = { navController.navigateUp() },
                )
            }

            item(key = "kartist:hero") {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                ) {
                    Box(Modifier.fillMaxWidth().height(210.dp)) {
                        // Deep-layer studio banner
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(166.dp)
                                .graphicsLayer {
                                    if (KineticPref.parallax3d && pose.active) {
                                        translationX = -pose.x * 10.dp.toPx()
                                        translationY = -pose.y * 8.dp.toPx()
                                    }
                                }
                                .clip(RoundedCornerShape(18.dp))
                                .background(Kinetic.Surface)
                                .border(Kinetic.BorderWidth, Kinetic.StrongBorder, RoundedCornerShape(18.dp)),
                        ) {
                            GlideImage(
                                model = overview.headerImage.ifBlank { overview.avatarImage },
                                contentDescription = name,
                                contentScale = ContentScale.Crop,
                                failure = placeholder(R.drawable.placeholder),
                                loading = placeholder(R.drawable.placeholder),
                                modifier = Modifier.fillMaxSize(),
                            )
                            Box(
                                Modifier.fillMaxSize().background(
                                    Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.65f)),
                                ),
                            )
                        }
                        // Floating foreground 3D portrait
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .size(92.dp)
                                .graphicsLayer {
                                    if (KineticPref.parallax3d && pose.active) {
                                        translationX = pose.x * 12.dp.toPx()
                                        translationY = pose.y * 10.dp.toPx()
                                        rotationY = pose.x * 11f
                                        rotationX = -pose.y * 9f
                                        cameraDistance = 11.5f * this.density
                                    }
                                }
                                .clip(CircleShape)
                                .background(Kinetic.Surface)
                                .border(2.dp, Kinetic.StrongBorder, CircleShape),
                        ) {
                            GlideImage(
                                model = overview.avatarImage.ifBlank { overview.headerImage },
                                contentDescription = name,
                                contentScale = ContentScale.Crop,
                                failure = placeholder(R.drawable.placeholder),
                                loading = placeholder(R.drawable.placeholder),
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    KineticEntityLogo(logo = logoFile, name = name, verified = overview.verified)
                    Spacer(Modifier.height(14.dp))

                    // Monospace stat strip
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        KineticStatTile(formatCompact(overview.monthlyListeners), "LISTENERS", Modifier.weight(1f))
                        KineticStatTile("${overview.topTracks.size}", "TOP TRACKS", Modifier.weight(1f))
                        KineticStatTile("${overview.popularReleases.size}", "RELEASES", Modifier.weight(1f))
                    }

                    Spacer(Modifier.height(14.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        KineticPill(
                            text = "PLAY",
                            selected = true,
                            icon = Icons.Rounded.PlayArrow,
                            modifier = Modifier.weight(1f),
                            onClick = { if (songs.isNotEmpty()) playAt(0) },
                        )
                        if (artistUri.isNotBlank() && !artistUri.startsWith("ytmusic:")) {
                            KineticPill(
                                text = if (following) "FOLLOWING" else "FOLLOW",
                                selected = following,
                                icon = if (following) Icons.Rounded.Check else null,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    val next = !following
                                    following = next
                                    SongPlayer.setSaved(artistUri, next)
                                },
                            )
                        }
                        KineticIconButton(
                            icon = Icons.Rounded.Shuffle,
                            contentDescription = "Shuffle",
                            size = 38.dp,
                            onClick = { if (songs.isNotEmpty()) Graph.currentSongState.startShuffled(songs) },
                        )
                    }
                }
            }

            if (songs.isNotEmpty()) {
                item(key = "kartist:top:hdr") { KineticSectionHeader(index = 1, title = "Popular") }
                itemsIndexed(songs, key = { i, s -> "kat:$i:${s.id}:${s.url}" }) { idx, song ->
                    KineticSongRow(
                        song = song,
                        index = idx + 1,
                        isActive = Graph.currentSongState.songId.value == song.id && Graph.currentSongState.title.value == song.title,
                        isPlaying = Graph.currentSongState.playingState.value,
                        modifier = Modifier.padding(horizontal = 20.dp),
                        onClick = { playAt(idx) },
                        onMore = { onMenuSong(song) },
                    )
                }
            }

            if (overview.popularReleases.isNotEmpty()) {
                item(key = "kartist:releases") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        KineticSectionHeader(index = 2, title = "Releases")
                        Kinetic3dCarousel(
                            items = overview.popularReleases,
                            key = { _, a -> "krel:${a.spotifyId}:${a.name}" },
                        ) { _, alb, focus ->
                            Column(
                                modifier = Modifier
                                    .width(146.dp)
                                    .clickable {
                                        Haptics.click()
                                        navController.navigate(albumRoute(alb.name, name, alb.spotifyId))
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
                                Text(alb.year.ifBlank { alb.type }, color = Kinetic.Muted, fontFamily = Kinetic.Mono, fontSize = 10.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }

            if (overview.relatedArtists.isNotEmpty()) {
                item(key = "kartist:related") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        KineticSectionHeader(index = 3, title = "Fans Also Like")
                        Kinetic3dCarousel(
                            items = overview.relatedArtists,
                            key = { _, r -> "krelA:${r.id}:${r.name}" },
                        ) { _, rel, _ ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(110.dp)
                                    .clickable {
                                        Haptics.click()
                                        navController.navigate(artistRoute(rel.name, rel.id))
                                    },
                            ) {
                                GlideImage(
                                    model = rel.coverUri,
                                    contentDescription = rel.name,
                                    contentScale = ContentScale.Crop,
                                    failure = placeholder(R.drawable.placeholder),
                                    loading = placeholder(R.drawable.placeholder),
                                    modifier = Modifier
                                        .size(86.dp)
                                        .clip(CircleShape)
                                        .background(Kinetic.Surface)
                                        .border(Kinetic.BorderWidth, Kinetic.StrongBorder, CircleShape),
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(rel.name, color = Kinetic.Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ──────────────────────────────────────────────────────────────────────────
// 2. KINETIC 3D ALBUM & PLAYLIST CONTEXT SCREEN
// ──────────────────────────────────────────────────────────────────────────

@Composable
fun KineticAlbumByIdScreen(navController: NavController, name: String, artist: String, id: String) {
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
        albumId != null -> KineticContextScreen(navController, type = "album", id = albumId)
        failed -> Box(Modifier.fillMaxSize()) {
            KineticCorridorBackground(scrollOffsetPx = { 0f })
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                KineticTopBar(title = name, subtitle = "ALBUM", onBack = { navController.navigateUp() })
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    KineticPill(text = "RETRY", selected = true, icon = Icons.Rounded.Refresh) { failed = false; attempt++ }
                }
            }
        }
        else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            KineticCorridorBackground(scrollOffsetPx = { 0f })
            CircularProgressIndicator(color = Kinetic.Accent, strokeWidth = 2.dp)
        }
    }
}

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
fun KineticContextScreen(navController: NavController, type: String, id: String) {
    val vm: ContextViewModel = viewModel()
    val pageState by vm.page.collectAsState()
    val context = LocalContext.current
    val pose = LocalSpatialParallax.current
    var menuSong by remember { mutableStateOf<SongsModel?>(null) }

    LaunchedEffect(type, id) { vm.load(type, id) }

    menuSong?.let { sel ->
        SongOptionsSheet(song = sel, navController = navController, context = context, onDismiss = { menuSong = null })
    }

    Box(Modifier.fillMaxSize()) {
        when (val res = pageState) {
            is Response.Loading -> {
                KineticCorridorBackground(scrollOffsetPx = { 0f })
                Column(Modifier.fillMaxSize().statusBarsPadding()) {
                    KineticTopBar(title = type.uppercase(), onBack = { navController.navigateUp() })
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Kinetic.Accent, strokeWidth = 2.dp)
                    }
                }
            }
            is Response.Error -> {
                KineticCorridorBackground(scrollOffsetPx = { 0f })
                Column(Modifier.fillMaxSize().statusBarsPadding()) {
                    KineticTopBar(title = type.uppercase(), onBack = { navController.navigateUp() })
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        KineticPill(text = "RETRY", selected = true, icon = Icons.Rounded.Refresh) { vm.reload() }
                    }
                }
            }
            is Response.Success -> {
                val page: ContextPageModel = res.data
                val isAlbum = page.type == "album"
                val logoFile = if (isAlbum) rememberPageArtwork(Artwork.ALBUM_LOGO, page.uri, page.name, page.ownerName) else null
                val tracks = page.tracks
                val listState = rememberLazyListState()

                fun playAt(idx: Int) {
                    val s = tracks.getOrNull(idx) ?: return
                    Graph.currentSongState.updateQueue(tracks)
                    SongPlayer.playSong(s.url, context, contextUri = page.uri.ifBlank { null }, songs = tracks)
                    Graph.currentSongState.updateSongState(s.coverUri, s.title, s.singer, true, s.id, idx, s.album)
                }

                KineticCorridorBackground(
                    scrollOffsetPx = { listState.firstVisibleItemIndex * 180f + listState.firstVisibleItemScrollOffset },
                )

                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(top = 8.dp, bottom = KINETIC_BOTTOM_CLEARANCE),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
                ) {
                    item(key = "kctx:top") {
                        KineticTopBar(
                            title = page.name,
                            subtitle = page.type.uppercase(),
                            onBack = { navController.navigateUp() },
                            trailing = {
                                if (page.uri.isNotBlank() && page.type != "liked" && !page.uri.startsWith("ytmusic:")) {
                                    KineticIconButton(
                                        icon = if (vm.contextSaved.value) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                        contentDescription = "Save",
                                        size = 40.dp,
                                        tint = if (vm.contextSaved.value) Kinetic.ElectricCrimson else Kinetic.Ink,
                                        onClick = {
                                            val next = !vm.contextSaved.value
                                            vm.contextSaved.value = next
                                            SongPlayer.setSaved(page.uri, next)
                                        },
                                    )
                                } else Spacer(Modifier.size(40.dp))
                            },
                        )
                    }

                    item(key = "kctx:hero") {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                        ) {
                            val coverShape = RoundedCornerShape(18.dp)
                            Box(
                                modifier = Modifier
                                    .size(214.dp)
                                    .graphicsLayer {
                                        if (KineticPref.parallax3d && pose.active) {
                                            translationX = pose.x * 15.dp.toPx()
                                            translationY = pose.y * 12.dp.toPx()
                                            rotationY = pose.x * 13f
                                            rotationX = -pose.y * 11f
                                            val s = 1f + pose.z * 0.07f
                                            scaleX = s
                                            scaleY = s
                                            cameraDistance = 11f * this.density
                                        }
                                        shadowElevation = 20.dp.toPx()
                                        shape = coverShape
                                        clip = true
                                    }
                                    .background(Kinetic.Surface)
                                    .kineticJewelSheen(cornerRadius = 18.dp, focus = 1f),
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

                            Spacer(Modifier.height(14.dp))
                            KineticEntityLogo(logo = logoFile, name = page.name, verified = false)

                            val meta = listOfNotNull(
                                page.ownerName.takeIf { it.isNotBlank() },
                                page.metaLine.takeIf { it.isNotBlank() },
                            ).joinToString(" · ")
                            if (meta.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(meta, color = Kinetic.Muted, fontSize = 12.sp, textAlign = TextAlign.Center)
                            }

                            Spacer(Modifier.height(14.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                KineticPill(
                                    text = "PLAY",
                                    selected = true,
                                    icon = Icons.Rounded.PlayArrow,
                                    modifier = Modifier.weight(1f),
                                    onClick = { if (tracks.isNotEmpty()) playAt(0) },
                                )
                                KineticPill(
                                    text = "SHUFFLE",
                                    selected = false,
                                    icon = Icons.Rounded.Shuffle,
                                    modifier = Modifier.weight(1f),
                                    onClick = { if (tracks.isNotEmpty()) Graph.currentSongState.startShuffled(tracks) },
                                )
                                if (tracks.isNotEmpty()) {
                                    KineticIconButton(
                                        icon = Icons.Rounded.GraphicEq,
                                        contentDescription = "Send to Lobo Band",
                                        size = 38.dp,
                                        onClick = { LoboBandManager.sendSongToBand(tracks.first()) },
                                    )
                                }
                            }
                        }
                    }

                    itemsIndexed(tracks, key = { i, s -> "kctx:$i:${s.id}:${s.rowUid}:${s.url}" }) { idx, song ->
                        KineticSongRow(
                            song = song,
                            index = idx + 1,
                            isActive = Graph.currentSongState.songId.value == song.id && Graph.currentSongState.title.value == song.title,
                            isPlaying = Graph.currentSongState.playingState.value,
                            modifier = Modifier.padding(horizontal = 20.dp),
                            onClick = { playAt(idx) },
                            onMore = { menuSong = song },
                        )
                    }
                }
            }
        }
    }
}

// ──────────────────────────────────────────────────────────────────────────
// 3. KINETIC 3D STUDIO SETTINGS SCREEN (100% Unified Dark Obsidian / Studio Light)
// ──────────────────────────────────────────────────────────────────────────

private data class KineticOption<T>(val value: T, val title: String, val subtitle: String = "")

@Composable
fun KineticSettingsScreen(navController: NavController) {
    val context = LocalContext.current
    var showFullSettings by remember { mutableStateOf(false) }
    var showSocialSheet by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val onFaceToggle = rememberFaceTrackingToggle()

    LaunchedEffect(Unit) {
        KineticPref.ensureLoaded(context)
        SpatialParallaxPref.ensureLoaded(context)
    }

    if (showSocialSheet) {
        SocialIntegrationsSheet(onDismiss = { showSocialSheet = false })
    }

    BackHandler(enabled = showFullSettings) { showFullSettings = false }
    if (showFullSettings) {
        SettingsScreen(navController, onBack = { showFullSettings = false })
        return
    }

    val look = LookPref.look
    val themeMode = KineticPref.themeMode
    val carouselMode = KineticPref.carouselMode

    Box(Modifier.fillMaxSize()) {
        KineticCorridorBackground(
            scrollOffsetPx = { listState.firstVisibleItemIndex * 140f + listState.firstVisibleItemScrollOffset },
        )

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = 8.dp, bottom = KINETIC_BOTTOM_CLEARANCE),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
        ) {
            item(key = "kset:top") {
                KineticTopBar(
                    title = "Settings",
                    subtitle = "LOBO KINETIC 3D",
                    onBack = { navController.navigateUp() },
                )
            }

            // 1. UI STYLE DROPDOWN (Kinetic 3D / Immersive / Classic)
            item(key = "kset:look") {
                KineticDropdownRow(
                    icon = Icons.Rounded.Palette,
                    title = "UI Style",
                    selectedLabel = when (look) {
                        Look.KINETIC -> "Kinetic 3D"
                        Look.IMMERSIVE -> "Immersive"
                        Look.CLASSIC -> "Classic"
                    },
                    expanded = expanded == "look",
                    onToggle = { expanded = if (expanded == "look") null else "look" },
                    options = listOf(
                        KineticOption(Look.KINETIC, "Kinetic 3D", "3D Z-corridor, DISC™ wave, Search arc & Viewfinder landing"),
                        KineticOption(Look.IMMERSIVE, "Immersive", "Liquid Glass, RGB optical dot-matrix wave & deep parallax"),
                        KineticOption(Look.CLASSIC, "Classic", "Clean dark minimal Spotify-style layout"),
                    ),
                    selectedValue = look,
                    onSelect = { expanded = null; LookPref.set(context, it) },
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }

            // 2. COLOR POLARITY (Dark Obsidian <-> Studio Light)
            item(key = "kset:theme") {
                KineticDropdownRow(
                    icon = Icons.Rounded.DarkMode,
                    title = "Studio Theme",
                    selectedLabel = themeMode.label,
                    expanded = expanded == "theme",
                    onToggle = { expanded = if (expanded == "theme") null else "theme" },
                    options = KineticThemeMode.entries.map { KineticOption(it, it.label, it.subtitle) },
                    selectedValue = themeMode,
                    onSelect = { expanded = null; KineticPref.setThemeMode(context, it) },
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }

            // 3. 3D CAROUSEL STYLE (Wave <-> Shelf)
            item(key = "kset:carousel") {
                KineticDropdownRow(
                    icon = Icons.Rounded.ViewCarousel,
                    title = "3D Horizontal Swipe",
                    selectedLabel = carouselMode.label,
                    expanded = expanded == "carousel",
                    onToggle = { expanded = if (expanded == "carousel") null else "carousel" },
                    options = listOf(
                        KineticOption(KineticCarouselMode.WAVE, "3D Wave", "Floating S-curve jewel cases with specular glint"),
                        KineticOption(KineticCarouselMode.SHELF, "3D Shelf", "Tight upright studio shelf perspective"),
                    ),
                    selectedValue = carouselMode,
                    onSelect = { expanded = null; KineticPref.setCarouselMode(context, it) },
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }

            // 4. 3D EYE / FACE TRACKER (Hollow Phone Box Illusion!)
            item(key = "kset:eyetrack") {
                val faceOn = SpatialParallaxPref.faceTracking
                val locked = SpatialParallaxPref.faceLocked
                KineticSettingRow(
                    icon = Icons.Rounded.Visibility,
                    title = "3D Eye & Face Tracker",
                    subtitle = if (locked) "Camera locked — real hollow-screen 3D window active!"
                    else "Zero-lag eye/head tracking + 200Hz gyro fusion (auto-stops in background)",
                    modifier = Modifier.padding(horizontal = 20.dp),
                ) {
                    KineticToggle(
                        checked = faceOn,
                        onCheckedChange = { want ->
                            if (want && !KineticPref.parallax3d) KineticPref.setParallax3d(context, true)
                            onFaceToggle(want)
                        },
                        onLabel = if (locked) "LIVE" else "ON",
                    )
                }
            }

            // 5. 3D HOLLOW DEPTH STRENGTH SLIDER
            item(key = "kset:depth") {
                val strength = SpatialParallaxPref.depthStrength
                KineticCard(containerColor = Kinetic.SurfaceGlass, cornerRadius = 16.dp, modifier = Modifier.padding(horizontal = 20.dp)) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Hollow 3D Depth", color = Kinetic.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                String.format(Locale.US, "%.1f×", strength),
                                color = Kinetic.Accent,
                                fontFamily = Kinetic.Mono,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Slider(
                            value = strength,
                            onValueChange = { SpatialParallaxPref.setDepthStrength(context, it) },
                            valueRange = 0.5f..2.4f,
                            colors = SliderDefaults.colors(thumbColor = Kinetic.Accent, activeTrackColor = Kinetic.Accent),
                        )
                    }
                }
            }

            // 6. 3D CORRIDOR WIREFRAME + PARALLAX + LANDING PAGE + ARTIST LOGOS
            item(key = "kset:wireframe") {
                KineticSettingRow(
                    icon = Icons.Rounded.GridOn,
                    title = "3D Wireframe Corridor",
                    subtitle = "1-point perspective tunnel responding to scroll & eyes",
                    modifier = Modifier.padding(horizontal = 20.dp),
                ) {
                    KineticToggle(checked = KineticPref.corridorWireframe, onCheckedChange = { KineticPref.setCorridorWireframe(context, it) })
                }
            }

            item(key = "kset:landing") {
                KineticSettingRow(
                    icon = Icons.Rounded.CropFree,
                    title = "Interactive Landing Page",
                    subtitle = "Show Viewfinder Top-Listened stack & START on launch",
                    modifier = Modifier.padding(horizontal = 20.dp),
                ) {
                    KineticToggle(checked = KineticPref.landingOnLaunch, onCheckedChange = { KineticPref.setLandingOnLaunch(context, it) })
                }
            }

            item(key = "kset:parallax") {
                KineticSettingRow(
                    icon = Icons.Rounded.Layers,
                    title = "3D Spatial Parallax",
                    subtitle = "Tilt & eye-tracked depth across cards, player, and dock",
                    modifier = Modifier.padding(horizontal = 20.dp),
                ) {
                    KineticToggle(checked = KineticPref.parallax3d, onCheckedChange = { KineticPref.setParallax3d(context, it) })
                }
            }

            item(key = "kset:logos") {
                KineticSettingRow(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "Official Artist & Album Logos",
                    subtitle = "Show official band/artist emblems when available",
                    modifier = Modifier.padding(horizontal = 20.dp),
                ) {
                    KineticToggle(checked = EntityLogoPref.enabled, onCheckedChange = { EntityLogoPref.set(context, it) })
                }
            }

            // 7. DOLBY ATMOS, KARAOKE, BIT-PERFECT USB & EQ
            item(key = "kset:eq") {
                val eqSub = buildList {
                    if (EqualizerPref.dolbyAtmos) add("Dolby Atmos: ${EqualizerPref.dolbyAtmosMode.label}")
                    if (EqualizerPref.vocalReduction > 0.01f) add("Karaoke -${(EqualizerPref.vocalReduction * 100).toInt()}%")
                    if (EqualizerPref.bitPerfectUsb) add("Bit-Perfect USB")
                }.joinToString(" · ").ifBlank { "Dolby Atmos · Karaoke · Bit-Perfect USB · 10-Band EQ" }
                KineticSettingRow(
                    icon = Icons.Rounded.SurroundSound,
                    title = "Dolby Atmos, Karaoke & EQ",
                    subtitle = eqSub,
                    modifier = Modifier.padding(horizontal = 20.dp),
                    onClick = { navController.navigate(Routes.Equalizer.route) },
                ) {
                    KineticPill(text = "OPEN", selected = false) { navController.navigate(Routes.Equalizer.route) }
                }
            }

            // 8. DISCORD RPC & SCROBBLING
            item(key = "kset:social") {
                KineticSettingRow(
                    icon = Icons.Rounded.Groups,
                    title = "Discord RPC & Scrobbling",
                    subtitle = socialIntegrationsSummary(),
                    modifier = Modifier.padding(horizontal = 20.dp),
                    onClick = { showSocialSheet = true },
                ) {
                    KineticPill(text = "OPEN", selected = false) { showSocialSheet = true }
                }
            }

            // 9. LOBO JAM & LOBO BAND (kept neatly accessible without cluttering bottom nav!)
            item(key = "kset:jam") {
                KineticSettingRow(
                    icon = Icons.Rounded.Groups,
                    title = "Lobo Jam",
                    subtitle = "Listen together live online or over local Wi-Fi",
                    modifier = Modifier.padding(horizontal = 20.dp),
                    onClick = { LoboJamManager.openSheet() },
                ) {
                    KineticPill(text = "OPEN", selected = false) { LoboJamManager.openSheet() }
                }
            }

            item(key = "kset:band") {
                KineticSettingRow(
                    icon = Icons.Rounded.GraphicEq,
                    title = "Lobo Band Studio",
                    subtitle = "BandSync metronome & stems (band.keroyokan.com)",
                    modifier = Modifier.padding(horizontal = 20.dp),
                    onClick = { navController.navigate(Routes.Band.route) },
                ) {
                    KineticPill(text = "OPEN", selected = false) { navController.navigate(Routes.Band.route) }
                }
            }

            // 10. ALL ADVANCED SETTINGS (Audio Quality, Extensions, Downloads, Updates, About)
            item(key = "kset:all") {
                KineticSettingRow(
                    icon = Icons.Rounded.Tune,
                    title = "All Settings",
                    subtitle = "Extensions, Lossless sources, Downloads, Language & Updates",
                    modifier = Modifier.padding(horizontal = 20.dp),
                    onClick = { showFullSettings = true },
                ) {
                    KineticPill(text = "OPEN", selected = true) { showFullSettings = true }
                }
            }
        }
    }
}

@Composable
private fun <T> KineticDropdownRow(
    icon: ImageVector,
    title: String,
    selectedLabel: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    options: List<KineticOption<T>>,
    selectedValue: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rot by animateFloatAsState(if (expanded) 180f else 0f, Kinetic.spatialSpring(), label = "kdropRot")
    KineticCard(containerColor = Kinetic.SurfaceGlass, cornerRadius = 16.dp, modifier = modifier) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth().clickable { Haptics.click(); onToggle() },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f)) {
                    Icon(icon, contentDescription = null, tint = Kinetic.Accent, modifier = Modifier.size(20.dp))
                    Text(title, color = Kinetic.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Kinetic.SurfaceRaised)
                        .border(Kinetic.BorderWidth, Kinetic.StrongBorder, RoundedCornerShape(50))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(selectedLabel, color = Kinetic.Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Icon(Icons.Rounded.ExpandMore, contentDescription = null, tint = Kinetic.Muted, modifier = Modifier.size(16.dp).graphicsLayer { rotationZ = rot })
                }
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(Kinetic.morphSpring()) + fadeIn(tween(180)),
                exit = shrinkVertically(tween(180)) + fadeOut(tween(140)),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    options.forEach { opt ->
                        val sel = opt.value == selectedValue
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (sel) Kinetic.PillActiveBg else Kinetic.SurfaceRaised)
                                .clickable { Haptics.click(); onSelect(opt.value) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(opt.title, color = if (sel) Kinetic.PillActiveFg else Kinetic.Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                if (opt.subtitle.isNotBlank()) {
                                    Text(opt.subtitle, color = if (sel) Kinetic.PillActiveFg.copy(alpha = 0.72f) else Kinetic.Muted, fontSize = 11.sp)
                                }
                            }
                            if (sel) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = Kinetic.Accent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KineticSettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit,
) {
    KineticCard(containerColor = Kinetic.SurfaceGlass, cornerRadius = 16.dp, modifier = modifier, onClick = onClick) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(icon, contentDescription = null, tint = Kinetic.Accent, modifier = Modifier.size(20.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, color = Kinetic.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(subtitle, color = Kinetic.Muted, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.width(10.dp))
            trailing()
        }
    }
}

@Composable
private fun KineticEntityLogo(logo: File?, name: String, verified: Boolean) {
    if (logo != null && logo.isFile) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF0A0A0D))
                .border(Kinetic.BorderWidth, Kinetic.StrongBorder, RoundedCornerShape(16.dp))
                .padding(horizontal = 18.dp, vertical = 10.dp),
        ) {
            PageArtworkTitle(
                logo = logo,
                name = name,
                alignment = Alignment.CenterHorizontally,
                maxLogoHeight = 56.dp,
                maxLogoWidth = 230.dp,
                subtitleColor = Kinetic.ElectricMint,
                showNameCaption = true,
                fallback = {
                    Text(name, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                },
            )
        }
    } else {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = name,
                color = Kinetic.Ink,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (verified) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(20.dp).clip(CircleShape).background(Kinetic.Accent),
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = "Verified", tint = Color.Black, modifier = Modifier.size(13.dp))
                }
            }
        }
    }
}

@Composable
private fun KineticStatTile(value: String, label: String, modifier: Modifier = Modifier) {
    KineticCard(containerColor = Kinetic.SurfaceGlass, cornerRadius = 14.dp, modifier = modifier) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 6.dp),
        ) {
            Text(value, color = Kinetic.Ink, fontFamily = Kinetic.Mono, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(label, color = Kinetic.Muted, fontFamily = Kinetic.Mono, fontSize = 9.sp, letterSpacing = 0.8.sp, maxLines = 1)
        }
    }
}

private fun formatCompact(n: Long?): String {
    if (n == null || n <= 0L) return "—"
    return when {
        n >= 1_000_000L -> String.format(Locale.US, "%.1fM", n / 1_000_000.0)
        n >= 1_000L -> String.format(Locale.US, "%.1fK", n / 1_000.0)
        else -> n.toString()
    }
}
