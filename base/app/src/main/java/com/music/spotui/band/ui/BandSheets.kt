package com.music.spotui.band.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.myspoti.engine.R
import com.music.spotui.band.BandLanDiscovery
import com.music.spotui.band.LoboBandManager
import com.music.spotui.data.entity.SongsModel
import com.music.spotui.data.local.LocalMusic
import com.music.spotui.data.local.LocalTrack
import com.music.spotui.data.offline.OfflineStore
import com.music.spotui.data.offline.OfflineTrack
import com.music.spotui.di.Graph
import com.music.spotui.di.SongPlayer
import com.music.spotui.jam.JamPreferences
import com.music.spotui.ui.components.LookSheet
import com.music.spotui.ui.immersive.Immersive
import com.music.spotui.ui.look.ImmersiveSans
import com.music.spotui.ui.theme.AppAccent
import com.music.spotui.ui.theme.AppMuted
import com.music.spotui.ui.theme.AppSans
import com.music.spotui.ui.theme.AppText
import com.music.spotui.ui.theme.tone

internal data class BandVisualTokens(
    val immersive: Boolean,
    val accent: Color,
    val onAccent: Color = Color.Black,
    val cardBg: Color,
    val subCardBg: Color,
    val border: Color,
    val text: Color,
    val muted: Color,
    val fontFamily: androidx.compose.ui.text.font.FontFamily,
    val cardRadius: androidx.compose.ui.unit.Dp,
)

@Composable
internal fun rememberBandTokens(immersive: Boolean, kinetic: Boolean = false): BandVisualTokens {
    if (kinetic) {
        return BandVisualTokens(
            immersive = false,
            accent = com.music.spotui.ui.kinetic.Kinetic.Accent,
            onAccent = com.music.spotui.ui.kinetic.Kinetic.PillActiveFg,
            cardBg = com.music.spotui.ui.kinetic.Kinetic.Surface,
            subCardBg = com.music.spotui.ui.kinetic.Kinetic.SurfaceRaised,
            border = com.music.spotui.ui.kinetic.Kinetic.StrongBorder,
            text = com.music.spotui.ui.kinetic.Kinetic.Ink,
            muted = com.music.spotui.ui.kinetic.Kinetic.Muted,
            fontFamily = AppSans,
            cardRadius = 16.dp,
        )
    }
    return if (immersive) {
        BandVisualTokens(
            immersive = true,
            accent = Immersive.Accent,
            cardBg = Immersive.Raised,
            subCardBg = Color.White.copy(alpha = 0.06f),
            border = Immersive.Separator,
            text = Immersive.Text,
            muted = Immersive.TextSecondary,
            fontFamily = ImmersiveSans,
            cardRadius = 16.dp,
        )
    } else {
        BandVisualTokens(
            immersive = false,
            accent = AppAccent,
            cardBg = tone(0xFF1A1A1A),
            subCardBg = tone(0xFF242424),
            border = Color.White.copy(alpha = 0.08f),
            text = AppText,
            muted = AppMuted,
            fontFamily = AppSans,
            cardRadius = 14.dp,
        )
    }
}

