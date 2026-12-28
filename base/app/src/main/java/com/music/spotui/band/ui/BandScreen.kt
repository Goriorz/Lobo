package com.music.spotui.band.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Piano
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import app.lobo.band.BandMixPreset
import app.lobo.band.ClickSound
import app.lobo.band.IemRouting
import app.lobo.band.SeparationEngine
import app.lobo.band.StemType
import app.lobo.band.Subdivision
import app.lobo.band.TimeSignature
import app.myspoti.engine.R
import com.music.spotui.band.BandAiModelManager
import com.music.spotui.band.LoboBandManager
import com.music.spotui.di.Graph
import com.music.spotui.ui.immersive.Immersive
import com.music.spotui.ui.immersive.pages.ImmersivePage
import com.music.spotui.ui.immersive.shell.ImmersiveBarAction
import com.music.spotui.ui.immersive.shell.immersiveGlassSurface
import com.music.spotui.ui.navigation.Routes
import com.music.spotui.ui.theme.PageFill
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * **Classic Look** entry for the Band tab:
 * - Default **`BandSync`** mode embeds live **`https://band.keroyokan.com`** (always auto-updated)
 *   with direct Lobo song bridge + Classic top bar & bottom navigation insets.
 * - **`Offline`** mode opens Lobo's native offline Metronome, 4-Stem DSP/ONNX Separator, WAV Export & LAN Sync.
 */
