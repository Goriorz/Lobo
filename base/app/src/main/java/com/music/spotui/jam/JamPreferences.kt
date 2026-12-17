package com.music.spotui.jam

import android.content.Context
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.myspoti.engine.BuildConfig
import java.util.UUID

/**
 * Per-device Lobo Jam settings: display name, Online WebSocket relay server URL,
 * drift synchronization toggle, and stable local member id.
 *
 * Stored in `lobo_jam_device` so `:pass` setup transfers keep each device's own member id.
 */
object JamPreferences {
    private const val PREF_FILE = "lobo_jam_device"
    private const val KEY_MEMBER_ID = "member_id"
    private const val KEY_DISPLAY_NAME = "display_name"
    private const val KEY_RELAY_URL = "relay_url"
    private const val KEY_DRIFT_SYNC = "drift_sync"

    var displayName by mutableStateOf("")
        private set

    var relayUrl by mutableStateOf("")
        private set

    var driftSyncEnabled by mutableStateOf(true)
        private set

    @Volatile
    var memberId: String = ""
        private set

    fun init(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)
        val savedId = prefs.getString(KEY_MEMBER_ID, null)?.takeIf { it.isNotBlank() }
        memberId = savedId ?: UUID.randomUUID().toString().also {
            prefs.edit().putString(KEY_MEMBER_ID, it).apply()
        }
        val defaultName = Build.MODEL.orEmpty().trim().ifBlank { "Lobo User" }
        displayName = prefs.getString(KEY_DISPLAY_NAME, null)?.trim()?.ifBlank { defaultName } ?: defaultName
        val defaultRelay = BuildConfig.LOBO_JAM_RELAY_URL.trim()
        relayUrl = prefs.getString(KEY_RELAY_URL, null)?.trim().orEmpty().ifBlank { defaultRelay }
        driftSyncEnabled = prefs.getBoolean(KEY_DRIFT_SYNC, true)
    }

    fun setDisplayName(context: Context, name: String) {
        val clean = name.trim().take(40).ifBlank { Build.MODEL.orEmpty().ifBlank { "Lobo User" } }
        displayName = clean
        context.applicationContext.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)
            .edit().putString(KEY_DISPLAY_NAME, clean).apply()
    }

    fun setRelayUrl(context: Context, url: String) {
        val clean = url.trim()
        relayUrl = clean
        context.applicationContext.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)
            .edit().putString(KEY_RELAY_URL, clean).apply()
    }

    fun setDriftSyncEnabled(context: Context, enabled: Boolean) {
        driftSyncEnabled = enabled
        context.applicationContext.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_DRIFT_SYNC, enabled).apply()
    }
}