/**
 * Song picker sheet for importing tracks from Lobo's Downloads, Local Files, or Device File Browser.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BandSongPickerSheet(
    tokens: BandVisualTokens,
    onBrowseDevice: () -> Unit,
    onOpenLoboSearch: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val bandUi by LoboBandManager.state.collectAsState()
    var tab by remember { mutableIntStateOf(0) } // 0 = Downloads, 1 = Local Files, 2 = Ready in BandSync
    var query by remember { mutableStateOf("") }
    val allDownloads = remember(OfflineStore.tracks.size) {
        OfflineStore.tracks.values.filter { !it.isEpisode }.sortedByDescending { it.addedAt }
    }
    var allLocals by remember { mutableStateOf<List<LocalTrack>>(emptyList()) }
    LaunchedEffect(Unit) {
        if (LocalMusic.hasPermission(context)) {
            allLocals = runCatching { LocalMusic.tracks(context) }.getOrDefault(emptyList())
        }
    }
    val q = query.trim().lowercase()
    val downloads = remember(allDownloads, q) {
        if (q.isEmpty()) allDownloads else allDownloads.filter {
            it.title.lowercase().contains(q) || it.artist.lowercase().contains(q)
        }
    }
    val locals = remember(allLocals, q) {
        if (q.isEmpty()) allLocals else allLocals.filter {
            it.title.lowercase().contains(q) || it.artist.lowercase().contains(q)
        }
    }
    val readySongs = bandUi.keroyokanSongs

    val curTitle = Graph.currentSongState.title.value
    val curSinger = Graph.currentSongState.singer.value
    val curUri = SongPlayer.nowPlaying.value.uri

    LookSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = tone(0xFF1E1E1E),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
        ) {
            Text(
                stringResource(R.string.band_picker_title),
                color = tokens.text,
                fontFamily = tokens.fontFamily,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(10.dp))

            // Quick shortcuts: Search inside Lobo + Browse phone file
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        onDismiss()
                        onOpenLoboSearch()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.accent),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.Search, null, modifier = Modifier.size(16.dp), tint = Color.Black)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.band_picker_search_lobo), color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onBrowseDevice()
                    },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.FolderOpen, null, modifier = Modifier.size(16.dp), tint = tokens.accent)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.band_browse_audio), color = tokens.text, fontSize = 13.sp, maxLines = 1)
                }
            }

            // 1-tap Currently Playing in Lobo card
            if (curTitle.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                BandPickRow(
                    title = curTitle,
                    subtitle = "${stringResource(R.string.band_picker_now_playing)}${if (curSinger.isNotBlank()) " · $curSinger" else ""}",
                    tokens = tokens,
                    onClick = {
                        onDismiss()
                        val st = Graph.currentSongState
                        val model = SongsModel(
                            id = st.songId.value,
                            title = curTitle,
                            album = st.album.value,
                            singer = curSinger,
                            coverUri = st.coverUri.value,
                            url = curUri,
                            spotifyTrackId = curUri.removePrefix("spotify:track:").takeIf { curUri.startsWith("spotify:track:") }.orEmpty(),
                        )
                        LoboBandManager.sendSongToBand(model)
                    },
                )
            }

            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.band_picker_search_hint), fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = tokens.muted, modifier = Modifier.size(18.dp)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BandPillTab(
                    label = "${stringResource(R.string.band_picker_downloads)} (${downloads.size})",
                    selected = tab == 0,
                    tokens = tokens,
                    modifier = Modifier.weight(1f),
                    onClick = { tab = 0 },
                )
                BandPillTab(
                    label = "${stringResource(R.string.band_picker_local)} (${locals.size})",
                    selected = tab == 1,
                    tokens = tokens,
                    modifier = Modifier.weight(1f),
                    onClick = { tab = 1 },
                )
                if (readySongs.isNotEmpty()) {
                    BandPillTab(
                        label = stringResource(R.string.band_picker_in_bandsync, readySongs.size),
                        selected = tab == 2,
                        tokens = tokens,
                        modifier = Modifier.weight(1f),
                        onClick = { tab = 2 },
                    )
                }
            }
            Spacer(Modifier.height(10.dp))

            when (tab) {
                0 -> {
                    if (downloads.isEmpty()) {
                        Text(
                            stringResource(R.string.band_picker_empty_downloads),
                            color = tokens.muted,
                            fontFamily = tokens.fontFamily,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(vertical = 20.dp),
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(downloads, key = { it.trackId }) { track: OfflineTrack ->
                                BandPickRow(
                                    title = track.title,
                                    subtitle = track.artist,
                                    tokens = tokens,
                                    onClick = {
                                        onDismiss()
                                        LoboBandManager.importOfflineTrack(track)
                                    },
                                )
                            }
                        }
                    }
                }
                1 -> {
                    if (locals.isEmpty()) {
                        Text(
                            stringResource(R.string.band_picker_empty_local),
                            color = tokens.muted,
                            fontFamily = tokens.fontFamily,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(vertical = 20.dp),
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(locals, key = { it.id }) { track: LocalTrack ->
                                BandPickRow(
                                    title = track.title,
                                    subtitle = track.artist,
                                    tokens = tokens,
                                    onClick = {
                                        onDismiss()
                                        LoboBandManager.importLocalTrack(track)
                                    },
                                )
                            }
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(readySongs, key = { it.slug }) { rec ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(tokens.subCardBg)
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(rec.title, color = tokens.text, fontFamily = tokens.fontFamily, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${rec.artist.ifBlank { "Lobo" }} · ${rec.bpm} BPM", color = tokens.muted, fontFamily = tokens.fontFamily, fontSize = 12.sp, maxLines = 1)
                                }
                                IconButton(onClick = { LoboBandManager.removeKeroyokanSong(rec.slug) }) {
                                    Icon(Icons.Rounded.DeleteOutline, null, tint = Color(0xFFFF453A), modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun BandPickRow(
    title: String,
    subtitle: String,
    tokens: BandVisualTokens,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(tokens.subCardBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(tokens.accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.MusicNote, null, tint = tokens.accent, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title.ifBlank { "Untitled" },
                color = tokens.text,
                fontFamily = tokens.fontFamily,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    subtitle,
                    color = tokens.muted,
                    fontFamily = tokens.fontFamily,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Export bottom sheet: renders active stem mix (with or without click) or saves all 4 stems to WAV.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BandExportSheet(
    tokens: BandVisualTokens,
    onDismiss: () -> Unit,
) {
    LookSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = tone(0xFF1E1E1E),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                stringResource(R.string.band_export_title),
                color = tokens.text,
                fontFamily = tokens.fontFamily,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
            )
            ExportActionRow(
                icon = Icons.Rounded.Share,
                title = stringResource(R.string.band_export_mix_only),
                desc = stringResource(R.string.band_export_mix_only_desc),
                tokens = tokens,
                onClick = {
                    onDismiss()
                    LoboBandManager.exportMix(includeClick = false, shareAfter = true)
                },
            )
            ExportActionRow(
                icon = Icons.Rounded.GraphicEq,
                title = stringResource(R.string.band_export_mix_click),
                desc = stringResource(R.string.band_export_mix_click_desc),
                tokens = tokens,
                onClick = {
                    onDismiss()
                    LoboBandManager.exportMix(includeClick = true, shareAfter = true)
                },
            )
            ExportActionRow(
                icon = Icons.Rounded.LibraryMusic,
                title = stringResource(R.string.band_export_all_stems),
                desc = stringResource(R.string.band_export_all_stems_desc),
                tokens = tokens,
                onClick = {
                    onDismiss()
                    LoboBandManager.exportAllStems()
                },
            )
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun ExportActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    desc: String,
    tokens: BandVisualTokens,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(tokens.subCardBg)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(tokens.accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = tokens.accent, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = tokens.text, fontFamily = tokens.fontFamily, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(desc, color = tokens.muted, fontFamily = tokens.fontFamily, fontSize = 12.sp, lineHeight = 16.sp)
        }
    }
}

/**
 * Band Sync LAN Sheet: Host a Band Room or Join a nearby Band Room on local Wi-Fi / Hotspot.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BandSyncRoomSheet(
    tokens: BandVisualTokens,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val ui by LoboBandManager.state.collectAsState()
    var tab by remember { mutableIntStateOf(0) } // 0 = Host, 1 = Join
    var roomName by remember { mutableStateOf("Studio Rehearsal") }
    var displayName by remember { mutableStateOf(JamPreferences.displayName) }
    var role by remember { mutableStateOf(ui.myRoleLabel) }
    var manualHost by remember { mutableStateOf("") }
    var manualPort by remember { mutableStateOf("") }
    var manualToken by remember { mutableStateOf("") }

    val rolePresets = remember { listOf("Drums", "Vocal", "Guitar", "Bass", "Keys", "Leader") }

    DisposableEffect(Unit) {
        BandLanDiscovery.startDiscovery(context)
        onDispose { BandLanDiscovery.stopDiscovery() }
    }

    LookSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = tone(0xFF1E1E1E),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Groups, null, tint = tokens.accent, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.band_section_sync),
                    color = tokens.text,
                    fontFamily = tokens.fontFamily,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                )
            }

            if (ui.isInBandRoom && ui.syncRoom != null) {
                val room = ui.syncRoom!!
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(tokens.subCardBg)
                        .border(1.dp, tokens.accent.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        "${room.roomName} · ${room.roomCode}",
                        color = tokens.text,
                        fontFamily = tokens.fontFamily,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    if (ui.syncHostAddress.isNotBlank()) {
                        Text(
                            stringResource(R.string.band_sync_address_info, ui.syncHostAddress, ui.syncHostPort, ui.syncToken),
                            color = tokens.muted,
                            fontFamily = tokens.fontFamily,
                            fontSize = 12.sp,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    room.members.forEach { m ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(8.dp).clip(CircleShape).background(tokens.accent))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "${m.name}${if (m.isHost) " (Host)" else ""}",
                                    color = tokens.text,
                                    fontFamily = tokens.fontFamily,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                            Text(
                                "${m.roleLabel}${if (m.hasAudio) " · Audio OK" else ""}",
                                color = tokens.muted,
                                fontFamily = tokens.fontFamily,
                                fontSize = 12.sp,
                            )
                        }
                    }
                }
                Button(
                    onClick = {
                        LoboBandManager.leaveBandRoom()
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF453A)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.band_sync_leave), color = Color.White, fontWeight = FontWeight.Bold)
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BandPillTab(
                        label = stringResource(R.string.band_sync_host_tab),
                        selected = tab == 0,
                        tokens = tokens,
                        modifier = Modifier.weight(1f),
                        onClick = { tab = 0 },
                    )
                    BandPillTab(
                        label = stringResource(R.string.band_sync_join_tab),
                        selected = tab == 1,
                        tokens = tokens,
                        modifier = Modifier.weight(1f),
                        onClick = { tab = 1 },
                    )
                }

                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text(stringResource(R.string.band_sync_your_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    stringResource(R.string.band_sync_role),
                    color = tokens.muted,
                    fontFamily = tokens.fontFamily,
                    fontSize = 12.sp,
                )
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    rolePresets.forEach { preset ->
                        val active = role.equals(preset, ignoreCase = true)
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (active) tokens.accent else tokens.subCardBg)
                                .clickable { role = preset }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                        ) {
                            Text(
                                preset,
                                color = if (active) Color.Black else tokens.text,
                                fontFamily = tokens.fontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                if (tab == 0) {
                    OutlinedTextField(
                        value = roomName,
                        onValueChange = { roomName = it },
                        label = { Text(stringResource(R.string.band_sync_room_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = {
                            LoboBandManager.hostBandRoom(roomName, displayName, role)
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.accent),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) {
                        Text(
                            stringResource(R.string.band_sync_start_host),
                            color = Color.Black,
                            fontFamily = tokens.fontFamily,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                } else {
                    Text(
                        stringResource(R.string.band_sync_nearby),
                        color = tokens.text,
                        fontFamily = tokens.fontFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    val nearby = BandLanDiscovery.nearbyRooms
                    if (nearby.isEmpty()) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(tokens.subCardBg)
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Wifi, null, tint = tokens.muted, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(
                                stringResource(R.string.band_sync_scanning),
                                color = tokens.muted,
                                fontFamily = tokens.fontFamily,
                                fontSize = 13.sp,
                            )
                        }
                    } else {
                        nearby.forEach { r ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(tokens.subCardBg)
                                    .border(1.dp, tokens.accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                    .clickable {
                                        LoboBandManager.joinBandRoom(r.host, r.port, r.token, displayName, role)
                                        onDismiss()
                                    }
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "${r.roomName} (${r.roomCode})",
                                        color = tokens.text,
                                        fontFamily = tokens.fontFamily,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        "Host: ${r.hostName} · ${r.host}:${r.port}",
                                        color = tokens.muted,
                                        fontFamily = tokens.fontFamily,
                                        fontSize = 12.sp,
                                    )
                                }
                                Text(
                                    stringResource(R.string.band_sync_join_btn),
                                    color = tokens.accent,
                                    fontFamily = tokens.fontFamily,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }

                    Text(
                        stringResource(R.string.band_sync_manual),
                        color = tokens.muted,
                        fontFamily = tokens.fontFamily,
                        fontSize = 12.sp,
                    )
                    OutlinedTextField(
                        value = manualHost,
                        onValueChange = { manualHost = it },
                        label = { Text(stringResource(R.string.band_sync_host_ip)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = manualPort,
                            onValueChange = { manualPort = it.filter { ch -> ch.isDigit() } },
                            label = { Text(stringResource(R.string.band_sync_port)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = manualToken,
                            onValueChange = { manualToken = it },
                            label = { Text(stringResource(R.string.band_sync_token)) },
                            singleLine = true,
                            modifier = Modifier.weight(1.4f),
                        )
                    }
                    Button(
                        enabled = manualHost.isNotBlank() && (manualPort.toIntOrNull() ?: 0) > 0,
                        onClick = {
                            val p = manualPort.toIntOrNull() ?: return@Button
                            LoboBandManager.joinBandRoom(manualHost.trim(), p, manualToken.trim(), displayName, role)
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.accent),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) {
                        Text(
                            stringResource(R.string.band_sync_join_btn),
                            color = Color.Black,
                            fontFamily = tokens.fontFamily,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
internal fun BandPillTab(
    label: String,
    selected: Boolean,
    tokens: BandVisualTokens,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) tokens.accent else tokens.subCardBg)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (selected) Color.Black else tokens.text,
            fontFamily = tokens.fontFamily,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