@Composable
fun ClassicBandScreen(navController: NavController) {
    val tokens = rememberBandTokens(immersive = false)
    val ui by LoboBandManager.state.collectAsState()
    val listState = rememberLazyListState()
    var reloadToken by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val hasTrack = Graph.currentSongState.title.value.isNotBlank()

    LaunchedEffect(Unit) {
        com.music.spotui.ui.navigation.TabReselect.band.collect {
            if (ui.bandTabMode == LoboBandManager.BandTabMode.KEROYOKAN_WEB) {
                reloadToken++
            } else {
                runCatching { listState.animateScrollToItem(0) }
            }
        }
    }

    BandScreenHost(
        tokens = tokens,
        onOpenLoboSearch = { navController.navigate(Routes.Search.route) { launchSingleTop = true } },
    ) { openSync, openPicker, openExport, browseAudio, importStem, importOnnx ->
        if (ui.bandTabMode == LoboBandManager.BandTabMode.KEROYOKAN_WEB) {
            Column(
                Modifier
                    .fillMaxSize()
                    .background(PageFill)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(bottom = if (hasTrack) 128.dp else 62.dp),
            ) {
                BandTopModeBar(
                    tokens = tokens,
                    ui = ui,
                    onBack = { navController.popBackStack() },
                    onPickSong = openPicker,
                    onReload = { reloadToken++ },
                )
                BandLiveBridgeBanner(tokens = tokens, ui = ui, onRefreshWeb = { reloadToken++ })
                KeroyokanBandWebView(
                    tokens = tokens,
                    reloadToken = reloadToken,
                    libraryVersion = ui.keroyokanLibraryVersion,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            }
        } else {
            Box(Modifier.fillMaxSize().background(PageFill)) {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(top = 10.dp, bottom = 148.dp, start = 16.dp, end = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
                ) {
                    item(key = "band:mode") {
                        BandTopModeBar(
                            tokens = tokens,
                            ui = ui,
                            onBack = { navController.popBackStack() },
                            onPickSong = openPicker,
                            onReload = { reloadToken++ },
                            compactInset = false,
                        )
                    }
                    bandScreenSections(
                        tokens = tokens,
                        horizontalPad = 0.dp,
                        openSync = openSync,
                        openPicker = openPicker,
                        openExport = openExport,
                        browseAudio = browseAudio,
                        importStem = importStem,
                        importOnnx = importOnnx,
                    )
                }
            }
        }
    }
}

/**
 * **Immersive Look** entry for the Band Studio:
 * - Default **`BandSync`** mode wraps live **`https://band.keroyokan.com`** with a frosted/Liquid Glass
 *   top bar (`immersiveGlassSurface`, [Immersive.Accent], [ImmersiveSans]) and clean clearance above
 *   the floating `ImmersiveBottomChrome`.
 * - **`Offline`** mode uses native [ImmersivePage] with collapsing large title and glass top bar.
 */
@Composable
fun ImmersiveBandScreen(navController: NavController) {
    val tokens = rememberBandTokens(immersive = true)
    val ui by LoboBandManager.state.collectAsState()
    val listState = rememberLazyListState()
    var reloadToken by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val hasTrack = Graph.currentSongState.title.value.isNotBlank()

    LaunchedEffect(Unit) {
        com.music.spotui.ui.navigation.TabReselect.band.collect {
            if (ui.bandTabMode == LoboBandManager.BandTabMode.KEROYOKAN_WEB) {
                reloadToken++
            } else {
                runCatching { listState.animateScrollToItem(0) }
            }
        }
    }

    BandScreenHost(
        tokens = tokens,
        onOpenLoboSearch = { navController.navigate(Routes.Search.route) { launchSingleTop = true } },
    ) { openSync, openPicker, openExport, browseAudio, importStem, importOnnx ->
        if (ui.bandTabMode == LoboBandManager.BandTabMode.KEROYOKAN_WEB) {
            Column(
                Modifier
                    .fillMaxSize()
                    .background(Immersive.PageFill)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(bottom = if (hasTrack) 152.dp else 90.dp),
            ) {
                BandTopModeBar(
                    tokens = tokens,
                    ui = ui,
                    onBack = { navController.popBackStack() },
                    onPickSong = openPicker,
                    onReload = { reloadToken++ },
                )
                BandLiveBridgeBanner(tokens = tokens, ui = ui, onRefreshWeb = { reloadToken++ })
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .border(0.75.dp, Immersive.Separator, RoundedCornerShape(18.dp)),
                ) {
                    KeroyokanBandWebView(
                        tokens = tokens,
                        reloadToken = reloadToken,
                        libraryVersion = ui.keroyokanLibraryVersion,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        } else {
            ImmersivePage(
                title = stringResource(R.string.band_tab_title),
                subtitle = stringResource(R.string.band_subtitle),
                onBack = { navController.popBackStack() },
                listState = listState,
                verticalArrangement = Arrangement.spacedBy(14.dp),
                actions = {
                    ImmersiveBarAction(
                        icon = Icons.Rounded.Groups,
                        contentDescription = stringResource(R.string.band_section_sync),
                        onClick = openSync,
                    )
                },
            ) {
                item(key = "band:mode") {
                    BandTopModeBar(
                        tokens = tokens,
                        ui = ui,
                        onBack = null,
                        onPickSong = openPicker,
                        onReload = { reloadToken++ },
                        modifier = Modifier.padding(horizontal = Immersive.Gutter),
                        compactInset = false,
                    )
                }
                bandScreenSections(
                    tokens = tokens,
                    horizontalPad = Immersive.Gutter,
                    openSync = openSync,
                    openPicker = openPicker,
                    openExport = openExport,
                    browseAudio = browseAudio,
                    importStem = importStem,
                    importOnnx = importOnnx,
                )
            }
        }
    }
}

/**
 * **Kinetic 3D Look** entry for the Band Studio:
 * Wraps live **`https://band.keroyokan.com`** and Offline Studio inside Lobo Kinetic 3D's
 * Dark Obsidian / Studio Light architectural chrome with crisp 1px wireframe borders.
 */
@Composable
fun KineticBandScreen(navController: NavController) {
    val tokens = rememberBandTokens(immersive = false, kinetic = true)
    val ui by LoboBandManager.state.collectAsState()
    val listState = rememberLazyListState()
    var reloadToken by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val hasTrack = Graph.currentSongState.title.value.isNotBlank()

    LaunchedEffect(Unit) {
        com.music.spotui.ui.navigation.TabReselect.band.collect {
            if (ui.bandTabMode == LoboBandManager.BandTabMode.KEROYOKAN_WEB) {
                reloadToken++
            } else {
                runCatching { listState.animateScrollToItem(0) }
            }
        }
    }

    BandScreenHost(
        tokens = tokens,
        onOpenLoboSearch = { navController.navigate(Routes.Search.route) { launchSingleTop = true } },
    ) { openSync, openPicker, openExport, browseAudio, importStem, importOnnx ->
        if (ui.bandTabMode == LoboBandManager.BandTabMode.KEROYOKAN_WEB) {
            Column(
                Modifier
                    .fillMaxSize()
                    .background(com.music.spotui.ui.kinetic.Kinetic.Bg)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(bottom = if (hasTrack) 156.dp else 94.dp),
            ) {
                BandTopModeBar(
                    tokens = tokens,
                    ui = ui,
                    onBack = { navController.popBackStack() },
                    onPickSong = openPicker,
                    onReload = { reloadToken++ },
                )
                BandLiveBridgeBanner(tokens = tokens, ui = ui, onRefreshWeb = { reloadToken++ })
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .border(1.dp, com.music.spotui.ui.kinetic.Kinetic.StrongBorder, RoundedCornerShape(18.dp)),
                ) {
                    KeroyokanBandWebView(
                        tokens = tokens,
                        reloadToken = reloadToken,
                        libraryVersion = ui.keroyokanLibraryVersion,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        } else {
            Box(Modifier.fillMaxSize().background(com.music.spotui.ui.kinetic.Kinetic.Bg)) {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(top = 10.dp, bottom = 164.dp, start = 16.dp, end = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
                ) {
                    item(key = "band:kinetic:mode") {
                        BandTopModeBar(
                            tokens = tokens,
                            ui = ui,
                            onBack = { navController.popBackStack() },
                            onPickSong = openPicker,
                            onReload = { reloadToken++ },
                            compactInset = false,
                        )
                    }
                    bandScreenSections(
                        tokens = tokens,
                        horizontalPad = 0.dp,
                        openSync = openSync,
                        openPicker = openPicker,
                        openExport = openExport,
                        browseAudio = browseAudio,
                        importStem = importStem,
                        importOnnx = importOnnx,
                    )
                }
            }
        }
    }
}

@Composable
private fun BandTopModeBar(
    tokens: BandVisualTokens,
    ui: LoboBandManager.UiState,
    onBack: (() -> Unit)? = null,
    onPickSong: () -> Unit,
    onReload: () -> Unit,
    modifier: Modifier = Modifier,
    compactInset: Boolean = true,
) {
    val barShape = RoundedCornerShape(50)
    val barMod = if (tokens.immersive) {
        modifier
            .fillMaxWidth()
            .then(if (compactInset) Modifier.padding(horizontal = 12.dp, vertical = 8.dp) else Modifier)
            .immersiveGlassSurface(barShape)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    } else {
        modifier
            .fillMaxWidth()
            .then(if (compactInset) Modifier.padding(horizontal = 12.dp, vertical = 8.dp) else Modifier)
            .clip(barShape)
            .background(tokens.cardBg)
            .border(0.75.dp, tokens.border, barShape)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    }

    Row(
        modifier = barMod,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (onBack != null) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(tokens.subCardBg)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.accessibility_navigate_back),
                    tint = tokens.text,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        // Segmented switch: Live BandSync (band.keroyokan.com) | Offline Studio
        Row(
            Modifier
                .weight(1f)
                .clip(RoundedCornerShape(50))
                .background(tokens.subCardBg)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val isWeb = ui.bandTabMode == LoboBandManager.BandTabMode.KEROYOKAN_WEB
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(50))
                    .background(if (isWeb) tokens.accent else Color.Transparent)
                    .clickable { LoboBandManager.setBandTabMode(LoboBandManager.BandTabMode.KEROYOKAN_WEB) }
                    .padding(vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(R.string.band_mode_web),
                    color = if (isWeb) tokens.onAccent else tokens.text,
                    fontFamily = tokens.fontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(50))
                    .background(if (!isWeb) tokens.accent else Color.Transparent)
                    .clickable { LoboBandManager.setBandTabMode(LoboBandManager.BandTabMode.OFFLINE_STUDIO) }
                    .padding(vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(R.string.band_mode_offline),
                    color = if (!isWeb) tokens.onAccent else tokens.text,
                    fontFamily = tokens.fontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        }

        // Quick "+ Lagu" button to pick/search songs from Lobo into BS-01 BANDSYNC or Offline
        Box(
            Modifier
                .clip(RoundedCornerShape(50))
                .background(tokens.accent.copy(alpha = 0.2f))
                .clickable(onClick = onPickSong)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                stringResource(R.string.band_add_song_short),
                color = tokens.accent,
                fontFamily = tokens.fontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
            )
        }

        if (ui.bandTabMode == LoboBandManager.BandTabMode.KEROYOKAN_WEB) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(tokens.subCardBg)
                    .clickable(onClick = onReload),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Refresh,
                    contentDescription = stringResource(R.string.band_reload_web),
                    tint = tokens.text,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun BandLiveBridgeBanner(
    tokens: BandVisualTokens,
    ui: LoboBandManager.UiState,
    onRefreshWeb: () -> Unit,
) {
    if (ui.isProcessing) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(tokens.cardBg)
                .border(0.75.dp, tokens.border, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    ui.statusBanner ?: "Processing…",
                    color = tokens.text,
                    fontFamily = tokens.fontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text("${(ui.progress * 100).toInt()}%", color = tokens.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.band_cancel),
                    color = Color(0xFFFF8A80),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { LoboBandManager.cancelCurrentWork() },
                )
            }
            LinearProgressIndicator(
                progress = { ui.progress.coerceIn(0f, 1f) },
                color = tokens.accent,
                trackColor = tokens.subCardBg,
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)),
            )
        }
    } else if (ui.errorMessage != null) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFFFF453A).copy(alpha = 0.16f))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                ui.errorMessage,
                color = Color(0xFFFF8A80),
                fontFamily = tokens.fontFamily,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { LoboBandManager.clearError() }, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Rounded.Close, null, tint = Color(0xFFFF8A80), modifier = Modifier.size(16.dp))
            }
        }
    } else if (ui.lastReadyKeroyokanSongTitle != null) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(tokens.accent.copy(alpha = 0.16f))
                .border(0.75.dp, tokens.accent.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                .clickable {
                    onRefreshWeb()
                    LoboBandManager.dismissReadyNotice()
                }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.band_ready_in_tracks, ui.lastReadyKeroyokanSongTitle),
                color = tokens.text,
                fontFamily = tokens.fontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { LoboBandManager.dismissReadyNotice() }, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Rounded.Close, null, tint = tokens.muted, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun BandScreenHost(
    tokens: BandVisualTokens,
    onOpenLoboSearch: () -> Unit,
    content: @Composable (
        openSync: () -> Unit,
        openPicker: () -> Unit,
        openExport: () -> Unit,
        browseAudio: () -> Unit,
        importStem: (StemType) -> Unit,
        importOnnx: () -> Unit,
    ) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showSyncSheet by remember { mutableStateOf(false) }
    var showPickerSheet by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }
    var pendingStemImport by remember { mutableStateOf<StemType?>(null) }

    LaunchedEffect(Unit) {
        BandAiModelManager.refresh(context)
    }

    val audioFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            LoboBandManager.importAudioUri(title = "", artist = "", uri = uri)
        }
    }
    val customStemLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val slot = pendingStemImport
        pendingStemImport = null
        if (uri != null && slot != null) {
            LoboBandManager.importCustomStem(slot, uri)
        }
    }
    val onnxFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch { BandAiModelManager.importLocalModel(context, uri) }
        }
    }

    content(
        { showSyncSheet = true },
        { showPickerSheet = true },
        { showExportSheet = true },
        { audioFileLauncher.launch(arrayOf("audio/*")) },
        { stem ->
            pendingStemImport = stem
            customStemLauncher.launch(arrayOf("audio/*"))
        },
        { onnxFileLauncher.launch(arrayOf("*/*")) },
    )

    if (showPickerSheet) {
        BandSongPickerSheet(
            tokens = tokens,
            onBrowseDevice = { audioFileLauncher.launch(arrayOf("audio/*")) },
            onOpenLoboSearch = onOpenLoboSearch,
            onDismiss = { showPickerSheet = false },
        )
    }
    if (showSyncSheet) {
        BandSyncRoomSheet(
            tokens = tokens,
            onDismiss = { showSyncSheet = false },
        )
    }
    if (showExportSheet) {
        BandExportSheet(
            tokens = tokens,
            onDismiss = { showExportSheet = false },
        )
    }
}

