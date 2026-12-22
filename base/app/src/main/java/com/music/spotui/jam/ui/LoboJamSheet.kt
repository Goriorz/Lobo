package com.music.spotui.jam.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.lobo.jam.JamInvite
import app.lobo.jam.JamMatchStatus
import app.lobo.jam.JamMember
import app.lobo.jam.JamPermissionMode
import app.lobo.jam.JamRoomState
import app.lobo.jam.JamTrack
import app.lobo.jam.JamTransportMode
import app.myspoti.engine.R
import com.bumptech.glide.integration.compose.ExperimentalGlideComposeApi
import com.bumptech.glide.integration.compose.GlideImage
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.music.spotui.jam.JamPreferences
import com.music.spotui.jam.LanJamDiscovery
import com.music.spotui.jam.LoboJamManager
import com.music.spotui.jam.NearbyLanJam
import com.music.spotui.pass.PassQr
import com.music.spotui.data.preferences.Look
import com.music.spotui.data.preferences.LookPref
import com.music.spotui.ui.components.LookAlertDialog
import com.music.spotui.ui.components.LookSheet
import com.music.spotui.ui.playful.Playful
import com.music.spotui.ui.playful.PlayfulJuice
import com.music.spotui.ui.theme.AppAccent
import com.music.spotui.ui.theme.AppMuted
import com.music.spotui.ui.theme.AppText
import com.music.spotui.ui.theme.tone

private val isJamPlayful: Boolean get() = LookPref.look == Look.PLAYFUL
private val CardBg: Color get() = if (isJamPlayful) Playful.Card else tone(0xFF333333)
private val SubSurfaceBg: Color get() = if (isJamPlayful) Playful.Cream else Color.White.copy(alpha = 0.08f)
private val SheetBg: Color get() = if (isJamPlayful) Playful.Cream else tone(0xFF282828)
private val JamPrimaryBg: Color get() = if (isJamPlayful) Playful.Lime else AppAccent
private val JamBorderColor: Color get() = if (isJamPlayful) Playful.Ink else Color.White.copy(alpha = 0.12f)
private val DestructiveRed = Color(0xFFE53935)
private val SyncedGreen = Color(0xFF1ED760)
private val ResolvingAmber = Color(0xFFFFB74D)

private fun Modifier.jamCardModifier(radius: Int = 18, bg: Color = CardBg): Modifier =
    if (isJamPlayful) {
        val shape = RoundedCornerShape(radius.dp)
        this
            .padding(end = 3.5.dp, bottom = 3.5.dp)
            .drawBehind {
                val off = 3.5.dp.toPx()
                val r = radius.dp.toPx()
                drawRoundRect(
                    color = Playful.Ink,
                    topLeft = Offset(off, off),
                    size = size,
                    cornerRadius = CornerRadius(r, r),
                )
            }
            .clip(shape)
            .background(bg)
            .border(2.5.dp, Playful.Ink, shape)
    } else {
        this
            .clip(RoundedCornerShape(radius.dp))
            .background(bg)
    }

/** Global host mounted in MainActivity so Lobo Jam opens cleanly over Classic and Immersive looks. */
@Composable
fun LoboJamSheetHost() {
    val open by LoboJamManager.sheetOpen.collectAsState()
    if (open) {
        LoboJamSheet(onDismiss = { LoboJamManager.closeSheet() })
    }
}

