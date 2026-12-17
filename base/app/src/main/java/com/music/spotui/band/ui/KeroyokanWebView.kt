package com.music.spotui.band.ui

import android.annotation.SuppressLint
import android.net.Uri
import android.view.ViewGroup
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.lobo.band.KeroyokanManifestBuilder
import com.music.spotui.band.LoboBandManager
import com.music.spotui.di.Graph
import com.music.spotui.di.SongPlayer
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.io.File
import java.util.concurrent.TimeUnit

const val KEROYOKAN_BAND_URL = "https://band.keroyokan.com/"
private const val KEROYOKAN_HOST = "band.keroyokan.com"

private val keroyokanHttp: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
}

/**
 * Live WebView embedding **BS-01 BANDSYNC** (`https://band.keroyokan.com`) inside Lobo's Band tab.
 *
 * - Always loads the live website so every upstream update made to `band.keroyokan.com` appears
 *   automatically inside Lobo without updating the `.apk`.
 * - Bridges Lobo's prepared songs (`slug = lobo-<id>`) directly into `BS-01 BANDSYNC`'s own
 *   `/api/songs`, `/api/songs/{slug}/manifest`, and `/api/songs/{slug}/chunk/{pct}/{stem}/{idx}`
 *   endpoints so any song sent via **"Masukkan ke Lobo Band"** shows up natively in `TRACKS` and
 *   plays through BS-01 BANDSYNC's IEM knobs, waveform, click, and count-in.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun KeroyokanBandWebView(
    tokens: BandVisualTokens,
    reloadToken: Int,
    libraryVersion: Long,
    modifier: Modifier = Modifier,
) {
    var loadProgress by remember { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var pendingFileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }

    val fileChooserLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        pendingFileCallback?.onReceiveValue(if (uris.isEmpty()) null else uris.toTypedArray())
        pendingFileCallback = null
    }

    // Manual reload trigger from top bar
    LaunchedEffect(reloadToken) {
        if (reloadToken > 0) {
            webViewRef?.reload()
        }
    }

    // Auto-refresh BS-01 BANDSYNC track index whenever Lobo finishes preparing a new song!
    LaunchedEffect(libraryVersion) {
        if (libraryVersion > 0L) {
            val wv = webViewRef ?: return@LaunchedEffect
            val js = """
                (function() {
                  try {
                    if (window.caches) { caches.delete('bandsync-audio-v1'); }
                    var btns = Array.prototype.slice.call(document.querySelectorAll('button'));
                    var ref = btns.find(function(b) {
                      var t = ((b.getAttribute('title') || '') + ' ' + (b.getAttribute('aria-label') || '') + ' ' + (b.textContent || '')).toLowerCase();
                      return t.indexOf('refresh') !== -1 || t.indexOf('reload') !== -1;
                    });
                    if (ref) { ref.click(); return 'clicked'; }
                  } catch (e) {}
                  return 'none';
                })();
            """.trimIndent()
            wv.evaluateJavascript(js) { res ->
                if (res == null || res.contains("none")) {
                    // On entry screen or if refresh button isn't mounted yet, reload cleanly to pull new /api/songs.
                    wv.reload()
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            pendingFileCallback?.onReceiveValue(null)
            pendingFileCallback = null
            runCatching {
                webViewRef?.stopLoading()
                webViewRef?.destroy()
            }
            webViewRef = null
        }
    }

    Box(modifier = modifier.fillMaxSize().background(Color(0xFF090A0B))) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    setBackgroundColor(android.graphics.Color.parseColor("#090a0b"))

                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        databaseEnabled = true
                        mediaPlaybackRequiresUserGesture = false
                        mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        useWideViewPort = true
                        loadWithOverviewMode = true
                        builtInZoomControls = false
                        displayZoomControls = false
                        allowFileAccess = false
                        allowContentAccess = true
                        cacheMode = WebSettings.LOAD_DEFAULT
                    }

                    webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): WebResourceResponse? {
                            val req = request ?: return null
                            if (!req.method.equals("GET", ignoreCase = true)) return null
                            val uri = req.url ?: return null
                            if (!uri.host.equals(KEROYOKAN_HOST, ignoreCase = true)) return null
                            return interceptBandSyncApi(uri)
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            // Default BS-01 BANDSYNC to STAGE dark theme to blend with Lobo's Classic & Immersive look
                            // (only if user hasn't picked a theme preference yet).
                            view?.evaluateJavascript(
                                """
                                (function() {
                                  try {
                                    if (!localStorage.getItem('bandsync_theme_v1')) {
                                      localStorage.setItem('bandsync_theme_v1', 'dark');
                                      document.documentElement.dataset.theme = 'dark';
                                    }
                                  } catch (e) {}
                                })();
                                """.trimIndent(),
                                null,
                            )
                        }
                    }

                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                            loadProgress = newProgress
                        }

                        override fun onPermissionRequest(request: PermissionRequest?) {
                            // Grant standard Web Audio / media capture requests from band.keroyokan.com only.
                            val req = request ?: return
                            if (req.origin?.host.equals(KEROYOKAN_HOST, ignoreCase = true)) {
                                runCatching { req.grant(req.resources) }
                            } else {
                                req.deny()
                            }
                        }

                        override fun onShowFileChooser(
                            webView: WebView?,
                            filePathCallback: ValueCallback<Array<Uri>>?,
                            fileChooserParams: FileChooserParams?,
                        ): Boolean {
                            pendingFileCallback?.onReceiveValue(null)
                            pendingFileCallback = filePathCallback
                            val accept = fileChooserParams?.acceptTypes?.filter { it.isNotBlank() }
                                ?.ifEmpty { listOf("audio/*", "*/*") }
                                ?: listOf("audio/*", "*/*")
                            runCatching {
                                fileChooserLauncher.launch(accept.toTypedArray())
                            }.onFailure {
                                pendingFileCallback?.onReceiveValue(null)
                                pendingFileCallback = null
                            }
                            return true
                        }
                    }

                    // Pause Lobo's normal player when interacting with BS-01 BANDSYNC so audio doesn't clash
                    setOnTouchListener { _, _ ->
                        if (Graph.currentSongState.playingState.value) {
                            runCatching { SongPlayer.pause(by = "lobo band web") }
                        }
                        false
                    }

                    webViewRef = this
                    loadUrl(KEROYOKAN_BAND_URL)
                }
            },
        )

        if (loadProgress in 1..99) {
            LinearProgressIndicator(
                progress = { loadProgress / 100f },
                color = tokens.accent,
                trackColor = Color.Transparent,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .align(Alignment.TopCenter),
            )
        }
    }
}

