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
import androidx.compose.material3.HorizontalDivider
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
import com.music.spotui.ui.look.ParallaxTuning
import com.music.spotui.ui.look.SpatialParallaxPref
import com.music.spotui.ui.look.SpatialZLayer
import com.music.spotui.ui.look.offAxisDynamicShadow
import com.music.spotui.ui.look.offAxisParallaxLayer
import com.music.spotui.ui.navigation.Routes
import com.music.spotui.ui.navigation.albumRoute
import com.music.spotui.ui.navigation.artistRoute
import com.music.spotui.ui.screens.ContextViewModel
import com.music.spotui.ui.screens.SettingsScreen
import com.music.spotui.ui.viewmodel.ArtistViewModel
import java.io.File
import java.util.Locale

// ──────────────────────────────────────────────────────────────────────────
// 1. KINETIC ARTIST SCREEN (Pure Editorial Monochrome + Official Logo + 3D CD Releases)
// ──────────────────────────────────────────────────────────────────────────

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

    Box(Modifier.fillMaxSize().background(Kinetic.Bg)) {
        when (val state = overviewState) {
            is Response.Loading -> {
                Column(Modifier.fillMaxSize().statusBarsPadding()) {
                    KineticTopBar(title = artistName, subtitle = "ARTIST", onBack = { navController.navigateUp() })
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Kinetic.Ink, strokeWidth = 1.5.dp, modifier = Modifier.size(24.dp))
                    }
                }
            }
            is Response.Error -> {
                Column(Modifier.fillMaxSize().statusBarsPadding()) {
                    KineticTopBar(title = artistName, subtitle = "ARTIST", onBack = { navController.navigateUp() })
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        KineticPill(text = "Retry", selected = true, icon = Icons.Rounded.Refresh) {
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

    Box(Modifier.fillMaxSize().background(Kinetic.Bg)) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = 6.dp, bottom = KINETIC_BOTTOM_CLEARANCE),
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
                    Box(Modifier.fillMaxWidth().height(206.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(164.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Kinetic.Surface),
                        ) {
                            GlideImage(
                                model = overview.headerImage.ifBlank { overview.avatarImage },
                                contentDescription = name,
                                contentScale = ContentScale.Crop,
                                failure = placeholder(R.drawable.placeholder),
                                loading = placeholder(R.drawable.placeholder),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .offAxisParallaxLayer(
                                        layer = SpatialZLayer.BACKGROUND,
                                        depthMultiplier = 0.65f,
                                        enabled = KineticPref.parallax3d,
                                    ),
                            )
                            Box(
                                Modifier.fillMaxSize().background(
                                    Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.65f)),
                                ),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .size(88.dp)
                                .offAxisParallaxLayer(
                                    layer = SpatialZLayer.FOREGROUND_CARD,
                                    cornerRadius = 44.dp,
                                    depthMultiplier = 0.68f,
                                    shadowAlpha = 0.36f,
                                    enabled = KineticPref.parallax3d && pose.active,
                                )
                                .clip(CircleShape)
                                .background(Kinetic.Surface)
                                .border(1.5.dp, Kinetic.StrongBorder, CircleShape),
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

                    Spacer(Modifier.height(14.dp))
                    KineticEntityLogo(logo = logoFile, name = name, verified = overview.verified)

                    val listenersText = formatCompact(overview.monthlyListeners)
                    if (listenersText != "—") {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "$listenersText MONTHLY LISTENERS",
                            color = Kinetic.Muted,
                            fontFamily = Kinetic.Mono,
                            fontSize = 10.sp,
                            letterSpacing = 1.1.sp,
                        )
                    }

                    Spacer(Modifier.height(16.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        KineticPill(
                            text = "Play",
                            selected = true,
                            icon = Icons.Rounded.PlayArrow,
                            modifier = Modifier.weight(1f),
                            onClick = { if (songs.isNotEmpty()) playAt(0) },
                        )
                        if (artistUri.isNotBlank() && !artistUri.startsWith("ytmusic:")) {
                            KineticPill(
                                text = if (following) "Following" else "Follow",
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
                            size = 36.dp,
                            onClick = { if (songs.isNotEmpty()) Graph.currentSongState.startShuffled(songs) },
                        )
                    }
                }
            }

            if (songs.isNotEmpty()) {
                item(key = "kartist:top:hdr") { KineticSectionHeader(title = "Popular") }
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
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        KineticSectionHeader(title = "Releases")
                        Kinetic3dCarousel(
                            items = overview.popularReleases,
                            key = { _, a -> "krel:${a.spotifyId}:${a.name}" },
                        ) { _, alb, _ ->
                            Column(
                                modifier = Modifier
                                    .width(146.dp)
                                    .clickable {
                                        Haptics.click()
                                        navController.navigate(albumRoute(alb.name, name, alb.spotifyId))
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
                                Text(alb.year.ifBlank { alb.type }, color = Kinetic.Muted, fontFamily = Kinetic.Mono, fontSize = 10.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }

            if (overview.relatedArtists.isNotEmpty()) {
                item(key = "kartist:related") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        KineticSectionHeader(title = "Fans Also Like")
                        Kinetic3dCarousel(
                            items = overview.relatedArtists,
                            key = { _, r -> "krelA:${r.id}:${r.name}" },
                        ) { _, rel, _ ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(104.dp)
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
                                        .size(84.dp)
                                        .clip(CircleShape)
                                        .background(Kinetic.Surface),
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(rel.name, color = Kinetic.Ink, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ──────────────────────────────────────────────────────────────────────────
// 2. KINETIC ALBUM & PLAYLIST CONTEXT SCREEN (3D CD Jewel Case Hero + Clean Tracklist)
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
        failed -> Column(Modifier.fillMaxSize().background(Kinetic.Bg).statusBarsPadding()) {
            KineticTopBar(title = name, subtitle = "ALBUM", onBack = { navController.navigateUp() })
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                KineticPill(text = "Retry", selected = true, icon = Icons.Rounded.Refresh) { failed = false; attempt++ }
            }
        }
        else -> Box(Modifier.fillMaxSize().background(Kinetic.Bg), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Kinetic.Ink, strokeWidth = 1.5.dp, modifier = Modifier.size(24.dp))
        }
    }
}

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

    Box(Modifier.fillMaxSize().background(Kinetic.Bg)) {
        when (val res = pageState) {
            is Response.Loading -> {
                Column(Modifier.fillMaxSize().statusBarsPadding()) {
                    KineticTopBar(title = type.uppercase(), onBack = { navController.navigateUp() })
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Kinetic.Ink, strokeWidth = 1.5.dp, modifier = Modifier.size(24.dp))
                    }
                }
            }
            is Response.Error -> {
                Column(Modifier.fillMaxSize().statusBarsPadding()) {
                    KineticTopBar(title = type.uppercase(), onBack = { navController.navigateUp() })
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        KineticPill(text = "Retry", selected = true, icon = Icons.Rounded.Refresh) { vm.reload() }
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

                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(top = 6.dp, bottom = KINETIC_BOTTOM_CLEARANCE),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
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
                                        size = 38.dp,
                                        tint = if (vm.contextSaved.value) Kinetic.ElectricCrimson else Kinetic.Ink,
                                        onClick = {
                                            val next = !vm.contextSaved.value
                                            vm.contextSaved.value = next
                                            SongPlayer.setSaved(page.uri, next)
                                        },
                                    )
                                } else Spacer(Modifier.size(38.dp))
                            },
                        )
                    }

                    item(key = "kctx:hero") {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                        ) {
                            DiscJewelCase3d(
                                imageUrl = page.coverUri,
                                contentDescription = page.name,
                                showDiscSpindle = isAlbum,
                                modifier = Modifier
                                    .size(width = 232.dp, height = 210.dp)
                                    .offAxisDynamicShadow(
                                        zDp = SpatialZLayer.FOREGROUND_CARD.zDp,
                                        cornerRadius = 10.dp,
                                        depthMultiplier = 0.90f,
                                        shadowAlpha = 0.38f,
                                        enabled = KineticPref.parallax3d && pose.active,
                                    )
                                    .graphicsLayer {
                                        if (KineticPref.parallax3d && pose.active) {
                                            val strength = (pose.depthStrength * 0.90f).coerceIn(0.35f, 2.4f)
                                            val eyeZ = (ParallaxTuning.EYE_DISTANCE_NEUTRAL_DP / strength.coerceAtLeast(0.65f)) *
                                                pose.eyeDistanceNorm.coerceIn(0.52f, 1.54f)
                                            val zVal = SpatialZLayer.FOREGROUND_CARD.zDp.value * strength.coerceIn(0.65f, 1.75f)
                                            val denom = (eyeZ - zVal).coerceAtLeast(135f)
                                            val projRatio = -zVal / denom
                                            val closeness = (1f / pose.eyeDistanceNorm.coerceIn(0.65f, 1.40f))
                                            val effYaw = pose.headX + pose.headYaw * ParallaxTuning.YAW_TILT_BLEND
                                            val effPitch = pose.headY + pose.headPitch * ParallaxTuning.PITCH_TILT_BLEND
                                            translationX = (projRatio * pose.headX * ParallaxTuning.MAX_HEAD_TRAVEL_DP).dp.toPx()
                                            translationY = (projRatio * pose.headY * ParallaxTuning.MAX_HEAD_TRAVEL_DP * 0.85f).dp.toPx()
                                            rotationY = -8f - effYaw * 12.5f * closeness
                                            rotationX = 4f + effPitch * 10.5f * closeness
                                            rotationZ = (-pose.headRollDeg * ParallaxTuning.ROLL_HORIZON_WEIGHT * 0.85f).coerceIn(-8f, 8f)
                                            val s = (1f + (0.14f + (zVal / denom) * 0.85f) * pose.z * ParallaxTuning.Z_DISTANCE_ZOOM_GAIN)
                                                .coerceIn(0.88f, 1.20f)
                                            scaleX = s
                                            scaleY = s
                                            cameraDistance = (10.5f * pose.eyeDistanceNorm.coerceIn(0.64f, 1.42f)) * this.density
                                        }
                                        shadowElevation = 20.dp.toPx()
                                    },
                            )

                            Spacer(Modifier.height(16.dp))
                            KineticEntityLogo(logo = logoFile, name = page.name, verified = false)

                            val meta = listOfNotNull(
                                page.ownerName.takeIf { it.isNotBlank() },
                                page.metaLine.takeIf { it.isNotBlank() },
                            ).joinToString(" · ")
                            if (meta.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(meta, color = Kinetic.Muted, fontSize = 12.sp, textAlign = TextAlign.Center)
                            }

                            Spacer(Modifier.height(16.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                KineticPill(
                                    text = "Play",
                                    selected = true,
                                    icon = Icons.Rounded.PlayArrow,
                                    modifier = Modifier.weight(1f),
                                    onClick = { if (tracks.isNotEmpty()) playAt(0) },
                                )
                                KineticPill(
                                    text = "Shuffle",
                                    selected = false,
                                    icon = Icons.Rounded.Shuffle,
                                    modifier = Modifier.weight(1f),
                                    onClick = { if (tracks.isNotEmpty()) Graph.currentSongState.startShuffled(tracks) },
                                )
                                if (tracks.isNotEmpty()) {
                                    KineticIconButton(
                                        icon = Icons.Rounded.GraphicEq,
                                        contentDescription = "Send to Lobo Band",
                                        size = 36.dp,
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
// 3. KINETIC MONOCHROME STUDIO SETTINGS (Clean Dropdowns & Hairline Rows — Zero Neon!)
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
    val homeMode = KineticPref.homeMode
    val carouselMode = KineticPref.carouselMode

    Box(Modifier.fillMaxSize().background(Kinetic.Bg)) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = 6.dp, bottom = KINETIC_BOTTOM_CLEARANCE),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
        ) {
            item(key = "kset:top") {
                KineticTopBar(
                    title = "Settings",
                    subtitle = "LOBO",
                    onBack = { navController.navigateUp() },
                )
            }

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
                        KineticOption(Look.KINETIC, "Kinetic 3D", "3D Corridor, DISC™ Jewel Cases, Radar Arc & AWSMD Library"),
                        KineticOption(Look.IMMERSIVE, "Immersive", "Liquid Glass, RGB micro-dot optical wave & deep parallax"),
                        KineticOption(Look.CLASSIC, "Classic", "Clean dark minimal Spotify-style layout"),
                    ),
                    selectedValue = look,
                    onSelect = { expanded = null; LookPref.set(context, it) },
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }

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

            item(key = "kset:homemode") {
                KineticDropdownRow(
                    icon = Icons.Rounded.ViewCarousel,
                    title = "Home 3D Stage",
                    selectedLabel = homeMode.label,
                    expanded = expanded == "homemode",
                    onToggle = { expanded = if (expanded == "homemode") null else "homemode" },
                    options = listOf(
                        KineticOption(KineticHomeMode.FLOW, "Flow", "Fluid vertical feed + horizontal 3D shelves over corridor"),
                        KineticOption(KineticHomeMode.CORRIDOR, "Corridor", "Pure 1-point perspective 3D wireframe tunnel"),
                        KineticOption(KineticHomeMode.DISC, "Disc", "Full-screen horizontal 3D polycarbonate CD archive"),
                    ),
                    selectedValue = homeMode,
                    onSelect = { expanded = null; KineticPref.setHomeMode(context, it) },
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }

            item(key = "kset:carousel") {
                KineticDropdownRow(
                    icon = Icons.Rounded.Layers,
                    title = "Disc Layout",
                    selectedLabel = carouselMode.label,
                    expanded = expanded == "carousel",
                    onToggle = { expanded = if (expanded == "carousel") null else "carousel" },
                    options = listOf(
                        KineticOption(KineticCarouselMode.WAVE, "Wave", "Diagonal cascading 3D fan of clear CD jewel cases"),
                        KineticOption(KineticCarouselMode.SHELF, "Shelf", "Upright horizontal 3D shelf perspective"),
                    ),
                    selectedValue = carouselMode,
                    onSelect = { expanded = null; KineticPref.setCarouselMode(context, it) },
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }

            item(key = "kset:eyetrack") {
                val faceOn = SpatialParallaxPref.faceTracking
                val locked = SpatialParallaxPref.faceLocked
                KineticSettingRow(
                    icon = Icons.Rounded.Visibility,
                    title = "3D Eye & Face Tracker",
                    subtitle = if (locked) "Off-axis IPD + One-Euro filter locked — hollow window active"
                    else "Eye/IPD tracking + One-Euro & 120Hz spring smoothing",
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

            item(key = "kset:recenter") {
                val calibrated = SpatialParallaxPref.calibrated
                KineticSettingRow(
                    icon = Icons.Rounded.CropFree,
                    title = "Re-Center Neutral Pose",
                    subtitle = if (calibrated) "Calibrated to current posture (sitting or lying down)"
                    else "Hold steady briefly to auto-calibrate neutral center",
                    modifier = Modifier.padding(horizontal = 20.dp),
                    onClick = {
                        Haptics.click()
                        SpatialParallaxPref.recenter()
                        android.widget.Toast.makeText(context, "Re-centering neutral 3D head pose…", android.widget.Toast.LENGTH_SHORT).show()
                    },
                ) {
                    KineticPill(text = "Center", selected = false) {
                        Haptics.click()
                        SpatialParallaxPref.recenter()
                        android.widget.Toast.makeText(context, "Re-centering neutral 3D head pose…", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            }

            item(key = "kset:depth") {
                val strength = SpatialParallaxPref.depthStrength
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Hollow 3D Depth", color = Kinetic.Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text(
                            String.format(Locale.US, "%.1f×", strength),
                            color = Kinetic.Muted,
                            fontFamily = Kinetic.Mono,
                            fontSize = 11.sp,
                        )
                    }
                    Slider(
                        value = strength,
                        onValueChange = { SpatialParallaxPref.setDepthStrength(context, it) },
                        valueRange = 0.5f..2.4f,
                        colors = SliderDefaults.colors(
                            thumbColor = Kinetic.Ink,
                            activeTrackColor = Kinetic.Ink,
                            inactiveTrackColor = Kinetic.Hairline,
                        ),
                    )
                    HorizontalDivider(color = Kinetic.Hairline, thickness = 0.5.dp)
                }
            }

            item(key = "kset:wireframe") {
                KineticSettingRow(
                    icon = Icons.Rounded.GridOn,
                    title = "3D Wireframe Corridor",
                    subtitle = "1-point perspective tunnel reacting to scroll & eye tracking",
                    modifier = Modifier.padding(horizontal = 20.dp),
                ) {
                    KineticToggle(checked = KineticPref.corridorWireframe, onCheckedChange = { KineticPref.setCorridorWireframe(context, it) })
                }
            }

            item(key = "kset:landing") {
                KineticSettingRow(
                    icon = Icons.Rounded.CropFree,
                    title = "Viewfinder Landing Page",
                    subtitle = "Show pure-black Most Played mosaic & START once on cold launch",
                    modifier = Modifier.padding(horizontal = 20.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        KineticPill(text = "Preview", selected = false) {
                            KineticLandingController.replay()
                        }
                        KineticToggle(checked = KineticPref.landingOnLaunch, onCheckedChange = { KineticPref.setLandingOnLaunch(context, it) })
                    }
                }
            }

            item(key = "kset:parallax") {
                KineticSettingRow(
                    icon = Icons.Rounded.Layers,
                    title = "3D Spatial Parallax",
                    subtitle = "Tilt & eye-tracked depth across gallery, player, and dock",
                    modifier = Modifier.padding(horizontal = 20.dp),
                ) {
                    KineticToggle(checked = KineticPref.parallax3d, onCheckedChange = { KineticPref.setParallax3d(context, it) })
                }
            }

            item(key = "kset:logos") {
                KineticSettingRow(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "Official Artist & Album Logos",
                    subtitle = "Display official emblems on artist & album pages",
                    modifier = Modifier.padding(horizontal = 20.dp),
                ) {
                    KineticToggle(checked = EntityLogoPref.enabled, onCheckedChange = { EntityLogoPref.set(context, it) })
                }
            }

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
                    KineticPill(text = "Open", selected = false) { navController.navigate(Routes.Equalizer.route) }
                }
            }

            item(key = "kset:social") {
                KineticSettingRow(
                    icon = Icons.Rounded.Groups,
                    title = "Discord RPC & Scrobbling",
                    subtitle = socialIntegrationsSummary(),
                    modifier = Modifier.padding(horizontal = 20.dp),
                    onClick = { showSocialSheet = true },
                ) {
                    KineticPill(text = "Open", selected = false) { showSocialSheet = true }
                }
            }

            item(key = "kset:jam") {
                KineticSettingRow(
                    icon = Icons.Rounded.Groups,
                    title = "Lobo Jam",
                    subtitle = "Listen together live online or over local Wi-Fi",
                    modifier = Modifier.padding(horizontal = 20.dp),
                    onClick = { LoboJamManager.openSheet() },
                ) {
                    KineticPill(text = "Open", selected = false) { LoboJamManager.openSheet() }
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
                    KineticPill(text = "Open", selected = false) { navController.navigate(Routes.Band.route) }
                }
            }

            item(key = "kset:all") {
                KineticSettingRow(
                    icon = Icons.Rounded.Tune,
                    title = "All Settings",
                    subtitle = "Extensions, Lossless sources, Downloads, Language & Updates",
                    modifier = Modifier.padding(horizontal = 20.dp),
                    onClick = { showFullSettings = true },
                ) {
                    KineticPill(text = "Open", selected = true) { showFullSettings = true }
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
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { Haptics.click(); onToggle() }
                .padding(vertical = 14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f)) {
                Icon(icon, contentDescription = null, tint = Kinetic.Muted, modifier = Modifier.size(19.dp))
                Text(title, color = Kinetic.Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .border(Kinetic.BorderWidth, Kinetic.StrongBorder, RoundedCornerShape(50))
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            ) {
                Text(selectedLabel, color = Kinetic.Ink, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                Icon(Icons.Rounded.ExpandMore, contentDescription = null, tint = Kinetic.Muted, modifier = Modifier.size(15.dp).graphicsLayer { rotationZ = rot })
            }
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(Kinetic.morphSpring()) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(180)) + fadeOut(tween(140)),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 12.dp)) {
                options.forEach { opt ->
                    val sel = opt.value == selectedValue
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sel) Kinetic.PillActiveBg else Kinetic.Surface)
                            .border(Kinetic.BorderWidth, if (sel) Color.Transparent else Kinetic.Hairline, RoundedCornerShape(10.dp))
                            .clickable { Haptics.click(); onSelect(opt.value) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(opt.title, color = if (sel) Kinetic.PillActiveFg else Kinetic.Ink, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            if (opt.subtitle.isNotBlank()) {
                                Text(opt.subtitle, color = if (sel) Kinetic.PillActiveFg.copy(alpha = 0.72f) else Kinetic.Muted, fontSize = 11.sp)
                            }
                        }
                        if (sel) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = Kinetic.PillActiveFg, modifier = Modifier.size(17.dp))
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = Kinetic.Hairline, thickness = 0.5.dp)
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
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable { Haptics.click(); onClick() } else Modifier)
                .padding(vertical = 13.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(icon, contentDescription = null, tint = Kinetic.Muted, modifier = Modifier.size(19.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, color = Kinetic.Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(subtitle, color = Kinetic.Muted, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.width(10.dp))
            trailing()
        }
        HorizontalDivider(color = Kinetic.Hairline, thickness = 0.5.dp)
    }
}

@Composable
private fun KineticEntityLogo(logo: File?, name: String, verified: Boolean) {
    if (logo != null && logo.isFile) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF0A0A0D))
                .border(Kinetic.BorderWidth, Kinetic.Hairline, RoundedCornerShape(12.dp))
                .padding(horizontal = 18.dp, vertical = 10.dp),
        ) {
            PageArtworkTitle(
                logo = logo,
                name = name,
                alignment = Alignment.CenterHorizontally,
                maxLogoHeight = 56.dp,
                maxLogoWidth = 230.dp,
                subtitleColor = Color.White.copy(alpha = 0.75f),
                showNameCaption = true,
                fallback = {
                    Text(name, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
                },
            )
        }
    } else {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = name,
                color = Kinetic.Ink,
                fontSize = 26.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = (-0.6).sp,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (verified) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(18.dp).clip(CircleShape).background(Kinetic.PillActiveBg),
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = "Verified", tint = Kinetic.PillActiveFg, modifier = Modifier.size(12.dp))
                }
            }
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
