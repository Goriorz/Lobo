package com.music.spotui.social

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.myspoti.host.android.AppLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.TreeMap
import java.util.concurrent.TimeUnit

/**
 * Preferences & credentials for **Last.fm** and **ListenBrainz** scrobbling (inspired by BitChord).
 * Passwords are never stored: Last.fm login exchanges username/password once for a session key via
 * HTTPS `auth.getMobileSession`, and ListenBrainz uses a revocable user token.
 */
object ScrobblePref {
    private const val PREFS = "lobo_scrobble"

    var lastFmEnabled by mutableStateOf(false)
        private set
    var lastFmUser by mutableStateOf("")
        private set
    var lastFmSessionKey by mutableStateOf("")
        private set
    var lastFmApiKey by mutableStateOf("")
        private set
    var lastFmApiSecret by mutableStateOf("")
        private set

    var listenBrainzEnabled by mutableStateOf(false)
        private set
    var listenBrainzToken by mutableStateOf("")
        private set
    var listenBrainzUser by mutableStateOf("")
        private set

    var lastStatus by mutableStateOf("")
        internal set

    @Volatile private var loaded = false

    fun ensureLoaded(context: Context) {
        if (loaded) return
        loaded = true
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        lastFmEnabled = p.getBoolean("lfm_on", false)
        lastFmUser = p.getString("lfm_user", "").orEmpty()
        lastFmSessionKey = p.getString("lfm_sk", "").orEmpty()
        lastFmApiKey = p.getString("lfm_key", "").orEmpty()
        lastFmApiSecret = p.getString("lfm_secret", "").orEmpty()
        listenBrainzEnabled = p.getBoolean("lb_on", false)
        listenBrainzToken = p.getString("lb_token", "").orEmpty()
        listenBrainzUser = p.getString("lb_user", "").orEmpty()
    }

    fun setLastFmEnabled(context: Context, on: Boolean) {
        ensureLoaded(context)
        lastFmEnabled = on
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean("lfm_on", on).apply()
    }

    fun saveLastFmSession(context: Context, user: String, sessionKey: String, apiKey: String, apiSecret: String) {
        ensureLoaded(context)
        lastFmUser = user.trim()
        lastFmSessionKey = sessionKey.trim()
        lastFmApiKey = apiKey.trim()
        lastFmApiSecret = apiSecret.trim()
        lastFmEnabled = lastFmSessionKey.isNotBlank() && lastFmApiKey.isNotBlank() && lastFmApiSecret.isNotBlank()
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString("lfm_user", lastFmUser)
            .putString("lfm_sk", lastFmSessionKey)
            .putString("lfm_key", lastFmApiKey)
            .putString("lfm_secret", lastFmApiSecret)
            .putBoolean("lfm_on", lastFmEnabled)
            .apply()
    }

    fun clearLastFm(context: Context) {
        saveLastFmSession(context, "", "", "", "")
    }

    fun setListenBrainzEnabled(context: Context, on: Boolean) {
        ensureLoaded(context)
        listenBrainzEnabled = on
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean("lb_on", on).apply()
    }

    fun saveListenBrainzToken(context: Context, token: String, user: String = "") {
        ensureLoaded(context)
        listenBrainzToken = token.trim()
        listenBrainzUser = user.trim()
        listenBrainzEnabled = listenBrainzToken.isNotBlank()
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString("lb_token", listenBrainzToken)
            .putString("lb_user", listenBrainzUser)
            .putBoolean("lb_on", listenBrainzEnabled)
            .apply()
    }

    fun clearListenBrainz(context: Context) = saveListenBrainzToken(context, "", "")
}

/**
 * Pure-Kotlin scrobbling engine for **Last.fm** (API v2.0) and **ListenBrainz** (API v1).
 * Follows the official scrobble rule: sends "Now Playing" on track start and submits a scrobble
 * once listened for at least `min(50% of duration, 4 minutes)` (on tracks >= 30 s).
 */