private fun LazyListScope.bandScreenSections(
    tokens: BandVisualTokens,
    horizontalPad: androidx.compose.ui.unit.Dp,
    openSync: () -> Unit,
    openPicker: () -> Unit,
    openExport: () -> Unit,
    browseAudio: () -> Unit,
    importStem: (StemType) -> Unit,
    importOnnx: () -> Unit,
) {
    item(key = "band:sync") {
        BandSyncStatusCard(tokens = tokens, modifier = Modifier.padding(horizontal = horizontalPad), onOpenSync = openSync)
    }
    item(key = "band:metronome") {
        BandMetronomeCard(tokens = tokens, modifier = Modifier.padding(horizontal = horizontalPad))
    }
    item(key = "band:track") {
        BandTrackCard(
            tokens = tokens,
            modifier = Modifier.padding(horizontal = horizontalPad),
            onPickFromLobo = openPicker,
            onBrowseFile = browseAudio,
            onOpenExport = openExport,
        )
    }
    item(key = "band:mixer") {
        BandMixerCard(
            tokens = tokens,
            modifier = Modifier.padding(horizontal = horizontalPad),
            onImportStem = importStem,
        )
    }
    item(key = "band:engine") {
        BandAiEngineCard(
            tokens = tokens,
            modifier = Modifier.padding(horizontal = horizontalPad),
            onImportOnnx = importOnnx,
        )
    }
}

