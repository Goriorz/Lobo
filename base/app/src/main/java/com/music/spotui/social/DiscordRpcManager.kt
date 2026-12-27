package com.music.spotui.social

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.myspoti.host.android.AppLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Preferences & live status for **Discord Rich Presence** on Android (inspired by BitChord).
 * Connects directly to Discord Gateway v10 over TLS WebSocket using the user's Discord token
 * (stored privately in app SharedPreferences) and publishes live "Listening to Lobo" presence
 * with track title, artist, album, and live playback timestamps.
 */
object DiscordRpcPref {
    private const val PREFS = "lobo_discord_rpc"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_TOKEN = "token"
    private const val KEY_TIMESTAMPS = "timestamps"

    var enabled by mutableStateOf(false)
        private set
    var token by mutableStateOf("")
        private set
    var showTimestamps by mutableStateOf(true)
        private set
    var statusText by mutableStateOf("Off")
        internal set

    @Volatile private var loaded = false

    fun ensureLoaded(context: Context) {
        if (loaded) return
        loaded = true
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        enabled = p.getBoolean(KEY_ENABLED, false)
        token = p.getString(KEY_TOKEN, "").orEmpty()
        showTimestamps = p.getBoolean(KEY_TIMESTAMPS, true)
        statusText = if (enabled && token.isNotBlank()) "Connecting…" else "Off"
    }

    fun setEnabled(context: Context, on: Boolean) {
        ensureLoaded(context)
        enabled = on
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ENABLED, on).apply()
        if (!on) {
            statusText = "Off"
            DiscordRpcManager.disconnect()
        } else {
            DiscordRpcManager.reconnectIfNeeded()
        }
    }

    fun setToken(context: Context, rawToken: String) {
        ensureLoaded(context)
        val clean = rawToken.trim().removePrefix("\"").removeSuffix("\"")
        token = clean
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_TOKEN, clean).apply()
        if (enabled) {
            DiscordRpcManager.disconnect()
            DiscordRpcManager.reconnectIfNeeded()
        }
    }

    fun setShowTimestamps(context: Context, on: Boolean) {
        ensureLoaded(context)
        showTimestamps = on
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_TIMESTAMPS, on).apply()
        DiscordRpcManager.resendLast()
    }
}

/**
 * Pure-Kotlin OkHttp WebSocket Discord Gateway v10 Rich Presence client for Android.
 */
object DiscordRpcManager {
    private const val GATEWAY_URL = "wss://gateway.discord.gg/?v=10&encoding=json"
    private const val LOBO_APP_ID = "1311358479521943662"

    data class TrackSnapshot(
        val title: String,
        val artist: String,
        val album: String,
        val coverUrl: String,
        val playing: Boolean,
        val positionMs: Long,
        val durationMs: Long,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .pingInterval(30, TimeUnit.SECONDS)
            .build()
    }

    @Volatile private var ws: WebSocket? = null
    @Volatile private var connected = false
    @Volatile private var connecting = false
    @Volatile private var lastSeq: Int? = null
    @Volatile private var lastSnapshot: TrackSnapshot? = null
    @Volatile private var lastSentKey: String = ""
    private var heartbeatJob: Job? = null
    private var reconnectJob: Job? = null

    fun updateTrack(snapshot: TrackSnapshot?) {
        lastSnapshot = snapshot
        if (!DiscordRpcPref.enabled || DiscordRpcPref.token.isBlank()) {
            if (ws != null) disconnect()
            return
        }
        if (!connected && !connecting) {
            connect()
            return
        }
        sendPresence(snapshot)
    }

    fun resendLast() {
        lastSentKey = ""
        if (connected) sendPresence(lastSnapshot)
    }

    fun reconnectIfNeeded() {
        if (!DiscordRpcPref.enabled || DiscordRpcPref.token.isBlank()) return
        if (!connected && !connecting) connect()
    }

    fun disconnect() {
        reconnectJob?.cancel()
        reconnectJob = null
        heartbeatJob?.cancel()
        heartbeatJob = null
        connected = false
        connecting = false
        lastSentKey = ""
        val cur = ws
        ws = null
        runCatching { cur?.close(1000, "disabled") }
        if (!DiscordRpcPref.enabled) DiscordRpcPref.statusText = "Off"
    }