object ScrobbleManager {
    private const val LASTFM_ENDPOINT = "https://ws.audioscrobbler.com/2.0/"
    private const val LISTENBRAINZ_SUBMIT = "https://api.listenbrainz.org/1/submit-listens"
    private const val LISTENBRAINZ_VALIDATE = "https://api.listenbrainz.org/1/validate-token"
    private const val MIN_TRACK_MS = 30_000L
    private const val MAX_SCROBBLE_WAIT_MS = 240_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .build()
    }

    private var currentKey = ""
    private var startedAtSec = 0L
    private var listenedMs = 0L
    private var lastTickMs = 0L
    private var scrobbledCurrent = false

    /** Computes standard Last.fm/ListenBrainz scrobble threshold in ms (pure, unit-testable). */
    internal fun scrobbleThresholdMs(durationMs: Long): Long? {
        if (durationMs < MIN_TRACK_MS) return null
        return minOf(durationMs / 2L, MAX_SCROBBLE_WAIT_MS)
    }

    /** Computes Last.fm `api_sig` MD5 hex digest over sorted parameters + shared secret (pure, unit-testable). */
    internal fun lastFmSignature(params: Map<String, String>, secret: String): String {
        val sorted = TreeMap<String, String>(params)
        val sb = StringBuilder()
        for ((k, v) in sorted) {
            if (k == "format" || k == "callback") continue
            sb.append(k).append(v)
        }
        sb.append(secret)
        val bytes = MessageDigest.getInstance("MD5").digest(sb.toString().toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    /** Signs in to Last.fm via HTTPS `auth.getMobileSession` and persists the session key. */
    suspend fun signInLastFm(
        context: Context,
        username: String,
        password: String,
        apiKey: String,
        apiSecret: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanUser = username.trim()
            val cleanKey = apiKey.trim()
            val cleanSecret = apiSecret.trim()
            require(cleanUser.isNotBlank() && password.isNotBlank()) { "Username & password required" }
            require(cleanKey.isNotBlank() && cleanSecret.isNotBlank()) { "Last.fm API Key & Secret required" }
            val params = mapOf(
                "method" to "auth.getMobileSession",
                "username" to cleanUser,
                "password" to password,
                "api_key" to cleanKey,
            )
            val sig = lastFmSignature(params, cleanSecret)
            val body = FormBody.Builder()
                .add("method", "auth.getMobileSession")
                .add("username", cleanUser)
                .add("password", password)
                .add("api_key", cleanKey)
                .add("api_sig", sig)
                .add("format", "json")
                .build()
            val req = Request.Builder().url(LASTFM_ENDPOINT).post(body).build()
            client.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                val obj = JSONObject(raw)
                val sess = obj.optJSONObject("session")
                    ?: error(obj.optString("message").ifBlank { "Last.fm auth failed (${res.code})" })
                val sk = sess.optString("key")
                val name = sess.optString("name", cleanUser)
                require(sk.isNotBlank()) { "Missing session key" }
                ScrobblePref.saveLastFmSession(context, name, sk, cleanKey, cleanSecret)
                ScrobblePref.lastStatus = "Last.fm signed in as $name"
                name
            }
        }
    }

    /** Validates and stores a ListenBrainz user token. */
    suspend fun validateAndSaveListenBrainz(context: Context, token: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = token.trim()
            require(clean.isNotBlank()) { "Token required" }
            val req = Request.Builder()
                .url(LISTENBRAINZ_VALIDATE)
                .header("Authorization", "Token $clean")
                .get()
                .build()
            client.newCall(req).execute().use { res ->
                val obj = JSONObject(res.body?.string().orEmpty())
                val valid = obj.optBoolean("valid", false)
                val user = obj.optString("user_name", "")
                if (!valid) error(obj.optString("message").ifBlank { "Invalid ListenBrainz token" })
                ScrobblePref.saveListenBrainzToken(context, clean, user)
                ScrobblePref.lastStatus = "ListenBrainz linked: $user"
                user
            }
        }
    }

    /** Called periodically (~every 2 s) by [SocialPlaybackBridge] with the live player state. */
    fun onPlaybackTick(
        title: String,
        artist: String,
        album: String,
        durationMs: Long,
        playing: Boolean,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        val anyEnabled = (ScrobblePref.lastFmEnabled && ScrobblePref.lastFmSessionKey.isNotBlank()) ||
            (ScrobblePref.listenBrainzEnabled && ScrobblePref.listenBrainzToken.isNotBlank())
        if (!anyEnabled) return
        if (title.isBlank() || artist.isBlank()) return

        val key = "$title|$artist|$album"
        if (key != currentKey) {
            currentKey = key
            startedAtSec = nowMs / 1000L
            listenedMs = 0L
            lastTickMs = nowMs
            scrobbledCurrent = false
            if (playing) {
                sendNowPlaying(title, artist, album, durationMs)
            }
            return
        }

        val dt = (nowMs - lastTickMs).coerceIn(0L, 5_000L)
        lastTickMs = nowMs
        if (!playing) return

        listenedMs += dt
        val threshold = scrobbleThresholdMs(durationMs) ?: return
        if (!scrobbledCurrent && listenedMs >= threshold) {
            scrobbledCurrent = true
            sendScrobble(title, artist, album, durationMs, startedAtSec)
        }
    }

    private fun sendNowPlaying(title: String, artist: String, album: String, durationMs: Long) {
        scope.launch {
            if (ScrobblePref.lastFmEnabled && ScrobblePref.lastFmSessionKey.isNotBlank()) {
                runCatching { postLastFmNowPlaying(title, artist, album, durationMs) }
                    .onFailure { AppLog.d("scrobble: last.fm nowPlaying failed: ${it.message}") }
            }
            if (ScrobblePref.listenBrainzEnabled && ScrobblePref.listenBrainzToken.isNotBlank()) {
                runCatching { postListenBrainz("playing_now", title, artist, album, durationMs, null) }
                    .onFailure { AppLog.d("scrobble: listenbrainz nowPlaying failed: ${it.message}") }
            }
        }
    }

    private fun sendScrobble(title: String, artist: String, album: String, durationMs: Long, tsSec: Long) {
        scope.launch {
            if (ScrobblePref.lastFmEnabled && ScrobblePref.lastFmSessionKey.isNotBlank()) {
                runCatching { postLastFmScrobble(title, artist, album, durationMs, tsSec) }
                    .onSuccess { ScrobblePref.lastStatus = "Scrobbled: $title" }
                    .onFailure { AppLog.d("scrobble: last.fm scrobble failed: ${it.message}") }
            }
            if (ScrobblePref.listenBrainzEnabled && ScrobblePref.listenBrainzToken.isNotBlank()) {
                runCatching { postListenBrainz("single", title, artist, album, durationMs, tsSec) }
                    .onSuccess { ScrobblePref.lastStatus = "Scrobbled: $title" }
                    .onFailure { AppLog.d("scrobble: listenbrainz scrobble failed: ${it.message}") }
            }
        }
    }

    private fun postLastFmNowPlaying(title: String, artist: String, album: String, durationMs: Long) {
        val params = LinkedHashMap<String, String>()
        params["method"] = "track.updateNowPlaying"
        params["artist"] = artist.substringBefore(',').trim().ifBlank { artist }
        params["track"] = title
        if (album.isNotBlank()) params["album"] = album
        if (durationMs > 0L) params["duration"] = (durationMs / 1000L).toString()
        params["api_key"] = ScrobblePref.lastFmApiKey
        params["sk"] = ScrobblePref.lastFmSessionKey
        postLastFmSigned(params)
    }

    private fun postLastFmScrobble(title: String, artist: String, album: String, durationMs: Long, tsSec: Long) {
        val params = LinkedHashMap<String, String>()
        params["method"] = "track.scrobble"
        params["artist"] = artist.substringBefore(',').trim().ifBlank { artist }
        params["track"] = title
        params["timestamp"] = tsSec.toString()
        if (album.isNotBlank()) params["album"] = album
        if (durationMs > 0L) params["duration"] = (durationMs / 1000L).toString()
        params["api_key"] = ScrobblePref.lastFmApiKey
        params["sk"] = ScrobblePref.lastFmSessionKey
        postLastFmSigned(params)
    }

    private fun postLastFmSigned(params: Map<String, String>) {
        val secret = ScrobblePref.lastFmApiSecret
        if (secret.isBlank()) return
        val sig = lastFmSignature(params, secret)
        val fb = FormBody.Builder()
        for ((k, v) in params) fb.add(k, v)
        fb.add("api_sig", sig)
        fb.add("format", "json")
        val req = Request.Builder().url(LASTFM_ENDPOINT).post(fb.build()).build()
        client.newCall(req).execute().use { /* consume */ }
    }

    private fun postListenBrainz(
        listenType: String,
        title: String,
        artist: String,
        album: String,
        durationMs: Long,
        tsSec: Long?,
    ) {
        val meta = JSONObject()
            .put("artist_name", artist)
            .put("track_name", title)
        if (album.isNotBlank()) meta.put("release_name", album)
        val extra = JSONObject()
            .put("media_player", "Lobo")
            .put("submission_client", "Lobo")
        if (durationMs > 0L) extra.put("duration_ms", durationMs)
        meta.put("additional_info", extra)

        val item = JSONObject().put("track_metadata", meta)
        if (tsSec != null) item.put("listened_at", tsSec)

        val payload = JSONObject()
            .put("listen_type", listenType)
            .put("payload", JSONArray().put(item))

        val req = Request.Builder()
            .url(LISTENBRAINZ_SUBMIT)
            .header("Authorization", "Token ${ScrobblePref.listenBrainzToken}")
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()
        client.newCall(req).execute().use { /* consume */ }
    }
}