@Composable
private fun BandCard(
    tokens: BandVisualTokens,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(tokens.cardRadius))
            .background(tokens.cardBg)
            .border(0.75.dp, tokens.border, RoundedCornerShape(tokens.cardRadius))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

@Composable
private fun BandSyncStatusCard(
    tokens: BandVisualTokens,
    modifier: Modifier = Modifier,
    onOpenSync: () -> Unit,
) {
    val ui by LoboBandManager.state.collectAsState()
    BandCard(tokens = tokens, modifier = modifier) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(
                    Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(if (ui.isInBandRoom) tokens.accent else tokens.muted.copy(alpha = 0.45f)),
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        when {
                            ui.isBandHost && ui.syncRoom != null -> stringResource(
                                R.string.band_sync_hosting_badge,
                                ui.syncRoom!!.roomCode,
                                ui.syncRoom!!.members.size,
                            )
                            ui.isInBandRoom && ui.syncRoom != null -> stringResource(
                                R.string.band_sync_connected_badge,
                                ui.syncRoom!!.roomName,
                                ui.syncRttMs,
                            )
                            else -> stringResource(R.string.band_section_sync)
                        },
                        color = tokens.text,
                        fontFamily = tokens.fontFamily,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        if (ui.isInBandRoom && !ui.isBandHost) stringResource(R.string.band_sync_leader_only)
                        else if (ui.isBandHost && ui.syncRoom != null) {
                            ui.syncRoom!!.members.joinToString(" · ") { "${it.name} (${it.roleLabel})" }
                        } else {
                            stringResource(R.string.band_sync_idle_desc)
                        },
                        color = tokens.muted,
                        fontFamily = tokens.fontFamily,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (ui.isInBandRoom) tokens.subCardBg else tokens.accent)
                    .clickable(onClick = onOpenSync)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text(
                    if (ui.isInBandRoom) "Room" else stringResource(R.string.band_sync_open),
                    color = if (ui.isInBandRoom) tokens.text else Color.Black,
                    fontFamily = tokens.fontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun BandMetronomeCard(
    tokens: BandVisualTokens,
    modifier: Modifier = Modifier,
) {
    val ui by LoboBandManager.state.collectAsState()
    val beat = ui.beat
    val canControl = ui.canControlTransport

    BandCard(tokens = tokens, modifier = modifier) {
        // Header + Bar/Beat status badge
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.band_section_metronome).uppercase(),
                color = tokens.muted,
                fontFamily = tokens.fontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
            )
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (beat.isCountIn) Color(0xFFFF9F0A).copy(alpha = 0.25f)
                        else if (beat.isPlaying) tokens.accent.copy(alpha = 0.2f)
                        else tokens.subCardBg,
                    )
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    if (beat.isCountIn) stringResource(R.string.band_count_in_badge, beat.countInRemaining)
                    else stringResource(R.string.band_bar_beat, beat.barNumber, beat.beatInBar),
                    color = if (beat.isCountIn) Color(0xFFFFB340) else if (beat.isPlaying) tokens.accent else tokens.muted,
                    fontFamily = tokens.fontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        // Animated Visual Beat LEDs (1..numerator)
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val beats = ui.timeSignature.numerator
            for (b in 1..beats) {
                val active = beat.isPlaying && beat.beatInBar == b
                val isFirst = b == 1 && ui.accentBeatOne
                val targetColor = when {
                    active && beat.isCountIn -> Color(0xFFFF9F0A)
                    active && isFirst -> tokens.accent
                    active -> Color.White
                    else -> tokens.subCardBg
                }
                val animatedColor by animateColorAsState(targetColor, tween(90), label = "beatLedColor")
                val scale by animateFloatAsState(if (active) 1.18f else 1f, tween(90), label = "beatLedScale")
                Box(
                    Modifier
                        .size(if (beats > 5) 30.dp else 38.dp)
                        .graphicsLayer { scaleX = scale; scaleY = scale }
                        .clip(CircleShape)
                        .background(animatedColor)
                        .border(
                            width = if (isFirst) 1.5.dp else 1.dp,
                            color = if (isFirst) tokens.accent.copy(alpha = 0.7f) else tokens.border,
                            shape = CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "$b",
                        color = if (active) Color.Black else tokens.muted,
                        fontFamily = tokens.fontFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
            }
        }

        // Giant BPM readout + -5 / -1 / +1 / +5 + TAP button
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StepBpmButton("-5", enabled = canControl, tokens = tokens) { LoboBandManager.setBpm(ui.bpm - 5.0) }
                StepBpmButton("-1", enabled = canControl, tokens = tokens) { LoboBandManager.setBpm(ui.bpm - 1.0) }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    String.format(Locale.US, "%.1f", ui.bpm),
                    color = tokens.text,
                    fontFamily = tokens.fontFamily,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                Text(
                    stringResource(R.string.band_bpm_unit),
                    color = tokens.muted,
                    fontFamily = tokens.fontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.2.sp,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StepBpmButton("+1", enabled = canControl, tokens = tokens) { LoboBandManager.setBpm(ui.bpm + 1.0) }
                StepBpmButton("+5", enabled = canControl, tokens = tokens) { LoboBandManager.setBpm(ui.bpm + 5.0) }
            }
        }

        // Transport Controls Row: Play/Pause, Count-In Restart, Stop, Tap Tempo
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                enabled = canControl && !ui.isProcessing,
                onClick = { LoboBandManager.togglePlayPause() },
                colors = ButtonDefaults.buttonColors(
                    containerColor = tokens.accent,
                    disabledContainerColor = tokens.subCardBg,
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1.4f).height(48.dp),
            ) {
                Icon(
                    if (beat.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    null,
                    tint = Color.Black,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    stringResource(if (beat.isPlaying) R.string.band_pause else R.string.band_play),
                    color = Color.Black,
                    fontFamily = tokens.fontFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            SmallTransportButton(
                icon = Icons.Rounded.Replay,
                label = stringResource(R.string.band_restart),
                enabled = canControl && !ui.isProcessing,
                tokens = tokens,
                onClick = { LoboBandManager.restartFromBeginning() },
            )
            SmallTransportButton(
                icon = Icons.Rounded.Stop,
                label = stringResource(R.string.band_stop),
                enabled = canControl && beat.isPlaying,
                tokens = tokens,
                onClick = { LoboBandManager.stopPlayback(resetToZero = true) },
            )
            SmallTransportButton(
                icon = Icons.Rounded.TouchApp,
                label = stringResource(R.string.band_tap_tempo),
                enabled = canControl,
                tokens = tokens,
                onClick = { LoboBandManager.tapTempo() },
            )
        }

        // Time Signature selector
        ChipRowSection(label = stringResource(R.string.band_time_sig), tokens = tokens) {
            TimeSignature.entries.forEach { ts ->
                SelectChip(
                    label = ts.label,
                    selected = ui.timeSignature == ts,
                    enabled = canControl,
                    tokens = tokens,
                    onClick = { LoboBandManager.setTimeSignature(ts) },
                )
            }
        }

        // Subdivision selector
        ChipRowSection(label = stringResource(R.string.band_subdivision), tokens = tokens) {
            Subdivision.entries.forEach { sub ->
                SelectChip(
                    label = sub.label,
                    selected = ui.subdivision == sub,
                    enabled = canControl,
                    tokens = tokens,
                    onClick = { LoboBandManager.setSubdivision(sub) },
                )
            }
        }

        // Count-In selector
        ChipRowSection(label = stringResource(R.string.band_count_in), tokens = tokens) {
            listOf(
                0 to stringResource(R.string.band_count_in_off),
                1 to stringResource(R.string.band_count_in_1),
                2 to stringResource(R.string.band_count_in_2),
            ).forEach { (bars, label) ->
                SelectChip(
                    label = label,
                    selected = ui.countInBars == bars,
                    enabled = canControl,
                    tokens = tokens,
                    onClick = { LoboBandManager.setCountInBars(bars) },
                )
            }
        }

        // Click Sound selector (personal per device)
        ChipRowSection(label = stringResource(R.string.band_click_sound), tokens = tokens) {
            listOf(
                ClickSound.WOODBLOCK to stringResource(R.string.band_sound_woodblock),
                ClickSound.DIGITAL to stringResource(R.string.band_sound_digital),
                ClickSound.HIHAT to stringResource(R.string.band_sound_hihat),
                ClickSound.RIMSHOT to stringResource(R.string.band_sound_rimshot),
            ).forEach { (sound, label) ->
                SelectChip(
                    label = label,
                    selected = ui.clickSound == sound,
                    enabled = true,
                    tokens = tokens,
                    onClick = { LoboBandManager.setClickSound(sound) },
                )
            }
        }

        // Accent beat 1 switch
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.band_accent_beat_one),
                color = tokens.text,
                fontFamily = tokens.fontFamily,
                fontSize = 14.sp,
            )
            Switch(
                checked = ui.accentBeatOne,
                onCheckedChange = { LoboBandManager.setAccentBeatOne(it) },
                colors = SwitchDefaults.colors(checkedTrackColor = tokens.accent, checkedThumbColor = Color.Black),
            )
        }
    }
}

