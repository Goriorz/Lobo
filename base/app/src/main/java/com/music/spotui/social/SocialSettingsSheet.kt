package com.music.spotui.social

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.spotui.ui.components.LookSheet
import com.music.spotui.ui.kinetic.Kinetic
import com.music.spotui.ui.kinetic.KineticToggle
import com.music.spotui.ui.look.SpatialParallaxPref
import com.music.spotui.ui.navigation.isKinetic
import com.music.spotui.ui.theme.AppAccent
import com.music.spotui.ui.theme.AppMuted
import com.music.spotui.ui.theme.AppText
import com.music.spotui.ui.theme.tone
import kotlinx.coroutines.launch

/**
 * Reusable Compose helper that cleanly requests `CAMERA` permission on-demand whenever the user
 * flips **Face Tracking 3D Parallax** ON (in Kinetic 3D, Immersive, or Classic Settings).
 */
@Composable
fun rememberFaceTrackingToggle(): (Boolean) -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            SpatialParallaxPref.setFaceTracking(context, true)
            Toast.makeText(context, "Face Tracking 3D Parallax ON", Toast.LENGTH_SHORT).show()
        } else {
            SpatialParallaxPref.setFaceTracking(context, false)
            Toast.makeText(context, "Camera permission is needed for Face Tracking 3D", Toast.LENGTH_SHORT).show()
        }
    }
    return remember(context, launcher) {
        { wantOn: Boolean ->
            if (!wantOn) {
                SpatialParallaxPref.setFaceTracking(context, false)
            } else if (SpatialParallaxPref.hasCameraPermission(context)) {
                SpatialParallaxPref.setFaceTracking(context, true)
            } else {
                launcher.launch(Manifest.permission.CAMERA)
            }
        }
    }
}

/** One-line summary shown on Settings rows for Discord RPC & Scrobbling. */
@Composable
fun socialIntegrationsSummary(): String {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) {
        DiscordRpcPref.ensureLoaded(ctx)
        ScrobblePref.ensureLoaded(ctx)
    }
    val active = buildList {
        if (DiscordRpcPref.enabled && DiscordRpcPref.token.isNotBlank()) add("Discord")
        if (ScrobblePref.lastFmEnabled && ScrobblePref.lastFmSessionKey.isNotBlank()) add("Last.fm")
        if (ScrobblePref.listenBrainzEnabled && ScrobblePref.listenBrainzToken.isNotBlank()) add("ListenBrainz")
    }
    return if (active.isEmpty()) "Discord RPC · Last.fm · ListenBrainz" else "Active: ${active.joinToString(" · ")}"
}