/** Compact live pill displayed inside Classic and Immersive players while a Lobo Jam session is active. */
@Composable
fun LoboJamLiveBanner(modifier: Modifier = Modifier) {
    val state by LoboJamManager.state.collectAsState()
    if (!state.isActive) return
    val room = state.room
    val label = when {
        room != null -> stringResource(R.string.lobo_jam_live_pill, state.memberCount) +
            " · " + room.roomName.take(18)
        state.connection == LoboJamManager.ConnectionState.RECONNECTING -> stringResource(R.string.lobo_jam_reconnecting)
        else -> stringResource(R.string.lobo_jam_connecting)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .padding(top = 6.dp)
            .clip(RoundedCornerShape(50))
            .background(if (isJamPlayful) Playful.Lime else AppAccent.copy(alpha = 0.22f))
            .border(
                width = if (isJamPlayful) 2.dp else 1.dp,
                color = if (isJamPlayful) Playful.Ink else AppAccent.copy(alpha = 0.5f),
                shape = RoundedCornerShape(50),
            )
            .clickable {
                if (isJamPlayful) PlayfulJuice.triggerShake(0.85f)
                LoboJamManager.openSheet()
            }
            .padding(horizontal = 14.dp, vertical = 6.dp),
    ) {
        Box(
            Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(if (state.isConnected) SyncedGreen else ResolvingAmber)
                .then(if (isJamPlayful) Modifier.border(1.dp, Playful.Ink, CircleShape) else Modifier),
        )
        Icon(
            Icons.Default.Groups,
            contentDescription = null,
            tint = if (isJamPlayful) Playful.Ink else Color.White,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            color = if (isJamPlayful) Playful.Ink else Color.White,
            fontSize = 12.sp,
            fontWeight = if (isJamPlayful) FontWeight.Black else FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Entry card placed inside [com.music.spotui.ui.components.DevicesSheet] right above Spotify Jam. */
@Composable
fun LoboJamDeviceCard(onDismissDevices: () -> Unit) {
    val state by LoboJamManager.state.collectAsState()
    val room = state.room
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .then(
                if (isJamPlayful) {
                    Modifier.jamCardModifier(16, bg = if (state.isConnected) Playful.Lime else Playful.Card)
                } else {
                    Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (state.isConnected) AppAccent.copy(alpha = 0.18f) else CardBg)
                        .border(
                            width = 1.dp,
                            color = if (state.isConnected) AppAccent.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(16.dp),
                        )
                },
            )
            .clickable {
                if (isJamPlayful) PlayfulJuice.triggerShake(0.9f)
                onDismissDevices()
                LoboJamManager.openSheet()
            }
            .padding(14.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(
                    when {
                        state.isConnected -> if (isJamPlayful) Playful.SunYellow else AppAccent
                        isJamPlayful -> Playful.SunYellow
                        else -> Color.White.copy(alpha = 0.12f)
                    },
                )
                .then(if (isJamPlayful) Modifier.border(2.dp, Playful.Ink, CircleShape) else Modifier),
        ) {
            Icon(
                Icons.Default.Groups,
                contentDescription = null,
                tint = if (state.isConnected || isJamPlayful) Color.Black else AppText,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    stringResource(R.string.lobo_jam_title),
                    color = AppText,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
                if (state.isConnected && room != null) {
                    Text(
                        text = if (room.mode == JamTransportMode.LAN) "LAN" else "ONLINE",
                        color = Color.Black,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(AppAccent)
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            }
            Text(
                text = if (room != null && state.isConnected) {
                    stringResource(R.string.lobo_jam_device_card_active, room.roomName, state.memberCount)
                } else {
                    stringResource(R.string.lobo_jam_device_card_idle)
                },
                color = if (state.isConnected) AppAccent else AppMuted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            stringResource(R.string.lobo_jam_open),
            color = AppAccent,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/** Main Lobo Jam bottom sheet supporting both Classic and Immersive looks via [LookSheet]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoboJamSheet(onDismiss: () -> Unit) {
    val state by LoboJamManager.state.collectAsState()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    LookSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SheetBg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            when (state.connection) {
                LoboJamManager.ConnectionState.CONNECTING,
                LoboJamManager.ConnectionState.RECONNECTING -> ConnectingView(state)

                LoboJamManager.ConnectionState.CONNECTED -> {
                    val room = state.room
                    if (room != null) ActiveRoomView(state, room) else LobbyView(state)
                }

                LoboJamManager.ConnectionState.IDLE,
                LoboJamManager.ConnectionState.ERROR -> LobbyView(state)
            }
        }
    }
}

@Composable
private fun ConnectingView(state: LoboJamManager.UiState) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
    ) {
        CircularProgressIndicator(color = AppAccent)
        Text(
            text = stringResource(
                if (state.connection == LoboJamManager.ConnectionState.RECONNECTING) {
                    R.string.lobo_jam_reconnecting
                } else {
                    R.string.lobo_jam_connecting
                },
            ),
            color = AppText,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
        )
        state.lastBanner?.takeIf { it.isNotBlank() }?.let {
            Text(it, color = AppMuted, fontSize = 13.sp, textAlign = TextAlign.Center)
        }
        TextButton(onClick = { LoboJamManager.leaveOrEndRoom(silent = true) }) {
            Text(stringResource(android.R.string.cancel), color = DestructiveRed)
        }
    }
}

@Composable
private fun LobbyView(state: LoboJamManager.UiState) {
    val context = LocalContext.current
    var displayName by remember { mutableStateOf(JamPreferences.displayName) }
    var roomName by remember { mutableStateOf("${JamPreferences.displayName}'s Jam") }
    var selectedMode by remember {
        mutableStateOf(
            if (JamPreferences.relayUrl.isNotBlank()) JamTransportMode.ONLINE else JamTransportMode.LAN,
        )
    }
    var selectedPerm by remember { mutableStateOf(JamPermissionMode.COLLABORATIVE) }
    var relayInput by remember { mutableStateOf(JamPreferences.relayUrl) }
    var joinInput by remember { mutableStateOf("") }
    var showAdvanced by remember { mutableStateOf(false) }
    var showNameDialog by remember { mutableStateOf(false) }

    // Automatically scan for nearby LAN Lobo Jam rooms while the lobby is open.
    DisposableEffect(Unit) {
        LanJamDiscovery.startDiscovery(context)
        onDispose { LanJamDiscovery.stopDiscovery() }
    }

    if (showNameDialog) {
        LoboJamTextSettingDialog(
            title = stringResource(R.string.lobo_jam_display_name_label),
            initialValue = displayName,
            placeholder = "Lobo",
            helper = stringResource(R.string.lobo_jam_settings_name_detail),
            onDismiss = { showNameDialog = false },
            onSave = { updated ->
                val clean = updated.ifBlank { displayName }
                displayName = clean
                roomName = "$clean's Jam"
                JamPreferences.setDisplayName(context, clean)
            },
        )
    }

    // ── Friendly Header + Compact Editable Name Chip ──
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isJamPlayful) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Playful.SunYellow)
                            .border(2.dp, Playful.Ink, RoundedCornerShape(10.dp)),
                    ) {
                        Icon(Icons.Default.Groups, contentDescription = null, tint = Playful.Ink, modifier = Modifier.size(20.dp))
                    }
                } else {
                    Icon(Icons.Default.Groups, contentDescription = null, tint = AppAccent, modifier = Modifier.size(26.dp))
                }
                Text(
                    stringResource(R.string.lobo_jam_title),
                    color = AppText,
                    fontSize = 22.sp,
                    fontWeight = if (isJamPlayful) FontWeight.Black else FontWeight.Bold,
                )
            }
            Text(stringResource(R.string.lobo_jam_simple_subtitle), color = AppMuted, fontSize = 13.sp)
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(if (isJamPlayful) Playful.SunYellow else Color.White.copy(alpha = 0.08f))
                .then(if (isJamPlayful) Modifier.border(2.dp, Playful.Ink, RoundedCornerShape(50)) else Modifier)
                .clickable {
                    if (isJamPlayful) PlayfulJuice.triggerShake(0.7f)
                    showNameDialog = true
                }
                .padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            Text(
                stringResource(R.string.lobo_jam_your_name_chip, displayName),
                color = AppText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(Icons.Default.Edit, contentDescription = null, tint = AppAccent, modifier = Modifier.size(13.dp))
        }
    }

    state.lastError?.takeIf { it.isNotBlank() }?.let { err ->
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(DestructiveRed.copy(alpha = 0.16f))
                .padding(12.dp),
        ) {
            Text(err, color = DestructiveRed, fontSize = 13.sp)
        }
    }

    // ── Nearby Wi-Fi Rooms RIGHT AT THE TOP (zero scrolling for friends on same Wi-Fi!) ──
    val nearby = LanJamDiscovery.nearbyRooms
    if (nearby.isNotEmpty()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (isJamPlayful) {
                        Modifier.jamCardModifier(16, bg = Playful.Sky)
                    } else {
                        Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(AppAccent.copy(alpha = 0.14f))
                            .border(1.dp, AppAccent.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                    },
                )
                .padding(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Wifi, contentDescription = null, tint = if (isJamPlayful) Playful.Ink else AppAccent, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.lobo_jam_nearby_found), color = AppText, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            nearby.forEach { room ->
                NearbyLanRow(room) {
                    JamPreferences.setDisplayName(context, displayName)
                    LoboJamManager.joinRoom(context, room.toInvite())
                }
            }
        }
    }

    // ── 1-Tap Start a Jam Card (zero forms required!) ──
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .jamCardModifier(18)
            .padding(16.dp),
    ) {
        Text(stringResource(R.string.lobo_jam_start_section), color = AppText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.lobo_jam_quick_start_hint), color = AppMuted, fontSize = 12.sp)

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(50))
                .background(JamPrimaryBg)
                .then(if (isJamPlayful) Modifier.border(2.5.dp, Playful.Ink, RoundedCornerShape(50)) else Modifier)
                .clickable {
                    if (isJamPlayful) PlayfulJuice.triggerShake(1.1f)
                    JamPreferences.setDisplayName(context, displayName)
                    val effectiveRoom = roomName.trim().ifBlank { "$displayName's Jam" }
                    if (selectedMode == JamTransportMode.ONLINE && relayInput.isNotBlank()) {
                        LoboJamManager.hostOnlineRoom(context, effectiveRoom, selectedPerm, relayInput)
                    } else {
                        LoboJamManager.hostLanRoom(context, effectiveRoom, selectedPerm)
                    }
                }
                .padding(vertical = 14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.Black, modifier = Modifier.size(20.dp))
                Text(stringResource(R.string.lobo_jam_quick_start_btn), color = Color.Black, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
            }
        }

        // Collapsible advanced options so beginners never see confusing relay/permission fields.
        Text(
            text = stringResource(if (showAdvanced) R.string.lobo_jam_advanced_hide else R.string.lobo_jam_advanced_show),
            color = AppAccent,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable { showAdvanced = !showAdvanced }
                .padding(vertical = 4.dp),
        )

        if (showAdvanced) {
            JamTextField(
                value = roomName,
                onValueChange = { roomName = it },
                label = stringResource(R.string.lobo_jam_room_name_label),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                ModeChip(
                    label = stringResource(R.string.lobo_jam_mode_lan_friendly),
                    icon = Icons.Default.Wifi,
                    selected = selectedMode == JamTransportMode.LAN,
                    modifier = Modifier.weight(1f),
                    onClick = { selectedMode = JamTransportMode.LAN },
                )
                ModeChip(
                    label = stringResource(R.string.lobo_jam_mode_online),
                    icon = Icons.Default.Public,
                    selected = selectedMode == JamTransportMode.ONLINE,
                    modifier = Modifier.weight(1f),
                    onClick = { selectedMode = JamTransportMode.ONLINE },
                )
            }
            if (selectedMode == JamTransportMode.ONLINE) {
                JamTextField(
                    value = relayInput,
                    onValueChange = { relayInput = it },
                    label = stringResource(R.string.lobo_jam_relay_url_label),
                )
                Text(stringResource(R.string.lobo_jam_relay_hint), color = AppMuted, fontSize = 11.sp)
            }
            Text(stringResource(R.string.lobo_jam_perm_title), color = AppMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            PermissionSelector(selected = selectedPerm, onSelect = { selectedPerm = it })
            Text(permissionDescription(selectedPerm), color = AppMuted, fontSize = 12.sp)
        }
    }

    // ── Simple Join a Friend's Jam Card ──
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .jamCardModifier(18)
            .padding(16.dp),
    ) {
        Text(stringResource(R.string.lobo_jam_join_section), color = AppText, fontSize = 16.sp, fontWeight = FontWeight.Bold)

        // Two big 1-tap join buttons: Scan QR or Paste & Join directly from clipboard!
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            ActionPill(
                label = stringResource(R.string.lobo_jam_scan_qr),
                icon = Icons.Default.QrCodeScanner,
                accent = true,
                modifier = Modifier.weight(1f),
                onClick = {
                    GmsBarcodeScanning.getClient(context).startScan()
                        .addOnSuccessListener { barcode ->
                            val raw = barcode.rawValue.orEmpty()
                            val parsed = JamInvite.parse(raw, defaultRelayUrl = relayInput.ifBlank { JamPreferences.relayUrl })
                            if (parsed == null) {
                                Toast.makeText(context, R.string.lobo_jam_invalid_invite, Toast.LENGTH_SHORT).show()
                            } else {
                                JamPreferences.setDisplayName(context, displayName)
                                LoboJamManager.joinRoom(context, parsed)
                            }
                        }
                        .addOnFailureListener {
                            Toast.makeText(context, R.string.pass_scan_unavailable, Toast.LENGTH_SHORT).show()
                        }
                },
            )
            ActionPill(
                label = stringResource(R.string.lobo_jam_paste_join_action),
                icon = Icons.Default.ContentPaste,
                modifier = Modifier.weight(1f),
                onClick = {
                    val clip = context.getSystemService(ClipboardManager::class.java)?.primaryClip
                    val text = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty().trim()
                    if (text.isBlank()) {
                        Toast.makeText(context, R.string.lobo_jam_clipboard_empty, Toast.LENGTH_SHORT).show()
                    } else {
                        joinInput = text
                        val parsed = JamInvite.parse(text, defaultRelayUrl = relayInput.ifBlank { JamPreferences.relayUrl })
                        if (parsed != null) {
                            JamPreferences.setDisplayName(context, displayName)
                            LoboJamManager.joinRoom(context, parsed)
                        } else {
                            Toast.makeText(context, R.string.lobo_jam_invalid_invite, Toast.LENGTH_SHORT).show()
                        }
                    }
                },
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Box(Modifier.weight(1f)) {
                JamTextField(
                    value = joinInput,
                    onValueChange = { joinInput = it },
                    label = stringResource(R.string.lobo_jam_join_simple_label),
                )
            }
            if (joinInput.isNotBlank()) {
                ActionPill(
                    label = stringResource(R.string.lobo_jam_join_action),
                    accent = true,
                    onClick = {
                        val parsed = JamInvite.parse(joinInput, defaultRelayUrl = relayInput.ifBlank { JamPreferences.relayUrl })
                        if (parsed == null) {
                            Toast.makeText(context, R.string.lobo_jam_invalid_invite, Toast.LENGTH_SHORT).show()
                        } else {
                            JamPreferences.setDisplayName(context, displayName)
                            LoboJamManager.joinRoom(context, parsed)
                        }
                    },
                )
            }
        }

        if (nearby.isEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Default.Wifi, contentDescription = null, tint = AppMuted, modifier = Modifier.size(14.dp))
                Text(stringResource(R.string.lobo_jam_nearby_scanning), color = AppMuted, fontSize = 11.sp)
            }
        }
    }

    // ── Friendly 3-Step Quick Guide ──
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isJamPlayful) Playful.SunYellow.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.04f))
            .then(if (isJamPlayful) Modifier.border(2.dp, Playful.Ink, RoundedCornerShape(14.dp)) else Modifier)
            .padding(12.dp),
    ) {
        Text(stringResource(R.string.lobo_jam_guide_title), color = AppText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Text(stringResource(R.string.lobo_jam_guide_step1), color = AppMuted, fontSize = 12.sp)
        Text(stringResource(R.string.lobo_jam_guide_step2), color = AppMuted, fontSize = 12.sp)
        Text(stringResource(R.string.lobo_jam_guide_step3), color = AppMuted, fontSize = 12.sp)
    }
}

@Composable
private fun NearbyLanRow(room: NearbyLanJam, onJoin: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (isJamPlayful) Playful.Card else Color.White.copy(alpha = 0.06f))
            .then(if (isJamPlayful) Modifier.border(2.dp, Playful.Ink, RoundedCornerShape(12.dp)) else Modifier)
            .clickable {
                if (isJamPlayful) PlayfulJuice.triggerShake(0.9f)
                onJoin()
            }
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(room.roomName, color = AppText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${room.hostName} · ${room.roomCode}", color = AppMuted, fontSize = 12.sp)
        }
        Text(stringResource(R.string.lobo_jam_join_action), color = AppAccent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
private fun ActiveRoomView(state: LoboJamManager.UiState, room: JamRoomState) {
    val context = LocalContext.current
    var showQrDialog by remember { mutableStateOf(false) }

    val inviteUri = state.invite?.toUri().orEmpty()
    if (showQrDialog && inviteUri.isNotBlank()) {
        JamQrDialog(roomName = room.roomName, roomCode = room.roomCode, uri = inviteUri) {
            showQrDialog = false
        }
    }

    // ── Header ──
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(SyncedGreen))
                Text(
                    room.roomName,
                    color = AppText,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val modeText = if (room.mode == JamTransportMode.LAN) {
                stringResource(R.string.lobo_jam_mode_lan_friendly)
            } else {
                val rtt = if (state.clockRttMs > 0L) " · ${state.clockRttMs} ms" else ""
                stringResource(R.string.lobo_jam_mode_online) + rtt
            }
            Text(
                "$modeText · ${stringResource(R.string.lobo_jam_participants, room.members.size)}",
                color = AppMuted,
                fontSize = 12.sp,
            )
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(if (isJamPlayful) Playful.Coral else DestructiveRed.copy(alpha = 0.2f))
                .then(if (isJamPlayful) Modifier.border(2.dp, Playful.Ink, RoundedCornerShape(50)) else Modifier)
                .clickable {
                    if (isJamPlayful) PlayfulJuice.triggerShake(1.0f)
                    LoboJamManager.leaveOrEndRoom()
                }
                .padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Text(
                stringResource(if (state.isHost) R.string.lobo_jam_end_action else R.string.lobo_jam_leave_action),
                color = if (isJamPlayful) Color.White else DestructiveRed,
                fontSize = 13.sp,
                fontWeight = if (isJamPlayful) FontWeight.Black else FontWeight.Bold,
            )
        }
    }

    state.lastBanner?.takeIf { it.isNotBlank() }?.let { banner ->
        Text(banner, color = AppAccent, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }

    // ── Invite & Room Code card (QR, Share, Copy prominent!) ──
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .jamCardModifier(16)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.lobo_jam_invite_friends), color = AppMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = room.roomCode,
                    color = AppText,
                    fontSize = 26.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 3.sp,
                )
            }
            if (inviteUri.isNotBlank()) {
                ActionPill(
                    label = stringResource(R.string.lobo_jam_show_qr),
                    icon = Icons.Default.QrCode2,
                    accent = true,
                    onClick = { showQrDialog = true },
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            ActionPill(
                label = stringResource(R.string.lobo_jam_copy_invite),
                icon = Icons.Default.ContentCopy,
                modifier = Modifier.weight(1f),
                onClick = {
                    val toCopy = inviteUri.ifBlank { room.roomCode }
                    val cm = context.getSystemService(ClipboardManager::class.java)
                    cm?.setPrimaryClip(ClipData.newPlainText("Lobo Jam", toCopy))
                    Toast.makeText(context, R.string.lobo_jam_invite_copied, Toast.LENGTH_SHORT).show()
                },
            )
            ActionPill(
                label = stringResource(R.string.lobo_jam_share_invite),
                icon = Icons.Default.Share,
                modifier = Modifier.weight(1f),
                onClick = {
                    val text = context.getString(
                        R.string.lobo_jam_share_text,
                        room.roomName,
                        room.roomCode,
                        inviteUri.ifBlank { room.roomCode },
                    )
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                    context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                },
            )
        }
    }

    // ── Now Synced card ──
    val track = room.playback.track
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .jamCardModifier(16)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.lobo_jam_now_synced), color = AppMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable { LoboJamManager.requestResync() }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, tint = AppAccent, modifier = Modifier.size(15.dp))
                Text(stringResource(R.string.lobo_jam_resync), color = AppAccent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        if (track == null) {
            Text(stringResource(R.string.lobo_jam_nothing_playing), color = AppMuted, fontSize = 13.sp)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (track.coverUrl.isNotBlank()) {
                    GlideImage(
                        model = track.coverUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)),
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(track.title, color = AppText, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(track.artist, color = AppMuted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val statusLabel = matchStatusText(state.myMatchStatus)
                    val statusColor = matchStatusColor(state.myMatchStatus)
                    Text(statusLabel, color = statusColor, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }

    // ── Permissions card (editable by Host, visible to all) ──
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .jamCardModifier(16)
            .padding(14.dp),
    ) {
        Text(stringResource(R.string.lobo_jam_perm_title), color = AppText, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        PermissionSelector(
            selected = room.permissionMode,
            enabled = state.isHost,
            onSelect = { LoboJamManager.setPermissionMode(it) },
        )
        Text(permissionDescription(room.permissionMode), color = AppMuted, fontSize = 12.sp)
    }

    // ── Participants card ──
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .jamCardModifier(16)
            .padding(14.dp),
    ) {
        Text(stringResource(R.string.lobo_jam_participants, room.members.size), color = AppText, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        room.members.forEach { member ->
            MemberRow(
                member = member,
                isMe = member.memberId == state.myMemberId,
                canManage = state.isHost && member.memberId != state.myMemberId,
                canTransferHost = room.mode == JamTransportMode.ONLINE,
                onTransferHost = { LoboJamManager.transferHost(member.memberId) },
                onKick = { LoboJamManager.kickMember(member.memberId) },
            )
        }
    }

    // ── Shared Queue card ──
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .jamCardModifier(16)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(
                stringResource(R.string.lobo_jam_queue_title, room.queue.size),
                color = AppText,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            if (room.queue.isNotEmpty() && state.canControlPlayback) {
                Text(
                    stringResource(R.string.lobo_jam_queue_clear),
                    color = DestructiveRed,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { LoboJamManager.clearQueue() }.padding(4.dp),
                )
            }
        }
        if (room.queue.isEmpty()) {
            Text(stringResource(R.string.lobo_jam_queue_empty), color = AppMuted, fontSize = 12.sp)
        } else {
            room.queue.forEach { item ->
                val canRemove = state.canControlPlayback ||
                    (room.permissionMode == JamPermissionMode.QUEUE_ONLY && item.addedById == state.myMemberId)
                SharedQueueRow(
                    track = item,
                    canPlay = state.canControlPlayback,
                    canRemove = canRemove,
                    onPlay = { LoboJamManager.playQueueItem(item.id) },
                    onRemove = { LoboJamManager.removeQueueItem(item.id) },
                )
            }
        }
    }
}

@Composable
private fun MemberRow(
    member: JamMember,
    isMe: Boolean,
    canManage: Boolean,
    canTransferHost: Boolean,
    onTransferHost: () -> Unit,
    onKick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(SubSurfaceBg)
            .then(if (isJamPlayful) Modifier.border(1.5.dp, Playful.Ink, RoundedCornerShape(10.dp)) else Modifier)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(matchStatusColor(member.matchStatus)))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(member.name, color = AppText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (member.isHost) BadgeChip(stringResource(R.string.lobo_jam_host_badge), JamPrimaryBg, Color.Black)
                if (isMe) BadgeChip(stringResource(R.string.lobo_jam_you_badge), if (isJamPlayful) Playful.Sky else Color.White.copy(alpha = 0.16f), AppText)
            }
            val sub = buildList {
                if (member.sourceLabel.isNotBlank()) add(member.sourceLabel)
                add(matchStatusText(member.matchStatus))
            }.joinToString(" · ")
            Text(sub, color = AppMuted, fontSize = 11.sp)
        }
        if (canManage) {
            if (canTransferHost) {
                Text(
                    stringResource(R.string.lobo_jam_make_host),
                    color = AppAccent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable(onClick = onTransferHost).padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }
            IconButton(onClick = onKick, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.lobo_jam_kick), tint = DestructiveRed, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
private fun SharedQueueRow(
    track: JamTrack,
    canPlay: Boolean,
    canRemove: Boolean,
    onPlay: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(SubSurfaceBg)
            .then(if (isJamPlayful) Modifier.border(1.5.dp, Playful.Ink, RoundedCornerShape(10.dp)) else Modifier)
            .clickable(enabled = canPlay, onClick = onPlay)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        if (track.coverUrl.isNotBlank()) {
            GlideImage(
                model = track.coverUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(6.dp)),
            )
            Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(track.title, color = AppText, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val by = if (track.addedByName.isNotBlank()) " · ${stringResource(R.string.lobo_jam_added_by, track.addedByName)}" else ""
            Text("${track.artist}$by", color = AppMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (canPlay) {
            Icon(Icons.Default.PlayArrow, contentDescription = null, tint = AppAccent, modifier = Modifier.size(20.dp))
        }
        if (canRemove) {
            IconButton(onClick = onRemove, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Default.Close, contentDescription = null, tint = AppMuted, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun JamQrDialog(roomName: String, roomCode: String, uri: String, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier
                .widthIn(max = 380.dp)
                .padding(24.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(if (isJamPlayful) Playful.Cream else Color(0xFF1C1C1E))
                .then(if (isJamPlayful) Modifier.border(3.dp, Playful.Ink, RoundedCornerShape(22.dp)) else Modifier)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.lobo_jam_qr_title, roomName), color = if (isJamPlayful) Playful.Ink else Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
            Text(roomCode, color = if (isJamPlayful) Playful.Coral else AppAccent, fontSize = 20.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.ExtraBold, letterSpacing = 3.sp)
            PassQr(uri)
            Text(stringResource(R.string.lobo_jam_qr_hint), color = if (isJamPlayful) Playful.MutedInk else Color.White.copy(alpha = 0.7f), fontSize = 13.sp, textAlign = TextAlign.Center)
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.ok), fontWeight = FontWeight.Black)
            }
        }
    }
}

/** Settings edit dialog for Lobo Jam display name or Online Relay URL (reused by Classic & Immersive Settings). */
@Composable
fun LoboJamTextSettingDialog(
    title: String,
    initialValue: String,
    placeholder: String,
    helper: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var text by remember(initialValue) { mutableStateOf(initialValue) }
    LookAlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SheetBg,
        title = { Text(title, color = AppText, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    placeholder = { Text(placeholder) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(helper, fontSize = 12.sp, color = AppMuted)
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(text.trim()); onDismiss() }) {
                Text(stringResource(R.string.lobo_jam_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
        },
    )
}

@Composable
private fun PermissionSelector(
    selected: JamPermissionMode,
    enabled: Boolean = true,
    onSelect: (JamPermissionMode) -> Unit,
) {
    val options = listOf(
        JamPermissionMode.COLLABORATIVE to stringResource(R.string.lobo_jam_perm_collaborative),
        JamPermissionMode.QUEUE_ONLY to stringResource(R.string.lobo_jam_perm_queue_only),
        JamPermissionMode.HOST_ONLY to stringResource(R.string.lobo_jam_perm_host_only),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        options.forEach { (mode, label) ->
            val active = selected == mode
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (active) JamPrimaryBg else SubSurfaceBg)
                    .then(if (isJamPlayful) Modifier.border(2.dp, Playful.Ink, RoundedCornerShape(10.dp)) else Modifier)
                    .clickable(enabled = enabled) {
                        if (isJamPlayful) PlayfulJuice.triggerShake(0.75f)
                        onSelect(mode)
                    }
                    .padding(horizontal = 6.dp, vertical = 9.dp),
            ) {
                Text(
                    label,
                    color = if (active) Color.Black else AppText.copy(alpha = if (enabled) 1f else 0.55f),
                    fontSize = 12.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ModeChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) JamPrimaryBg else SubSurfaceBg)
            .then(if (isJamPlayful) Modifier.border(2.dp, Playful.Ink, RoundedCornerShape(12.dp)) else Modifier)
            .clickable {
                if (isJamPlayful) PlayfulJuice.triggerShake(0.75f)
                onClick()
            }
            .padding(horizontal = 10.dp, vertical = 10.dp),
    ) {
        Icon(icon, contentDescription = null, tint = if (selected) Color.Black else AppText, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            label,
            color = if (selected) Color.Black else AppText,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ActionPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    accent: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(
                when {
                    accent -> JamPrimaryBg
                    isJamPlayful -> Playful.Card
                    else -> Color.White.copy(alpha = 0.12f)
                },
            )
            .then(if (isJamPlayful) Modifier.border(2.dp, Playful.Ink, RoundedCornerShape(50)) else Modifier)
            .clickable {
                if (isJamPlayful) PlayfulJuice.triggerShake(0.95f)
                onClick()
            }
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = if (accent) Color.Black else AppText, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
        }
        Text(label, color = if (accent) Color.Black else AppText, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun BadgeChip(label: String, bg: Color, fg: Color) {
    Text(
        text = label,
        color = fg,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .padding(horizontal = 5.dp, vertical = 1.dp),
    )
}

@Composable
private fun JamTextField(value: String, onValueChange: (String) -> Unit, label: String) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        label = { Text(label, fontSize = 12.sp) },
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = AppText,
            unfocusedTextColor = AppText,
            focusedBorderColor = if (isJamPlayful) Playful.Ink else AppAccent,
            unfocusedBorderColor = JamBorderColor,
            focusedLabelColor = if (isJamPlayful) Playful.Coral else AppAccent,
            unfocusedLabelColor = AppMuted,
            cursorColor = AppAccent,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun permissionDescription(mode: JamPermissionMode): String = when (mode) {
    JamPermissionMode.COLLABORATIVE -> stringResource(R.string.lobo_jam_perm_desc_collaborative)
    JamPermissionMode.QUEUE_ONLY -> stringResource(R.string.lobo_jam_perm_desc_queue_only)
    JamPermissionMode.HOST_ONLY -> stringResource(R.string.lobo_jam_perm_desc_host_only)
}

@Composable
private fun matchStatusText(status: JamMatchStatus): String = when (status) {
    JamMatchStatus.SYNCED -> stringResource(R.string.lobo_jam_status_synced)
    JamMatchStatus.RESOLVING -> stringResource(R.string.lobo_jam_status_resolving)
    JamMatchStatus.UNAVAILABLE -> stringResource(R.string.lobo_jam_status_unavailable)
    JamMatchStatus.IDLE -> stringResource(R.string.lobo_jam_status_idle)
}

private fun matchStatusColor(status: JamMatchStatus): Color = when (status) {
    JamMatchStatus.SYNCED -> SyncedGreen
    JamMatchStatus.RESOLVING -> ResolvingAmber
    JamMatchStatus.UNAVAILABLE -> DestructiveRed
    JamMatchStatus.IDLE -> Color(0xFF9E9E9E)
}
