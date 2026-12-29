package app.lobo.desktop

import app.lobo.jam.JamPermissionMode
import app.myspoti.api.Album
import app.myspoti.api.Artist
import app.myspoti.api.HomeFilter
import app.myspoti.api.Image
import app.myspoti.api.LibraryFilter
import app.myspoti.api.MediaCard
import app.myspoti.api.MediaKind
import app.myspoti.api.NowPlaying
import app.myspoti.api.PlayerState
import app.myspoti.api.Playlist
import app.myspoti.api.Repeat
import app.myspoti.api.Track
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Embedded HTTP + SSE local bridge server for Lobo Desktop (Windows & macOS).
 * Always binds strictly to `127.0.0.1` so only the local Electron app can talk to it.
 */
class LoboDesktopServer(
    val dataDir: File,
    val appVersion: String = "1.0.0-beta.7",
    bindPort: Int = 0,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sseClients = CopyOnWriteArrayList<OutputStream>()
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    val logoResolver: DesktopLogoResolver = DesktopLogoResolver(dataDir)
    val bandController: DesktopBandController = DesktopBandController(dataDir)
    val browserManager: DesktopBrowserManager = DesktopBrowserManager(dataDir, scope) {
        broadcastEvent("auth", authJson())
    }
    val jamController: DesktopJamController = DesktopJamController(scope, { browserManager.api }) {
        broadcastEvent("jam", jamController.snapshotJson())
    }

    private val server: HttpServer = HttpServer.create(InetSocketAddress("127.0.0.1", bindPort), 0)

    val port: Int get() = server.address.port

    init {
        server.executor = Executors.newCachedThreadPool { r ->
            Thread(r, "lobo-desktop-http").apply { isDaemon = true }
        }
        registerRoutes()
    }

    fun start(): LoboDesktopServer {
        server.start()
        // Periodic state poller: broadcasts live playback state & pushes host sync to Lobo Jam.
        scope.launch {
            var lastPayload = ""
            while (true) {
                delay(750)
                val api = browserManager.api
                val pState = api?.player?.state?.value
                if (pState != null) {
                    jamController.onLocalPlayerState(pState)
                    val json = playerStateJson(pState, api.player.queue.value)
                    val encoded = json.toString()
                    if (encoded != lastPayload) {
                        lastPayload = encoded
                        broadcastEvent("player", json)
                    }
                }
            }
        }
        return this
    }

    fun stop() {
        runCatching { server.stop(0) }
        sseClients.forEach { runCatching { it.close() } }
        sseClients.clear()
        jamController.shutdown()
        browserManager.shutdownSync()
        scope.cancel()
    }

    private fun registerRoutes() {
        server.createContext("/api/") { ex ->
            applyCors(ex)
            if (ex.requestMethod.equals("OPTIONS", ignoreCase = true)) {
                ex.sendResponseHeaders(204, -1)
                ex.close()
                return@createContext
            }
            val path = ex.requestURI.path
            try {
                when {
                    path == "/api/health" -> sendJson(ex, 200, healthJson())
                    path == "/api/status" -> sendJson(ex, 200, statusJson())
                    path == "/api/events" -> handleSse(ex)

                    // Auth / Spotify Widevine Browser Bridge
                    path == "/api/auth/connect" && isPost(ex) -> {
                        val body = readJsonBody(ex)
                        val interactive = body.optBoolean("interactive", false)
                        val lang = body.optString("language", "en")
                        scope.launch { browserManager.connect(interactiveLogin = interactive, language = lang) }
                        sendJson(ex, 202, authJson())
                    }
                    path == "/api/auth/logout" && isPost(ex) -> {
                        val clear = readJsonBody(ex).optBoolean("clearProfile", true)
                        runBlocking { browserManager.disconnect(clearProfile = clear) }
                        sendJson(ex, 200, authJson())
                    }

                    // Official Artist & Album Logos (transparent dark-theme PNG)
                    path == "/api/logo" -> handleLogo(ex)
                    path == "/api/logo/prefetch" && isPost(ex) -> handleLogoPrefetch(ex)

                    // Music Browse, Search, Library, Lyrics
                    path == "/api/home" -> handleHome(ex)
                    path == "/api/search" -> handleSearch(ex)
                    path == "/api/artist" -> handleArtist(ex)
                    path == "/api/album" -> handleAlbum(ex)
                    path == "/api/playlist" -> handlePlaylist(ex)
                    path == "/api/library" -> handleLibrary(ex)
                    path == "/api/liked" -> handleLiked(ex)
                    path == "/api/lyrics" -> handleLyrics(ex)

                    // Playback Control
                    path == "/api/player/play" && isPost(ex) -> handlePlay(ex)
                    path == "/api/player/pause" && isPost(ex) -> withApi(ex) { it.player.pause(); okJson() }
                    path == "/api/player/resume" && isPost(ex) -> withApi(ex) { it.player.resume(); okJson() }
                    path == "/api/player/next" && isPost(ex) -> withApi(ex) { it.player.next(); okJson() }
                    path == "/api/player/previous" && isPost(ex) -> withApi(ex) { it.player.previous(); okJson() }
                    path == "/api/player/seek" && isPost(ex) -> {
                        val ms = readJsonBody(ex).optLong("positionMs", 0L)
                        withApi(ex) { it.player.seek(ms); okJson() }
                    }
                    path == "/api/player/volume" && isPost(ex) -> {
                        val level = readJsonBody(ex).optDouble("level", 1.0).coerceIn(0.0, 1.0)
                        withApi(ex) { it.player.setVolume(level); okJson() }
                    }
                    path == "/api/player/shuffle" && isPost(ex) -> {
                        val on = readJsonBody(ex).optBoolean("on", false)
                        withApi(ex) { it.player.setShuffle(on); okJson() }
                    }
                    path == "/api/player/repeat" && isPost(ex) -> {
                        val modeStr = readJsonBody(ex).optString("mode", "OFF")
                        val mode = runCatching { Repeat.valueOf(modeStr.uppercase()) }.getOrDefault(Repeat.OFF)
                        withApi(ex) { it.player.setRepeat(mode); okJson() }
                    }
                    path == "/api/player/queue/add" && isPost(ex) -> {
                        val uri = readJsonBody(ex).optString("uri", "")
                        withApi(ex) { if (uri.isNotBlank()) it.player.addToQueue(listOf(uri)); okJson() }
                    }
                    path == "/api/library/contains" -> {
                        val uri = queryParams(ex)["uri"].orEmpty()
                        withApi(ex) {
                            val saved = if (uri.isNotBlank()) {
                                runCatching { it.library.contains(listOf(uri)).firstOrNull() == true }.getOrDefault(false)
                            } else false
                            JSONObject().put("uri", uri).put("saved", saved)
                        }
                    }
                    path == "/api/library/save" && isPost(ex) -> {
                        val body = readJsonBody(ex)
                        val uri = body.optString("uri", "")
                        val save = body.optBoolean("save", true)
                        withApi(ex) {
                            if (uri.isNotBlank()) {
                                if (save) it.library.add(listOf(uri)) else it.library.remove(listOf(uri))
                            }
                            okJson()
                        }
                    }

                    // Lobo Jam (LAN + Online)
                    path == "/api/jam/state" -> sendJson(ex, 200, jamController.snapshotJson())
                    path == "/api/jam/host" && isPost(ex) -> {
                        val body = readJsonBody(ex)
                        val mode = body.optString("mode", "lan").lowercase()
                        val name = body.optString("displayName", "")
                        val roomName = body.optString("roomName", "")
                        val perm = runCatching { JamPermissionMode.valueOf(body.optString("permission", "COLLABORATIVE")) }
                            .getOrDefault(JamPermissionMode.COLLABORATIVE)
                        val res = if (mode == "online") {
                            jamController.hostOnlineRoom(name, roomName, body.optString("relayUrl", ""), perm)
                        } else {
                            jamController.hostLanRoom(name, roomName, perm)
                        }
                        sendJson(ex, 200, res)
                    }
                    path == "/api/jam/join" && isPost(ex) -> {
                        val body = readJsonBody(ex)
                        val res = jamController.joinRoom(
                            displayName = body.optString("displayName", ""),
                            rawInvite = body.optString("invite", ""),
                            defaultRelayUrl = body.optString("relayUrl", ""),
                        )
                        sendJson(ex, 200, res)
                    }
                    path == "/api/jam/permission" && isPost(ex) -> {
                        val perm = runCatching { JamPermissionMode.valueOf(readJsonBody(ex).optString("permission", "COLLABORATIVE")) }
                            .getOrDefault(JamPermissionMode.COLLABORATIVE)
                        sendJson(ex, 200, jamController.setPermission(perm))
                    }
                    path == "/api/jam/leave" && isPost(ex) -> sendJson(ex, 200, jamController.leave())

                    // Lobo Band / BS-01 BANDSYNC Bridge
                    path == "/api/band/songs" -> {
                        val arr = JSONArray()
                        bandController.listSongs().forEach { s ->
                            arr.put(
                                JSONObject()
                                    .put("slug", s.slug)
                                    .put("title", s.title)
                                    .put("artist", s.artist)
                                    .put("bpm", s.bpm)
                                    .put("meter", s.meter)
                                    .put("durationSec", s.durationSec),
                            )
                        }
                        sendJson(ex, 200, JSONObject().put("songs", arr))
                    }
                    path == "/api/band/import" && isPost(ex) -> handleBandImport(ex)
                    path == "/api/band/delete" && isPost(ex) -> {
                        val slug = readJsonBody(ex).optString("slug", "")
                        sendJson(ex, 200, JSONObject().put("deleted", bandController.deleteBySlug(slug)))
                    }
                    path == "/api/band/keroyokan/songs" -> {
                        val fetchCloud = queryParams(ex)["cloud"] != "0"
                        sendRaw(ex, 200, "application/json; charset=utf-8", bandController.mergedKeroyokanIndexJson(fetchCloud).toByteArray())
                    }
                    path.startsWith("/api/band/keroyokan/manifest/") -> {
                        val slug = path.removePrefix("/api/band/keroyokan/manifest/").trim('/')
                        val manifest = bandController.songManifestJson(slug)
                        if (manifest == null) sendJson(ex, 404, errJson("Song not found"))
                        else sendRaw(ex, 200, "application/json; charset=utf-8", manifest.toByteArray())
                    }
                    path.startsWith("/api/band/keroyokan/chunk/") -> {
                        val parts = path.removePrefix("/api/band/keroyokan/chunk/").trim('/').split('/')
                        if (parts.size < 3) {
                            sendJson(ex, 400, errJson("Expected /chunk/{slug}/{stemId}/{chunkIndex}"))
                        } else {
                            val slug = parts[0]
                            val stemId = parts[1]
                            val idx = parts[2].toIntOrNull() ?: -1
                            val wav = if (idx >= 0) bandController.sliceStemChunk(slug, stemId, idx) else null
                            if (wav == null) sendJson(ex, 404, errJson("Chunk not found"))
                            else sendRaw(ex, 200, "audio/wav", wav)
                        }
                    }

                    // GitHub Releases Update Check
                    path == "/api/update" -> sendJson(ex, 200, checkGitHubUpdate())

                    else -> sendJson(ex, 404, errJson("Unknown endpoint: $path"))
                }
            } catch (t: Throwable) {
                sendJson(ex, 500, errJson(t.message ?: t.javaClass.simpleName))
            }
        }
    }

    private fun handleSse(ex: HttpExchange) {
        ex.responseHeaders.set("Content-Type", "text/event-stream; charset=utf-8")
        ex.responseHeaders.set("Cache-Control", "no-cache")
        ex.responseHeaders.set("Connection", "keep-alive")
        ex.sendResponseHeaders(200, 0)
        val out = ex.responseBody
        sseClients.add(out)
        runCatching {
            writeSse(out, "status", statusJson().toString())
        }
        // Hold thread open until client disconnects.
        try {
            while (sseClients.contains(out)) {
                Thread.sleep(15_000)
                writeSse(out, "ping", "{}")
            }
        } catch (_: Throwable) {
        } finally {
            sseClients.remove(out)
            runCatching { out.close() }
        }
    }

    private fun broadcastEvent(event: String, payload: JSONObject) {
        val data = payload.toString()
        for (client in sseClients) {
            try {
                writeSse(client, event, data)
            } catch (_: Throwable) {
                sseClients.remove(client)
                runCatching { client.close() }
            }
        }
    }

    private fun writeSse(out: OutputStream, event: String, data: String) {
        val frame = "event: $event\ndata: $data\n\n".toByteArray(Charsets.UTF_8)
        synchronized(out) {
            out.write(frame)
            out.flush()
        }
    }

    private fun handleLogo(ex: HttpExchange) {
        val q = queryParams(ex)
        val slot = q["slot"].orEmpty()
        val uri = q["uri"].orEmpty()
        val name = q["name"].orEmpty()
        val artist = q["artist"].orEmpty()
        val kind = if (slot == "album-logo") DesktopLogoResolver.Kind.ALBUM else DesktopLogoResolver.Kind.ARTIST
        val file = runBlocking { logoResolver.resolve(kind, uri, name, artist) }
        if (file == null || !file.isFile) {
            ex.sendResponseHeaders(204, -1)
            ex.close()
            return
        }
        ex.responseHeaders.set("Cache-Control", "public, max-age=86400")
        sendRaw(ex, 200, "image/png", file.readBytes())
    }

    private fun handleLogoPrefetch(ex: HttpExchange) {
        val body = readJsonBody(ex)
        val items = body.optJSONArray("items") ?: JSONArray()
        for (i in 0 until items.length().coerceAtMost(10)) {
            val item = items.optJSONObject(i) ?: continue
            val kind = if (item.optString("slot") == "album-logo") DesktopLogoResolver.Kind.ALBUM else DesktopLogoResolver.Kind.ARTIST
            logoResolver.prefetch(kind, item.optString("uri", ""), item.optString("name", ""), item.optString("artist", ""))
        }
        sendJson(ex, 202, okJson())
    }

    private fun handleHome(ex: HttpExchange) = withApi(ex) { api ->
        val filterStr = queryParams(ex)["filter"].orEmpty().uppercase()
        val filter = runCatching { HomeFilter.valueOf(filterStr) }.getOrDefault(HomeFilter.ALL)
        val feed = api.home.feed(filter = filter, itemsPerShelf = 12)
        // Prefetch logos for visible artists & albums on Home immediately!
        var prefetched = 0
        for (shelf in feed.shelves) {
            for (item in shelf.items) {
                if (prefetched >= 8) break
                when (item.kind) {
                    MediaKind.ARTIST -> { logoResolver.prefetch(DesktopLogoResolver.Kind.ARTIST, item.uri, item.title); prefetched++ }
                    MediaKind.ALBUM -> { logoResolver.prefetch(DesktopLogoResolver.Kind.ALBUM, item.uri, item.title, item.subtitle.orEmpty()); prefetched++ }
                    else -> {}
                }
            }
        }
        JSONObject().apply {
            put("greeting", feed.greeting)
            put("shelves", JSONArray().apply {
                feed.shelves.forEach { shelf ->
                    put(JSONObject().apply {
                        put("title", shelf.title ?: "Quick Picks")
                        put("items", JSONArray().apply { shelf.items.forEach { put(cardJson(it)) } })
                    })
                }
            })
        }
    }

    private fun handleSearch(ex: HttpExchange) = withApi(ex) { api ->
        val q = queryParams(ex)["q"].orEmpty().trim()
        if (q.isBlank()) return@withApi JSONObject()
            .put("tracks", JSONArray())
            .put("artists", JSONArray())
            .put("albums", JSONArray())
            .put("playlists", JSONArray())
        val res = api.search.all(q, limit = 12)
        // Proactively prefetch logos for top search artists & albums BEFORE user clicks!
        res.artists.items.take(5).forEach { logoResolver.prefetch(DesktopLogoResolver.Kind.ARTIST, it.uri, it.name) }
        res.albums.items.take(4).forEach {
            logoResolver.prefetch(DesktopLogoResolver.Kind.ALBUM, it.uri, it.name, it.artists.firstOrNull()?.name.orEmpty())
        }
        JSONObject().apply {
            put("tracks", JSONArray().apply { res.tracks.items.forEach { put(trackJson(it)) } })
            put("artists", JSONArray().apply { res.artists.items.forEach { put(artistJson(it)) } })
            put("albums", JSONArray().apply { res.albums.items.forEach { put(albumJson(it)) } })
            put("playlists", JSONArray().apply { res.playlists.items.forEach { put(playlistJson(it)) } })
        }
    }

    private fun handleArtist(ex: HttpExchange) = withApi(ex) { api ->
        val uri = queryParams(ex)["uri"].orEmpty()
        val page = api.catalog.artistPage(uri)
        // Prefetch logo for this artist + its top releases & related artists.
        logoResolver.prefetch(DesktopLogoResolver.Kind.ARTIST, page.artist.uri, page.artist.name)
        page.popularReleases.take(4).forEach { logoResolver.prefetch(DesktopLogoResolver.Kind.ALBUM, it.uri, it.name, page.artist.name) }
        page.related.take(4).forEach { logoResolver.prefetch(DesktopLogoResolver.Kind.ARTIST, it.uri, it.name) }
        val saved = runCatching { api.library.contains(listOf(page.artist.uri)).firstOrNull() == true }.getOrDefault(false)
        JSONObject().apply {
            put("artist", artistJson(page.artist))
            put("following", saved)
            put("biography", page.biography ?: "")
            put("headerImage", page.headerImages.firstOrNull()?.url ?: page.artist.images.firstOrNull()?.url ?: "")
            put("topTracks", JSONArray().apply {
                page.topTracks.forEach { t ->
                    put(trackJson(t.track).put("playcount", t.playcount ?: 0L))
                }
            })
            put("popularReleases", JSONArray().apply { page.popularReleases.forEach { put(albumJson(it)) } })
            put("related", JSONArray().apply { page.related.forEach { put(artistJson(it)) } })
        }
    }

    private fun handleAlbum(ex: HttpExchange) = withApi(ex) { api ->
        val uri = queryParams(ex)["uri"].orEmpty()
        val album = api.catalog.album(uri)
        val tracks = api.catalog.albumTracks(uri, limit = 100)
        logoResolver.prefetch(DesktopLogoResolver.Kind.ALBUM, album.uri, album.name, album.artists.firstOrNull()?.name.orEmpty())
        album.artists.firstOrNull()?.let { logoResolver.prefetch(DesktopLogoResolver.Kind.ARTIST, it.uri, it.name) }
        JSONObject().apply {
            put("album", albumJson(album))
            put("tracks", JSONArray().apply { tracks.items.forEach { put(trackJson(it)) } })
        }
    }

    private fun handlePlaylist(ex: HttpExchange) = withApi(ex) { api ->
        val uri = queryParams(ex)["uri"].orEmpty()
        val pl = api.playlists.playlist(uri)
        val tracks = api.playlists.tracks(uri, limit = 100)
        JSONObject().apply {
            put("playlist", playlistJson(pl))
            put("tracks", JSONArray().apply { tracks.items.forEach { put(trackJson(it)) } })
        }
    }

    private fun handleLibrary(ex: HttpExchange) = withApi(ex) { api ->
        val filterStr = queryParams(ex)["filter"].orEmpty().uppercase()
        val filter = runCatching { LibraryFilter.valueOf(filterStr) }.getOrDefault(LibraryFilter.ALL)
        val page = api.library.items(filter = filter, limit = 60)
        page.items.take(8).forEach {
            if (it.kind == MediaKind.ARTIST) logoResolver.prefetch(DesktopLogoResolver.Kind.ARTIST, it.uri, it.name)
            else if (it.kind == MediaKind.ALBUM) logoResolver.prefetch(DesktopLogoResolver.Kind.ALBUM, it.uri, it.name, it.subtitle.orEmpty())
        }
        JSONObject().put("items", JSONArray().apply {
            page.items.forEach { item ->
                put(JSONObject().apply {
                    put("uri", item.uri)
                    put("kind", item.kind.name)
                    put("name", item.name)
                    put("subtitle", item.subtitle ?: "")
                    put("image", bestImg(item.images))
                    put("pinned", item.pinned)
                    put("count", item.count ?: 0)
                })
            }
        })
    }

    private fun handleLiked(ex: HttpExchange) = withApi(ex) { api ->
        val offset = queryParams(ex)["offset"]?.toIntOrNull() ?: 0
        val page = api.library.likedTracks(offset = offset, limit = 60)
        JSONObject().apply {
            put("total", page.total)
            put("nextOffset", page.nextOffset ?: JSONObject.NULL)
            put("tracks", JSONArray().apply { page.items.forEach { put(trackJson(it.track)) } })
        }
    }

    private fun handleLyrics(ex: HttpExchange) = withApi(ex) { api ->
        val uri = queryParams(ex)["uri"].orEmpty()
        val lyrics = runCatching { api.extras.lyrics(uri) }.getOrNull()
        if (lyrics == null) return@withApi JSONObject().put("available", false)
        JSONObject().apply {
            put("available", true)
            put("synced", lyrics.synced)
            put("provider", lyrics.provider ?: "")
            put("lines", JSONArray().apply {
                lyrics.lines.forEach { l ->
                    put(JSONObject().put("startMs", l.startMs).put("text", l.text))
                }
            })
        }
    }

    private fun handlePlay(ex: HttpExchange) {
        val body = readJsonBody(ex)
        val contextUri = body.optString("contextUri", "")
        val trackUri = body.optString("trackUri", "").ifBlank { null }
        val posMs = if (body.has("positionMs")) body.optLong("positionMs") else null
        withApi(ex) { api ->
            val targetCtx = contextUri.ifBlank { trackUri ?: error("Missing contextUri or trackUri") }
            api.player.play(contextUri = targetCtx, trackUri = trackUri, positionMs = posMs)
            okJson()
        }
    }

    private fun handleBandImport(ex: HttpExchange) {
        val body = readJsonBody(ex)
        val wavPath = body.optString("wavPath", "").trim()
        val title = body.optString("title", "").trim()
        val artist = body.optString("artist", "").trim()
        val bpm = body.optDouble("bpm", 120.0)
        val meter = body.optString("meter", "4/4")
        val file = File(wavPath)
        if (!file.isFile) {
            sendJson(ex, 400, errJson("WAV file not found"))
            return
        }
        val rec = bandController.importWavSong(file, title, artist, bpm, meter)
        sendJson(
            ex,
            200,
            JSONObject()
                .put("slug", rec.slug)
                .put("title", rec.title)
                .put("artist", rec.artist)
                .put("bpm", rec.bpm)
                .put("meter", rec.meter)
                .put("durationSec", rec.durationSec),
        )
    }

    private fun checkGitHubUpdate(): JSONObject {
        return runCatching {
            val req = Request.Builder()
                .url("https://api.github.com/repos/Goriorz/Lobo/releases?per_page=5")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "LoboDesktop/$appVersion")
                .build()
            val body = httpClient.newCall(req).execute().use { resp -> if (resp.isSuccessful) resp.body?.string() else null }
                ?: return JSONObject().put("updateAvailable", false)
            val arr = JSONArray(body)
            val latest = arr.optJSONObject(0) ?: return JSONObject().put("updateAvailable", false)
            val tag = latest.optString("tag_name", "").removePrefix("v")
            val htmlUrl = latest.optString("html_url", "https://github.com/Goriorz/Lobo/releases")
            JSONObject()
                .put("currentVersion", appVersion)
                .put("latestVersion", tag)
                .put("updateAvailable", tag.isNotBlank() && tag != appVersion)
                .put("releaseUrl", htmlUrl)
        }.getOrElse { JSONObject().put("updateAvailable", false) }
    }

    private fun withApi(ex: HttpExchange, block: suspend (app.myspoti.spotify.SpotifyApi) -> JSONObject) {
        val api = browserManager.api
        if (api == null || !api.ready.value) {
            sendJson(ex, 503, errJson("Spotify session is not connected yet."))
            return
        }
        val json = runBlocking { block(api) }
        sendJson(ex, 200, json)
    }

    private fun healthJson(): JSONObject = JSONObject()
        .put("ok", true)
        .put("version", appVersion)
        .put("os", DesktopBrowserManager.osKind())
        .put("browser", browserManager.status.browserName ?: "")
        .put("hasPreviousSession", browserManager.hasPreviousSession())

    private fun authJson(): JSONObject = JSONObject().apply {
        val s = browserManager.status
        put("state", s.state)
        put("browserName", s.browserName ?: "")
        put("message", s.message)
        put("userName", s.userName ?: "")
        put("userImage", s.userImage ?: "")
        put("premium", s.premium)
        put("hasPreviousSession", browserManager.hasPreviousSession())
    }

    private fun statusJson(): JSONObject = JSONObject().apply {
        put("version", appVersion)
        put("os", DesktopBrowserManager.osKind())
        put("auth", authJson())
        put("jam", jamController.snapshotJson())
        val api = browserManager.api
        val st = api?.player?.state?.value
        put("player", if (st != null) playerStateJson(st, api.player.queue.value) else JSONObject.NULL)
    }

    private fun playerStateJson(st: PlayerState, queue: app.myspoti.api.Queue?) = JSONObject().apply {
        put("isPaused", st.isPaused)
        put("isBuffering", st.isBuffering)
        put("positionMs", st.positionAt(System.currentTimeMillis()))
        put("shuffle", st.shuffle)
        put("repeat", st.repeat.name)
        put("contextUri", st.contextUri ?: "")
        put("contextName", st.contextName ?: "")
        put("item", st.item?.let { nowPlayingJson(it) } ?: JSONObject.NULL)
        put("queue", JSONArray().apply {
            queue?.queued?.take(25)?.forEach { put(nowPlayingJson(it)) }
            queue?.nextUp?.take(25)?.forEach { put(nowPlayingJson(it)) }
        })
    }

    private fun nowPlayingJson(np: NowPlaying) = JSONObject().apply {
        put("uri", np.uri)
        put("name", np.name)
        put("artists", JSONArray().apply { np.artists.forEach { put(JSONObject().put("uri", it.uri).put("name", it.name)) } })
        put("artistText", np.artists.joinToString(", ") { it.name })
        put("albumName", np.album?.name ?: "")
        put("albumUri", np.album?.uri ?: "")
        put("image", np.imageUrl ?: "")
        put("durationMs", np.durationMs)
        put("explicit", np.explicit)
    }

    private fun cardJson(c: MediaCard) = JSONObject().apply {
        put("uri", c.uri)
        put("kind", c.kind.name)
        put("title", c.title)
        put("subtitle", c.subtitle ?: "")
        put("image", bestImg(c.images))
    }

    private fun trackJson(t: Track) = JSONObject().apply {
        put("uri", t.uri)
        put("name", t.name)
        put("durationMs", t.durationMs)
        put("explicit", t.explicit)
        put("artists", JSONArray().apply { t.artists.forEach { put(JSONObject().put("uri", it.uri).put("name", it.name)) } })
        put("artistText", t.artists.joinToString(", ") { it.name })
        put("albumName", t.album?.name ?: "")
        put("albumUri", t.album?.uri ?: "")
        put("image", bestImg(t.album?.images.orEmpty()))
    }

    private fun artistJson(a: Artist) = JSONObject().apply {
        put("uri", a.uri)
        put("name", a.name)
        put("image", bestImg(a.images))
        put("monthlyListeners", a.monthlyListeners ?: 0L)
        put("verified", a.verified)
    }

    private fun albumJson(a: Album) = JSONObject().apply {
        put("uri", a.uri)
        put("name", a.name)
        put("artistText", a.artists.joinToString(", ") { it.name })
        put("artists", JSONArray().apply { a.artists.forEach { put(JSONObject().put("uri", it.uri).put("name", it.name)) } })
        put("image", bestImg(a.images))
        put("type", a.type)
        put("releaseDate", a.releaseDate ?: "")
        put("trackCount", a.trackCount)
    }

    private fun playlistJson(p: Playlist) = JSONObject().apply {
        put("uri", p.uri)
        put("name", p.name)
        put("description", p.description ?: "")
        put("owner", p.owner ?: "")
        put("image", bestImg(p.images))
        put("trackCount", p.trackCount)
    }

    private fun bestImg(images: List<Image>): String =
        images.sortedByDescending { it.width ?: 0 }.firstOrNull()?.url ?: ""

    private fun okJson() = JSONObject().put("ok", true)
    private fun errJson(msg: String) = JSONObject().put("ok", false).put("error", msg)
    private fun isPost(ex: HttpExchange) = ex.requestMethod.equals("POST", ignoreCase = true)

    private fun readJsonBody(ex: HttpExchange): JSONObject {
        val text = ex.requestBody.bufferedReader(Charsets.UTF_8).readText().trim()
        return if (text.isBlank()) JSONObject() else runCatching { JSONObject(text) }.getOrElse { JSONObject() }
    }

    private fun queryParams(ex: HttpExchange): Map<String, String> {
        val raw = ex.requestURI.rawQuery ?: return emptyMap()
        return raw.split('&').mapNotNull { pair ->
            val eq = pair.indexOf('=')
            if (eq <= 0) return@mapNotNull null
            val k = URLDecoder.decode(pair.substring(0, eq), "UTF-8")
            val v = URLDecoder.decode(pair.substring(eq + 1), "UTF-8")
            k to v
        }.toMap()
    }

    private fun applyCors(ex: HttpExchange) {
        ex.responseHeaders.set("Access-Control-Allow-Origin", "*")
        ex.responseHeaders.set("Access-Control-Allow-Methods", "GET, POST, DELETE, OPTIONS")
        ex.responseHeaders.set("Access-Control-Allow-Headers", "Content-Type")
    }

    private fun sendJson(ex: HttpExchange, status: Int, json: JSONObject) =
        sendRaw(ex, status, "application/json; charset=utf-8", json.toString().toByteArray(Charsets.UTF_8))

    private fun sendRaw(ex: HttpExchange, status: Int, contentType: String, bytes: ByteArray) {
        ex.responseHeaders.set("Content-Type", contentType)
        ex.sendResponseHeaders(status, bytes.size.toLong())
        ex.responseBody.use { it.write(bytes) }
    }
}

fun main(args: Array<String>) {
    var port = 0
    var dataDirPath = ""
    var version = "1.0.0-beta.7"
    var i = 0
    while (i < args.size) {
        when (args[i]) {
            "--port" -> port = args.getOrNull(++i)?.toIntOrNull() ?: 0
            "--data-dir" -> dataDirPath = args.getOrNull(++i).orEmpty()
            "--version" -> version = args.getOrNull(++i).orEmpty().ifBlank { version }
        }
        i++
    }
    val dataDir = if (dataDirPath.isNotBlank()) File(dataDirPath) else File(System.getProperty("user.home"), ".lobo-desktop")
    dataDir.mkdirs()

    val server = LoboDesktopServer(dataDir = dataDir, appVersion = version, bindPort = port).start()
    Runtime.getRuntime().addShutdownHook(Thread { server.stop() })
    // Machine-readable readiness line parsed immediately by Electron main process.
    println("LOBO_DESKTOP_READY port=${server.port}")
    System.out.flush()

    // Keep alive until terminated by Electron or SIGTERM.
    val latch = java.util.concurrent.CountDownLatch(1)
    latch.await()
}