private fun interceptBandSyncApi(uri: Uri): WebResourceResponse? {
    val path = uri.path.orEmpty().trimEnd('/')
    val corsHeaders = mapOf(
        "Access-Control-Allow-Origin" to "*",
        "Cache-Control" to "no-store",
    )

    // 1. GET /api/songs -> merge live cloud songs with Lobo's prepared multitrack songs!
    if (path == "/api/songs") {
        val loboSongs = LoboBandManager.state.value.keroyokanSongs
        if (loboSongs.isEmpty()) return null // zero overhead when user hasn't imported any Lobo songs yet
        val cloudJson = fetchCloudSongsJson(uri.toString())
        val merged = KeroyokanManifestBuilder.mergeSongsIndexJson(cloudJson, loboSongs)
        val bytes = merged.toByteArray(Charsets.UTF_8)
        return WebResourceResponse(
            "application/json",
            "utf-8",
            200,
            "OK",
            corsHeaders,
            ByteArrayInputStream(bytes),
        )
    }

    // 2. GET /api/songs/{slug}/manifest -> serve Lobo song manifest
    if (path.startsWith("/api/songs/") && path.endsWith("/manifest")) {
        val segs = uri.pathSegments
        if (segs.size == 4 && segs[0] == "api" && segs[1] == "songs" && segs[3] == "manifest") {
            val slug = segs[2]
            if (!KeroyokanManifestBuilder.isLoboSlug(slug)) return null
            val song = LoboBandManager.findKeroyokanSong(slug) ?: return notFoundJson(corsHeaders)
            val manifest = KeroyokanManifestBuilder.buildSongManifestJson(song)
            return WebResourceResponse(
                "application/json",
                "utf-8",
                200,
                "OK",
                corsHeaders,
                ByteArrayInputStream(manifest.toByteArray(Charsets.UTF_8)),
            )
        }
    }

    // 3. GET /api/songs/{slug}/chunk/{tempoPct}/{stemId}/{chunkIndex} -> stream exact 15s WAV slice
    if (path.startsWith("/api/songs/") && path.contains("/chunk/")) {
        val segs = uri.pathSegments
        // ["api", "songs", slug, "chunk", tempoPct, stemId, chunkIndex]
        if (segs.size == 7 && segs[0] == "api" && segs[1] == "songs" && segs[3] == "chunk") {
            val slug = segs[2]
            if (!KeroyokanManifestBuilder.isLoboSlug(slug)) return null
            val stemId = segs[5]
            val chunkIndex = segs[6].toIntOrNull() ?: return notFoundJson(corsHeaders)
            val song = LoboBandManager.findKeroyokanSong(slug) ?: return notFoundJson(corsHeaders)
            val wavFile = KeroyokanManifestBuilder.stemFileFor(File(song.stemsDirPath), stemId)
            if (!wavFile.isFile) return notFoundJson(corsHeaders)
            val chunkBytes = runCatching {
                KeroyokanManifestBuilder.sliceWavChunkBytes(wavFile, chunkIndex)
            }.getOrNull() ?: return notFoundJson(corsHeaders)
            return WebResourceResponse(
                "audio/wav",
                null,
                200,
                "OK",
                corsHeaders + ("Content-Length" to chunkBytes.size.toString()),
                ByteArrayInputStream(chunkBytes),
            )
        }
    }

    return null
}

private fun fetchCloudSongsJson(url: String): String? {
    return runCatching {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "Lobo-Band/1.0 (+https://github.com/Goriorz/Lobo)")
            .build()
        keroyokanHttp.newCall(req).execute().use { resp ->
            if (resp.isSuccessful) resp.body.string() else null
        }
    }.getOrNull()
}

private fun notFoundJson(headers: Map<String, String>): WebResourceResponse =
    WebResourceResponse(
        "application/json",
        "utf-8",
        404,
        "Not Found",
        headers,
        ByteArrayInputStream("""{"error":"not_found"}""".toByteArray(Charsets.UTF_8)),
    )