@Composable
private fun BandTrackCard(
    tokens: BandVisualTokens,
    modifier: Modifier = Modifier,
    onPickFromLobo: () -> Unit,
    onBrowseFile: () -> Unit,
    onOpenExport: () -> Unit,
) {
    val ui by LoboBandManager.state.collectAsState()
    BandCard(tokens = tokens, modifier = modifier) {
        Text(
            stringResource(R.string.band_section_track).uppercase(),
            color = tokens.muted,
            fontFamily = tokens.fontFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
        )

        if (ui.errorMessage != null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFFFF453A).copy(alpha = 0.16f))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    ui.errorMessage!!,
                    color = Color(0xFFFF8A80),
                    fontFamily = tokens.fontFamily,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { LoboBandManager.clearError() }, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Rounded.Close, null, tint = Color(0xFFFF8A80), modifier = Modifier.size(16.dp))
                }
            }
        }

        if (ui.isProcessing) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(tokens.subCardBg)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        ui.statusBanner ?: "Processing…",
                        color = tokens.text,
                        fontFamily = tokens.fontFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "${(ui.progress * 100).toInt()}%",
                        color = tokens.accent,
                        fontFamily = tokens.fontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                LinearProgressIndicator(
                    progress = { ui.progress.coerceIn(0f, 1f) },
                    color = tokens.accent,
                    trackColor = tokens.border,
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                )
                OutlinedButton(
                    onClick = { LoboBandManager.cancelCurrentWork() },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Text(stringResource(R.string.band_cancel), color = tokens.text, fontSize = 12.sp)
                }
            }
        }

        val song = ui.loadedSong
        if (song == null) {
            Text(
                stringResource(R.string.band_no_track_title),
                color = tokens.text,
                fontFamily = tokens.fontFamily,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                stringResource(R.string.band_no_track_hint),
                color = tokens.muted,
                fontFamily = tokens.fontFamily,
                fontSize = 13.sp,
                lineHeight = 18.sp,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onPickFromLobo,
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.accent),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.LibraryMusic, null, tint = Color.Black, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.band_pick_from_lobo), color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                OutlinedButton(
                    onClick = onBrowseFile,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.FolderOpen, null, tint = tokens.accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.band_browse_audio), color = tokens.text, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
            }
        } else {
            // Song title, metadata badges, seek bar & action row
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(tokens.accent.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.MusicNote, null, tint = tokens.accent, modifier = Modifier.size(24.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        song.title,
                        color = tokens.text,
                        fontFamily = tokens.fontFamily,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val meta = buildList {
                        if (song.artist.isNotBlank()) add(song.artist)
                        if (song.musicalKey.isNotBlank()) add(song.musicalKey)
                        add(if (song.engineUsed == SeparationEngine.AI_ONNX) "AI HTDemucs" else "Fast DSP")
                    }.joinToString(" · ")
                    Text(
                        meta,
                        color = tokens.muted,
                        fontFamily = tokens.fontFamily,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = { LoboBandManager.clearLoadedSong() }) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.band_clear_track), tint = tokens.muted)
                }
            }

            // Interactive Seek Slider
            if (song.durationMs > 0L) {
                val posMs = ui.beat.positionMs.coerceIn(0L, song.durationMs)
                Column {
                    Slider(
                        value = posMs.toFloat(),
                        onValueChange = { LoboBandManager.seekToMs(it.toLong()) },
                        valueRange = 0f..song.durationMs.toFloat(),
                        enabled = ui.canControlTransport,
                        colors = SliderDefaults.colors(
                            thumbColor = tokens.accent,
                            activeTrackColor = tokens.accent,
                            inactiveTrackColor = tokens.subCardBg,
                        ),
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(formatTime(posMs), color = tokens.muted, fontFamily = tokens.fontFamily, fontSize = 11.sp)
                        Text(formatTime(song.durationMs), color = tokens.muted, fontFamily = tokens.fontFamily, fontSize = 11.sp)
                    }
                }
            }

            // Lock to AI Beat Grid + Offset adjustment
            if (song.hasBeatGrid) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.band_follow_grid),
                        color = tokens.text,
                        fontFamily = tokens.fontFamily,
                        fontSize = 13.sp,
                    )
                    Switch(
                        checked = ui.followBeatGrid,
                        onCheckedChange = { LoboBandManager.setFollowBeatGrid(it) },
                        colors = SwitchDefaults.colors(checkedTrackColor = tokens.accent, checkedThumbColor = Color.Black),
                    )
                }
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.band_beat_offset, ui.beatOffsetMs),
                    color = tokens.muted,
                    fontFamily = tokens.fontFamily,
                    fontSize = 12.sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StepBpmButton("-10", enabled = ui.canControlTransport, tokens = tokens) {
                        LoboBandManager.setBeatOffsetMs(ui.beatOffsetMs - 10L)
                    }
                    StepBpmButton("0", enabled = ui.canControlTransport, tokens = tokens) {
                        LoboBandManager.setBeatOffsetMs(0L)
                    }
                    StepBpmButton("+10", enabled = ui.canControlTransport, tokens = tokens) {
                        LoboBandManager.setBeatOffsetMs(ui.beatOffsetMs + 10L)
                    }
                }
            }

            // Quick actions: Pick another, Browse, Export WAV
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(onClick = onPickFromLobo, shape = RoundedCornerShape(50)) {
                    Icon(Icons.Rounded.LibraryMusic, null, tint = tokens.accent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.band_pick_from_lobo), color = tokens.text, fontSize = 12.sp)
                }
                OutlinedButton(onClick = onBrowseFile, shape = RoundedCornerShape(50)) {
                    Icon(Icons.Rounded.FolderOpen, null, tint = tokens.accent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.band_browse_audio), color = tokens.text, fontSize = 12.sp)
                }
                Button(
                    onClick = onOpenExport,
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.accent),
                    shape = RoundedCornerShape(50),
                ) {
                    Icon(Icons.Rounded.SaveAlt, null, tint = Color.Black, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.band_export_audio), color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun BandMixerCard(
    tokens: BandVisualTokens,
    modifier: Modifier = Modifier,
    onImportStem: (StemType) -> Unit,
) {
    val ui by LoboBandManager.state.collectAsState()
    val mix = ui.mix

    BandCard(tokens = tokens, modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                stringResource(R.string.band_section_mixer).uppercase(),
                color = tokens.muted,
                fontFamily = tokens.fontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
            )
            Text(
                stringResource(R.string.band_mixer_note),
                color = tokens.muted,
                fontFamily = tokens.fontFamily,
                fontSize = 12.sp,
            )
        }

        // Quick 1-tap Presets
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(
                BandMixPreset.FULL_BAND to stringResource(R.string.band_preset_full),
                BandMixPreset.NO_DRUMS to stringResource(R.string.band_preset_no_drums),
                BandMixPreset.NO_VOCALS to stringResource(R.string.band_preset_no_vocals),
                BandMixPreset.NO_BASS to stringResource(R.string.band_preset_no_bass),
                BandMixPreset.NO_INSTRUMENTS to stringResource(R.string.band_preset_no_other),
                BandMixPreset.CLICK_AND_DRUMS to stringResource(R.string.band_preset_click_drums),
            ).forEach { (preset, label) ->
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(tokens.subCardBg)
                        .clickable { LoboBandManager.applyMixPreset(preset) }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Text(label, color = tokens.text, fontFamily = tokens.fontFamily, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Click channel
        MixerChannelRow(
            icon = Icons.Rounded.GraphicEq,
            label = stringResource(R.string.band_stem_click),
            value = mix.click,
            muted = mix.clickMuted,
            soloed = false,
            showSolo = false,
            showImport = false,
            tokens = tokens,
            onValueChange = { LoboBandManager.setClickGain(it) },
            onToggleMute = { LoboBandManager.toggleClickMute() },
            onToggleSolo = {},
            onImportFile = {},
        )

        // 4 Stem channels: Drums, Vocals, Bass, Other/Instruments
        val stemSpecs = listOf(
            Triple(StemType.DRUMS, Icons.Rounded.Speaker, R.string.band_stem_drums),
            Triple(StemType.VOCALS, Icons.Rounded.Mic, R.string.band_stem_vocals),
            Triple(StemType.BASS, Icons.Rounded.GraphicEq, R.string.band_stem_bass),
            Triple(StemType.OTHER, Icons.Rounded.Piano, R.string.band_stem_other),
        )
        stemSpecs.forEach { (stem, icon, labelRes) ->
            MixerChannelRow(
                icon = icon,
                label = stringResource(labelRes),
                value = mix.rawGain(stem),
                muted = stem in mix.mutedStems,
                soloed = mix.soloStem == stem,
                showSolo = true,
                showImport = true,
                tokens = tokens,
                onValueChange = { LoboBandManager.setStemGain(stem, it) },
                onToggleMute = { LoboBandManager.toggleStemMute(stem) },
                onToggleSolo = { LoboBandManager.toggleStemSolo(stem) },
                onImportFile = { onImportStem(stem) },
            )
        }

        // IEM Output Routing (Stereo vs Click Left / Music Right)
        ChipRowSection(label = stringResource(R.string.band_iem_routing), tokens = tokens) {
            listOf(
                IemRouting.STEREO to stringResource(R.string.band_iem_stereo),
                IemRouting.CLICK_LEFT_MUSIC_RIGHT to stringResource(R.string.band_iem_click_left),
                IemRouting.CLICK_RIGHT_MUSIC_LEFT to stringResource(R.string.band_iem_click_right),
            ).forEach { (routing, label) ->
                SelectChip(
                    label = label,
                    selected = mix.iemRouting == routing,
                    enabled = true,
                    tokens = tokens,
                    onClick = { LoboBandManager.setIemRouting(routing) },
                )
            }
        }
    }
}

@Composable
private fun MixerChannelRow(
    icon: ImageVector,
    label: String,
    value: Float,
    muted: Boolean,
    soloed: Boolean,
    showSolo: Boolean,
    showImport: Boolean,
    tokens: BandVisualTokens,
    onValueChange: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onToggleSolo: () -> Unit,
    onImportFile: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(tokens.subCardBg)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(icon, null, tint = if (muted) tokens.muted else tokens.accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    label,
                    color = if (muted) tokens.muted else tokens.text,
                    fontFamily = tokens.fontFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "${(value * 100).toInt()}%",
                    color = tokens.muted,
                    fontFamily = tokens.fontFamily,
                    fontSize = 12.sp,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (showImport) {
                    Box(
                        Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(tokens.cardBg)
                            .clickable(onClick = onImportFile),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.FileUpload,
                            contentDescription = stringResource(R.string.band_replace_stem),
                            tint = tokens.muted,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (muted) Color(0xFFFF453A) else tokens.cardBg)
                        .clickable(onClick = onToggleMute),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("M", color = if (muted) Color.White else tokens.muted, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                }
                if (showSolo) {
                    Box(
                        Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (soloed) Color(0xFFFFD60A) else tokens.cardBg)
                            .clickable(onClick = onToggleSolo),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("S", color = if (soloed) Color.Black else tokens.muted, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
        Slider(
            value = value.coerceIn(0f, 1.5f),
            onValueChange = onValueChange,
            valueRange = 0f..1.5f,
            colors = SliderDefaults.colors(
                thumbColor = if (muted) tokens.muted else tokens.accent,
                activeTrackColor = if (muted) tokens.muted.copy(alpha = 0.4f) else tokens.accent,
                inactiveTrackColor = tokens.cardBg,
            ),
            modifier = Modifier.fillMaxWidth().height(30.dp),
        )
    }
}

@Composable
private fun BandAiEngineCard(
    tokens: BandVisualTokens,
    modifier: Modifier = Modifier,
    onImportOnnx: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ui by LoboBandManager.state.collectAsState()
    val model by BandAiModelManager.state.collectAsState()

    BandCard(tokens = tokens, modifier = modifier) {
        Text(
            stringResource(R.string.band_section_engine).uppercase(),
            color = tokens.muted,
            fontFamily = tokens.fontFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BandPillTab(
                label = stringResource(R.string.band_engine_dsp),
                selected = ui.preferredEngine == SeparationEngine.FAST_DSP,
                tokens = tokens,
                modifier = Modifier.weight(1f),
                onClick = { LoboBandManager.setPreferredEngine(SeparationEngine.FAST_DSP) },
            )
            BandPillTab(
                label = stringResource(R.string.band_engine_ai),
                selected = ui.preferredEngine == SeparationEngine.AI_ONNX,
                tokens = tokens,
                modifier = Modifier.weight(1f),
                onClick = {
                    if (model.installed) LoboBandManager.setPreferredEngine(SeparationEngine.AI_ONNX)
                },
            )
        }

        val sizeMb = String.format(Locale.US, "%.1f", model.sizeBytes / (1024.0 * 1024.0))
        Text(
            if (model.installed) stringResource(R.string.band_ai_installed, sizeMb)
            else stringResource(R.string.band_ai_not_installed),
            color = tokens.muted,
            fontFamily = tokens.fontFamily,
            fontSize = 12.sp,
            lineHeight = 17.sp,
        )

        if (model.error != null) {
            Text(
                model.error!!,
                color = Color(0xFFFF8A80),
                fontFamily = tokens.fontFamily,
                fontSize = 12.sp,
            )
        }

        if (model.downloading) {
            val dlMb = String.format(Locale.US, "%.1f", model.downloadedBytes / (1024.0 * 1024.0))
            val totMb = if (model.totalBytes > 0L) String.format(Locale.US, "%.1f", model.totalBytes / (1024.0 * 1024.0)) else "?"
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("$dlMb / $totMb MB", color = tokens.text, fontFamily = tokens.fontFamily, fontSize = 12.sp)
                    Text("${(model.progress * 100).toInt()}%", color = tokens.accent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                LinearProgressIndicator(
                    progress = { model.progress.coerceIn(0f, 1f) },
                    color = tokens.accent,
                    trackColor = tokens.subCardBg,
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                )
                OutlinedButton(
                    onClick = { BandAiModelManager.cancelDownload() },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Text(stringResource(R.string.band_cancel), color = tokens.text, fontSize = 12.sp)
                }
            }
        } else if (!model.installed) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { scope.launch { BandAiModelManager.downloadModel(context) } },
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.accent),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1.4f),
                ) {
                    Icon(Icons.Rounded.CloudDownload, null, tint = Color.Black, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.band_ai_download), color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                }
                OutlinedButton(
                    onClick = onImportOnnx,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.AudioFile, null, tint = tokens.accent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.band_ai_import), color = tokens.text, fontSize = 12.sp, maxLines = 1)
                }
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (ui.loadedSong != null) {
                    Button(
                        enabled = !ui.isProcessing,
                        onClick = { LoboBandManager.reseparateCurrentSong(ui.preferredEngine) },
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.accent),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1.3f),
                    ) {
                        Icon(Icons.Rounded.Refresh, null, tint = Color.Black, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.band_ai_reseparate), color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
                OutlinedButton(
                    onClick = {
                        BandAiModelManager.deleteModel(context)
                        LoboBandManager.setPreferredEngine(SeparationEngine.FAST_DSP)
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.DeleteOutline, null, tint = Color(0xFFFF453A), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.band_ai_delete), color = Color(0xFFFF453A), fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun StepBpmButton(
    label: String,
    enabled: Boolean,
    tokens: BandVisualTokens,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(tokens.subCardBg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (enabled) tokens.text else tokens.muted.copy(alpha = 0.4f),
            fontFamily = tokens.fontFamily,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun SmallTransportButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    tokens: BandVisualTokens,
    onClick: () -> Unit,
) {
    Column(
        Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(tokens.subCardBg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = if (enabled) tokens.text else tokens.muted.copy(alpha = 0.4f),
            modifier = Modifier.size(18.dp),
        )
        Text(
            label,
            color = if (enabled) tokens.muted else tokens.muted.copy(alpha = 0.4f),
            fontFamily = tokens.fontFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun ChipRowSection(
    label: String,
    tokens: BandVisualTokens,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            label,
            color = tokens.muted,
            fontFamily = tokens.fontFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            content()
        }
    }
}

@Composable
private fun SelectChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    tokens: BandVisualTokens,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) tokens.accent else tokens.subCardBg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        Text(
            label,
            color = if (selected) tokens.onAccent else if (enabled) tokens.text else tokens.muted.copy(alpha = 0.45f),
            fontFamily = tokens.fontFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

private fun formatTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val m = totalSec / 60L
    val s = totalSec % 60L
    return String.format(Locale.US, "%d:%02d", m, s)
}
