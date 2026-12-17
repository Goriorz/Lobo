package com.music.spotui.jam

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lobo.jam.JamInvite
import app.lobo.jam.JamTransportMode
import app.myspoti.engine.R
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Handles `lobo://jam?...` deep links opened from messages, browsers, or camera QR scanners.
 * Always asks confirmation before joining a room (just like [com.music.spotui.pass.PassLinks]).
 */
object LoboJamLinks {
    val pending = MutableStateFlow<JamInvite?>(null)

    fun offer(context: Context, link: String): Boolean {
        if (!JamInvite.isLoboJamLink(link)) return false
        val parsed = JamInvite.parse(link, defaultRelayUrl = JamPreferences.relayUrl)
        if (parsed == null) {
            Toast.makeText(context, R.string.lobo_jam_invalid_invite, Toast.LENGTH_LONG).show()
            return true
        }
        pending.value = parsed
        return true
    }
}

/** Confirmation dialog shown over the app when a `lobo://jam` invite link is opened. */
@Composable
fun LoboJamLinkHost() {
    val invite by LoboJamLinks.pending.collectAsState()
    val context = LocalContext.current
    val current = invite ?: return
    val dismiss = { LoboJamLinks.pending.compareAndSet(current, null); Unit }

    AlertDialog(
        onDismissRequest = dismiss,
        title = {
            Text(
                stringResource(
                    R.string.lobo_jam_link_join_title,
                    current.roomName.ifBlank { current.roomCode },
                ),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.lobo_jam_link_join_detail, current.roomCode))
                val subtitle = if (current.mode == JamTransportMode.LAN) {
                    "${stringResource(R.string.lobo_jam_mode_lan)} · ${current.host}:${current.port}"
                } else {
                    "${stringResource(R.string.lobo_jam_mode_online)} · ${current.relayUrl.ifBlank { stringResource(R.string.lobo_jam_relay_not_set) }}"
                }
                Text(subtitle, fontSize = 13.sp, color = Color.Gray)
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    dismiss()
                    LoboJamManager.joinRoom(context, current)
                    LoboJamManager.openSheet()
                },
            ) {
                Text(stringResource(R.string.lobo_jam_join_action))
            }
        },
        dismissButton = {
            TextButton(onClick = dismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    )
}