/**
 * Unified modal sheet for **Discord Rich Presence**, **Last.fm**, and **ListenBrainz** scrobbling.
 * Adapts automatically across Classic, Immersive Glass, and Kinetic 3D via [LookSheet].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SocialIntegrationsSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val kinetic = isKinetic()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    LaunchedEffect(Unit) {
        DiscordRpcPref.ensureLoaded(context)
        ScrobblePref.ensureLoaded(context)
    }

    var discordToken by remember(DiscordRpcPref.token) { mutableStateOf(DiscordRpcPref.token) }
    var lfmUser by remember { mutableStateOf(ScrobblePref.lastFmUser) }
    var lfmPass by remember { mutableStateOf("") }
    var lfmApiKey by remember { mutableStateOf(ScrobblePref.lastFmApiKey) }
    var lfmApiSecret by remember { mutableStateOf(ScrobblePref.lastFmApiSecret) }
    var lfmBusy by remember { mutableStateOf(false) }

    var lbToken by remember(ScrobblePref.listenBrainzToken) { mutableStateOf(ScrobblePref.listenBrainzToken) }
    var lbBusy by remember { mutableStateOf(false) }

    val cardBg = if (kinetic) Kinetic.Surface else tone(0xFF282828)

    fun Modifier.sectionCard(): Modifier = this
        .fillMaxWidth()
        .clip(RoundedCornerShape(16.dp))
        .background(cardBg)
        .then(if (kinetic) Modifier.border(1.dp, Kinetic.StrongBorder, RoundedCornerShape(16.dp)) else Modifier)
        .padding(14.dp)

    LookSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = tone(0xFF222222)) {
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(
                "Discord RPC & Scrobbling",
                color = AppText,
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
            )
            if (ScrobblePref.lastStatus.isNotBlank()) {
                Text(ScrobblePref.lastStatus, color = AppAccent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }

            // ── 1. Discord Rich Presence ──
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.sectionCard()) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.Headphones, contentDescription = null, tint = AppAccent, modifier = Modifier.size(22.dp))
                    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                        Text("Discord Rich Presence", color = AppText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("Status: ${DiscordRpcPref.statusText}", color = AppMuted, fontSize = 12.sp)
                    }
                    if (kinetic) {
                        KineticToggle(checked = DiscordRpcPref.enabled, onCheckedChange = { DiscordRpcPref.setEnabled(context, it) })
                    } else {
                        Switch(checked = DiscordRpcPref.enabled, onCheckedChange = { DiscordRpcPref.setEnabled(context, it) })
                    }
                }
                OutlinedTextField(
                    value = discordToken,
                    onValueChange = { discordToken = it },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    label = { Text("Discord User Token", fontSize = 12.sp) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Show live song progress", color = AppMuted, fontSize = 12.sp)
                    if (kinetic) {
                        KineticToggle(checked = DiscordRpcPref.showTimestamps, onCheckedChange = { DiscordRpcPref.setShowTimestamps(context, it) })
                    } else {
                        Switch(checked = DiscordRpcPref.showTimestamps, onCheckedChange = { DiscordRpcPref.setShowTimestamps(context, it) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SocialActionButton("Save Token", accent = true, kinetic = kinetic) {
                        DiscordRpcPref.setToken(context, discordToken)
                        if (discordToken.isNotBlank()) DiscordRpcPref.setEnabled(context, true)
                        Toast.makeText(context, "Discord RPC token saved", Toast.LENGTH_SHORT).show()
                    }
                    if (DiscordRpcPref.token.isNotBlank()) {
                        SocialActionButton("Clear", accent = false, kinetic = kinetic) {
                            discordToken = ""
                            DiscordRpcPref.setToken(context, "")
                            DiscordRpcPref.setEnabled(context, false)
                        }
                    }
                }
            }

            // ── 2. ListenBrainz Scrobbling ──
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.sectionCard()) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = AppAccent, modifier = Modifier.size(22.dp))
                    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                        Text("ListenBrainz", color = AppText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        val lbSub = if (ScrobblePref.listenBrainzUser.isNotBlank()) "Linked: ${ScrobblePref.listenBrainzUser}" else "Paste token from listenbrainz.org/settings"
                        Text(lbSub, color = AppMuted, fontSize = 12.sp)
                    }
                    if (kinetic) {
                        KineticToggle(checked = ScrobblePref.listenBrainzEnabled, onCheckedChange = { ScrobblePref.setListenBrainzEnabled(context, it) })
                    } else {
                        Switch(checked = ScrobblePref.listenBrainzEnabled, onCheckedChange = { ScrobblePref.setListenBrainzEnabled(context, it) })
                    }
                }
                OutlinedTextField(
                    value = lbToken,
                    onValueChange = { lbToken = it },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    label = { Text("ListenBrainz User Token", fontSize = 12.sp) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SocialActionButton(if (lbBusy) "Checking…" else "Verify & Link", accent = true, kinetic = kinetic) {
                        if (lbBusy) return@SocialActionButton
                        lbBusy = true
                        scope.launch {
                            val res = ScrobbleManager.validateAndSaveListenBrainz(context, lbToken)
                            lbBusy = false
                            val msg = res.fold(
                                onSuccess = { "ListenBrainz linked: $it" },
                                onFailure = { it.message ?: "Validation failed" },
                            )
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    }
                    if (ScrobblePref.listenBrainzToken.isNotBlank()) {
                        SocialActionButton("Unlink", accent = false, kinetic = kinetic) {
                            lbToken = ""
                            ScrobblePref.clearListenBrainz(context)
                        }
                    }
                }
            }

            // ── 3. Last.fm Scrobbling ──
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.sectionCard()) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.Link, contentDescription = null, tint = AppAccent, modifier = Modifier.size(22.dp))
                    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                        Text("Last.fm Scrobbling", color = AppText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        val lfmSub = if (ScrobblePref.lastFmSessionKey.isNotBlank()) {
                            "Signed in as ${ScrobblePref.lastFmUser.ifBlank { "Last.fm user" }}"
                        } else {
                            "Sign in with your Last.fm account & API key (last.fm/api)"
                        }
                        Text(lfmSub, color = AppMuted, fontSize = 12.sp)
                    }
                    if (kinetic) {
                        KineticToggle(checked = ScrobblePref.lastFmEnabled, onCheckedChange = { ScrobblePref.setLastFmEnabled(context, it) })
                    } else {
                        Switch(checked = ScrobblePref.lastFmEnabled, onCheckedChange = { ScrobblePref.setLastFmEnabled(context, it) })
                    }
                }
                if (ScrobblePref.lastFmSessionKey.isBlank()) {
                    OutlinedTextField(
                        value = lfmUser, onValueChange = { lfmUser = it }, singleLine = true,
                        label = { Text("Last.fm Username", fontSize = 12.sp) }, modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = lfmPass, onValueChange = { lfmPass = it }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        label = { Text("Password (used once, never saved)", fontSize = 12.sp) }, modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = lfmApiKey, onValueChange = { lfmApiKey = it }, singleLine = true,
                        label = { Text("Last.fm API Key", fontSize = 12.sp) }, modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = lfmApiSecret, onValueChange = { lfmApiSecret = it }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        label = { Text("Last.fm Shared Secret", fontSize = 12.sp) }, modifier = Modifier.fillMaxWidth(),
                    )
                    SocialActionButton(if (lfmBusy) "Signing in…" else "Sign in to Last.fm", accent = true, kinetic = kinetic) {
                        if (lfmBusy) return@SocialActionButton
                        lfmBusy = true
                        scope.launch {
                            val res = ScrobbleManager.signInLastFm(context, lfmUser, lfmPass, lfmApiKey, lfmApiSecret)
                            lfmBusy = false
                            lfmPass = ""
                            val msg = res.fold(
                                onSuccess = { "Last.fm signed in as $it" },
                                onFailure = { it.message ?: "Last.fm sign-in failed" },
                            )
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    }
                } else {
                    SocialActionButton("Sign out Last.fm", accent = false, kinetic = kinetic) {
                        ScrobblePref.clearLastFm(context)
                        Toast.makeText(context, "Last.fm disconnected", Toast.LENGTH_SHORT).show()
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                Text("Done", color = AppAccent, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SocialActionButton(
    label: String,
    accent: Boolean,
    kinetic: Boolean,
    onClick: () -> Unit,
) {
    val bg = when {
        accent && kinetic -> Kinetic.Accent
        accent -> AppAccent
        kinetic -> Kinetic.SurfaceRaised
        else -> Color.White.copy(alpha = 0.12f)
    }
    val fg = if (accent) (if (kinetic) Kinetic.PillActiveFg else Color.Black) else AppText
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .then(if (kinetic && !accent) Modifier.border(1.dp, Kinetic.StrongBorder, RoundedCornerShape(50)) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
    ) {
        Text(label, color = fg, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}
