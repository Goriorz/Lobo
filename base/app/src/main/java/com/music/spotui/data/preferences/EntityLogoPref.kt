package com.music.spotui.data.preferences

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.music.spotui.di.Graph

/**
 * Built-in artist and album logo resolution in headers (both Classic and Immersive looks).
 * Enabled by default; users can disable it in Display settings to always show plain text headings.
 */
object EntityLogoPref {
    private const val PREF = "settings_prefs"
    private const val KEY = "entity_logos"

    var enabled by mutableStateOf(prefs(Graph.app).getBoolean(KEY, true))
        private set

    fun set(context: Context, value: Boolean) {
        enabled = value
        prefs(context).edit().putBoolean(KEY, value).apply()
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
}