    private fun connect() {
        val tok = DiscordRpcPref.token
        if (tok.isBlank()) {
            DiscordRpcPref.statusText = "Token needed"
            return
        }
        connecting = true
        DiscordRpcPref.statusText = "Connecting…"
        val req = Request.Builder().url(GATEWAY_URL).build()
        ws = client.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                AppLog.d("discord-rpc: gateway socket open")
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                runCatching { handleGatewayPayload(webSocket, JSONObject(text)) }
                    .onFailure { AppLog.d("discord-rpc: parse error: ${it.message}") }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                onSocketEnded(webSocket, code)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                AppLog.d("discord-rpc: socket failed: ${t.message}")
                onSocketEnded(webSocket, response?.code ?: 0)
            }
        })
    }

    private fun onSocketEnded(socket: WebSocket, code: Int) {
        if (ws !== socket) return
        heartbeatJob?.cancel()
        heartbeatJob = null
        ws = null
        connected = false
        connecting = false
        if (code == 4004) {
            DiscordRpcPref.statusText = "Invalid Token"
            return
        }
        if (DiscordRpcPref.enabled && DiscordRpcPref.token.isNotBlank()) {
            DiscordRpcPref.statusText = "Reconnecting…"
            scheduleReconnect()
        } else {
            DiscordRpcPref.statusText = "Off"
        }
    }

    private fun scheduleReconnect() {
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(8_000L)
            if (DiscordRpcPref.enabled && DiscordRpcPref.token.isNotBlank() && !connected && !connecting) {
                connect()
            }
        }
    }

    private fun handleGatewayPayload(socket: WebSocket, msg: JSONObject) {
        if (!msg.isNull("s")) lastSeq = msg.optInt("s")
        when (msg.optInt("op", -1)) {
            10 -> { // HELLO
                val interval = msg.optJSONObject("d")?.optLong("heartbeat_interval", 41250L) ?: 41250L
                startHeartbeat(socket, interval.coerceAtLeast(10_000L))
                sendIdentify(socket)
            }
            0 -> { // DISPATCH
                if (msg.optString("t") == "READY") {
                    connected = true
                    connecting = false
                    DiscordRpcPref.statusText = "Connected"
                    lastSentKey = ""
                    sendPresence(lastSnapshot)
                }
            }
            7 -> { // RECONNECT
                runCatching { socket.close(1012, "reconnect") }
            }
            9 -> { // INVALID SESSION
                connected = false
                runCatching { socket.close(1000, "invalid session") }
            }
        }
    }

    private fun startHeartbeat(socket: WebSocket, intervalMs: Long) {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (isActive && ws === socket) {
                val payload = JSONObject().put("op", 1).put("d", lastSeq ?: JSONObject.NULL)
                runCatching { socket.send(payload.toString()) }
                delay(intervalMs)
            }
        }
    }

    private fun sendIdentify(socket: WebSocket) {
        val props = JSONObject()
            .put("os", "Android")
            .put("browser", "Discord Android")
            .put("device", "Lobo")
        val d = JSONObject()
            .put("token", DiscordRpcPref.token)
            .put("capabilities", 65)
            .put("properties", props)
            .put("presence", JSONObject().put("status", "online").put("since", 0).put("activities", JSONArray()).put("afk", false))
        val payload = JSONObject().put("op", 2).put("d", d)
        runCatching { socket.send(payload.toString()) }
    }

    private fun sendPresence(s: TrackSnapshot?) {
        val socket = ws ?: return
        if (!connected) return
        val active = s != null && s.playing && s.title.isNotBlank()
        val key = if (!active) "IDLE" else "${s!!.title}|${s.artist}|${s.album}|${DiscordRpcPref.showTimestamps}|${s.positionMs / 15_000}"
        if (key == lastSentKey) return
        lastSentKey = key

        val activities = JSONArray()
        if (active && s != null) {
            val activity = JSONObject()
                .put("name", "Lobo")
                .put("type", 2) // LISTENING
                .put("application_id", LOBO_APP_ID)
                .put("details", s.title.take(128))
                .put("state", s.artist.ifBlank { "Lobo Music" }.take(128))
            if (DiscordRpcPref.showTimestamps && s.durationMs > 0L) {
                val now = System.currentTimeMillis()
                val start = (now - s.positionMs.coerceAtLeast(0L)).coerceAtLeast(0L)
                val end = start + s.durationMs
                activity.put("timestamps", JSONObject().put("start", start).put("end", end))
            }
            val assets = JSONObject()
                .put("large_text", s.album.ifBlank { "Listening on Lobo" }.take(128))
            activity.put("assets", assets)
            activities.put(activity)
            DiscordRpcPref.statusText = "Playing: ${s.title.take(26)}"
        } else {
            DiscordRpcPref.statusText = "Connected (Idle)"
        }

        val presence = JSONObject()
            .put("since", JSONObject.NULL)
            .put("activities", activities)
            .put("status", "online")
            .put("afk", false)
        val payload = JSONObject().put("op", 3).put("d", presence)
        runCatching { socket.send(payload.toString()) }
    }
}
