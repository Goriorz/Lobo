package app.lobo.desktop

import app.myspoti.host.cdp.CdpHost
import app.myspoti.spotify.SpotifyApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.ServerSocket
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Discovers an installed Chromium browser with signed Widevine DRM (Edge / Chrome / Brave / Arc)
 * on Windows, macOS, or Linux, launches an isolated Lobo profile with `--remote-debugging-port`,
 * and connects Lobo's [CdpHost] + [SpotifyApi] with AdBlock enabled.
 */
class DesktopBrowserManager(
    private val dataDir: File,
    private val scope: CoroutineScope,
    private val onStatusChange: (SessionStatus) -> Unit = {},
) {
    data class BrowserCandidate(val name: String, val executable: File)

    data class SessionStatus(
        val state: String, // "disconnected", "launching", "awaiting_login", "connecting", "ready", "error"
        val browserName: String? = null,
        val message: String = "",
        val userName: String? = null,
        val userImage: String? = null,
        val premium: Boolean = false,
    )

    private val lock = Mutex()
    private val http = OkHttpClient.Builder()
        .connectTimeout(2, TimeUnit.SECONDS)
        .readTimeout(2, TimeUnit.SECONDS)
        .build()

    @Volatile
    var status: SessionStatus = SessionStatus(
        state = "disconnected",
        browserName = findBestBrowser()?.name,
        message = "",
    )
        private set

    @Volatile
    var api: SpotifyApi? = null
        private set

    @Volatile
    private var host: CdpHost? = null

    @Volatile
    private var process: Process? = null

    @Volatile
    private var cdpPort: Int = 0

    private val profileDir: File get() = File(dataDir, "browser-profile").apply { mkdirs() }
    private val signedInMarker: File get() = File(dataDir, "spotify-signed-in.flag")

    fun hasPreviousSession(): Boolean = signedInMarker.isFile && profileDir.listFiles()?.isNotEmpty() == true

    private fun updateStatus(next: SessionStatus) {
        status = next
        onStatusChange(next)
    }

    /**
     * Connects to Spotify Web Player through a local Chromium browser with Widevine DRM.
     * - [interactiveLogin] = true opens a visible app-mode login window (`open.spotify.com`).
     * - [interactiveLogin] = false launches minimized/off-screen for background audio playback.
     */
    suspend fun connect(interactiveLogin: Boolean = false, language: String = "en"): SessionStatus = lock.withLock {
        val currentApi = api
        if (currentApi != null && currentApi.ready.value && !interactiveLogin) {
            return@withLock status
        }

        val browser = findBestBrowser()
        if (browser == null) {
            val err = SessionStatus(
                state = "error",
                browserName = null,
                message = "No Chromium browser (Chrome, Edge, or Brave) found. Install Chrome or Edge to enable Spotify Widevine playback.",
            )
            updateStatus(err)
            return@withLock err
        }

        disconnectLocked()
        updateStatus(
            SessionStatus(
                state = "launching",
                browserName = browser.name,
                message = "Starting ${browser.name} playback engine...",
            ),
        )

        val port = allocateFreePort()
        cdpPort = port

        val cmd = buildLaunchCommand(
            browser = browser.executable,
            port = port,
            profileDir = profileDir,
            interactiveLogin = interactiveLogin,
        )

        val proc = runCatching {
            ProcessBuilder(cmd)
                .redirectErrorStream(true)
                .start()
        }.getOrElse { e ->
            val err = SessionStatus(
                state = "error",
                browserName = browser.name,
                message = "Could not launch ${browser.name}: ${e.message}",
            )
            updateStatus(err)
            return@withLock err
        }
        process = proc

        // Drain browser stdout/stderr silently so the pipe never stalls.
        Thread({
            runCatching { proc.inputStream.bufferedReader().use { it.forEachLine { } } }
        }, "lobo-browser-log").apply {
            isDaemon = true
            start()
        }

        val cdpUrl = "http://127.0.0.1:$port"
        if (!waitForCdp(cdpUrl, timeoutMs = 15_000L)) {
            disconnectLocked()
            val err = SessionStatus(
                state = "error",
                browserName = browser.name,
                message = "${browser.name} did not expose remote debugging port. Close existing Lobo helper windows and try again.",
            )
            updateStatus(err)
            return@withLock err
        }

        updateStatus(
            SessionStatus(
                state = if (interactiveLogin) "awaiting_login" else "connecting",
                browserName = browser.name,
                message = if (interactiveLogin) {
                    "Sign in to Spotify in the ${browser.name} window — Lobo connects automatically once logged in."
                } else {
                    "Connecting to Spotify Web Player..."
                },
            ),
        )

        return@withLock try {
            val cdp = CdpHost.connect(cdpUrl)
            host = cdp
            val spotify = SpotifyApi(cdp, scope, language = language)
            api = spotify

            // Re-inject bridge whenever Spotify navigates (e.g. after completing login redirect).
            scope.launch(Dispatchers.IO) {
                while (host === cdp) {
                    runCatching {
                        cdp.awaitLoad()
                        spotify.onPageLoaded()
                    }.onFailure { break }
                }
            }

            // Inject immediately for the currently loaded Spotify tab.
            runCatching { spotify.onPageLoaded() }

            // Wait for Spotify player bridge to report ready (longer wait when user is logging in).
            val waitMs = if (interactiveLogin) 180_000L else 25_000L
            val ready = waitForSpotifyReady(spotify, waitMs)
            if (ready) {
                runCatching { signedInMarker.writeText("1") }
                val me = runCatching { spotify.users.me() }.getOrNull()
                val ok = SessionStatus(
                    state = "ready",
                    browserName = browser.name,
                    message = "Connected via ${browser.name}",
                    userName = me?.name?.ifBlank { me.username },
                    userImage = me?.images?.firstOrNull()?.url,
                    premium = me?.premium == true,
                )
                updateStatus(ok)
                ok
            } else {
                val awaiting = SessionStatus(
                    state = "awaiting_login",
                    browserName = browser.name,
                    message = "Waiting for Spotify sign-in in ${browser.name}. Click 'Sign in with Spotify' to open the login window.",
                )
                updateStatus(awaiting)
                awaiting
            }
        } catch (t: Throwable) {
            disconnectLocked()
            val err = SessionStatus(
                state = "error",
                browserName = browser.name,
                message = "Spotify bridge error: ${t.message ?: t.javaClass.simpleName}",
            )
            updateStatus(err)
            err
        }
    }

    suspend fun disconnect(clearProfile: Boolean = false) = lock.withLock {
        disconnectLocked()
        if (clearProfile) {
            runCatching { signedInMarker.delete() }
            runCatching { profileDir.deleteRecursively() }
        }
        updateStatus(
            SessionStatus(
                state = "disconnected",
                browserName = findBestBrowser()?.name,
                message = if (clearProfile) "Signed out" else "Disconnected",
            ),
        )
    }

    fun shutdownSync() {
        runCatching { host?.close() }
        host = null
        api = null
        val p = process
        process = null
        if (p != null && p.isAlive) {
            runCatching { p.destroy() }
            runCatching {
                if (!p.waitFor(2, TimeUnit.SECONDS)) p.destroyForcibly()
            }
        }
    }

    private fun disconnectLocked() {
        runCatching { host?.close() }
        host = null
        api = null
        val p = process
        process = null
        if (p != null && p.isAlive) {
            runCatching { p.destroy() }
            runCatching {
                if (!p.waitFor(2, TimeUnit.SECONDS)) p.destroyForcibly()
            }
        }
    }

    private suspend fun waitForCdp(cdpUrl: String, timeoutMs: Long): Boolean = withContext(Dispatchers.IO) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val ok = runCatching {
                http.newCall(Request.Builder().url("$cdpUrl/json/version").build()).execute().use { it.isSuccessful }
            }.getOrDefault(false)
            if (ok) return@withContext true
            delay(250)
        }
        false
    }

    private suspend fun waitForSpotifyReady(spotify: SpotifyApi, timeoutMs: Long): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        var reinjectTick = 0
        while (System.currentTimeMillis() < deadline) {
            if (spotify.ready.value) return true
            if (process?.isAlive == false) return false
            delay(500)
            reinjectTick++
            if (reinjectTick % 6 == 0) {
                runCatching { spotify.onPageLoaded() }
            }
        }
        return spotify.ready.value
    }

    private fun allocateFreePort(): Int = ServerSocket(0).use { it.localPort }

    companion object {
        fun osKind(osName: String = System.getProperty("os.name").orEmpty()): String {
            val lower = osName.lowercase(Locale.ROOT)
            return when {
                lower.contains("win") -> "windows"
                lower.contains("mac") || lower.contains("darwin") -> "macos"
                else -> "linux"
            }
        }

        fun candidatePaths(
            os: String = osKind(),
            env: Map<String, String> = System.getenv(),
            userHome: String = System.getProperty("user.home").orEmpty(),
        ): List<Pair<String, String>> = when (os) {
            "windows" -> {
                val pf = env["ProgramFiles"] ?: "C:\\Program Files"
                val pf86 = env["ProgramFiles(x86)"] ?: "C:\\Program Files (x86)"
                val local = env["LOCALAPPDATA"] ?: "$userHome\\AppData\\Local"
                listOf(
                    "Google Chrome" to "$pf\\Google\\Chrome\\Application\\chrome.exe",
                    "Google Chrome" to "$pf86\\Google\\Chrome\\Application\\chrome.exe",
                    "Google Chrome" to "$local\\Google\\Chrome\\Application\\chrome.exe",
                    "Microsoft Edge" to "$pf86\\Microsoft\\Edge\\Application\\msedge.exe",
                    "Microsoft Edge" to "$pf\\Microsoft\\Edge\\Application\\msedge.exe",
                    "Brave Browser" to "$pf\\BraveSoftware\\Brave-Browser\\Application\\brave.exe",
                    "Brave Browser" to "$local\\BraveSoftware\\Brave-Browser\\Application\\brave.exe",
                )
            }
            "macos" -> listOf(
                "Google Chrome" to "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome",
                "Google Chrome" to "$userHome/Applications/Google Chrome.app/Contents/MacOS/Google Chrome",
                "Brave Browser" to "/Applications/Brave Browser.app/Contents/MacOS/Brave Browser",
                "Microsoft Edge" to "/Applications/Microsoft Edge.app/Contents/MacOS/Microsoft Edge",
                "Arc" to "/Applications/Arc.app/Contents/MacOS/Arc",
                "Vivaldi" to "/Applications/Vivaldi.app/Contents/MacOS/Vivaldi",
                "Chromium" to "/Applications/Chromium.app/Contents/MacOS/Chromium",
            )
            else -> listOf(
                "Google Chrome" to "/usr/bin/google-chrome",
                "Google Chrome" to "/usr/bin/google-chrome-stable",
                "Brave Browser" to "/usr/bin/brave-browser",
                "Microsoft Edge" to "/usr/bin/microsoft-edge",
                "Chromium" to "/usr/bin/chromium",
                "Chromium" to "/usr/bin/chromium-browser",
            )
        }

        fun findBestBrowser(): BrowserCandidate? {
            for ((name, path) in candidatePaths()) {
                val file = File(path)
                if (file.isFile && file.canExecute()) {
                    return BrowserCandidate(name, file)
                }
            }
            return null
        }

        internal fun buildLaunchCommand(
            browser: File,
            port: Int,
            profileDir: File,
            interactiveLogin: Boolean,
            os: String = osKind(),
        ): List<String> = buildList {
            add(browser.absolutePath)
            add("--remote-debugging-port=$port")
            add("--user-data-dir=${profileDir.absolutePath}")
            add("--no-first-run")
            add("--no-default-browser-check")
            add("--disable-background-timer-throttling")
            add("--disable-renderer-backgrounding")
            add("--autoplay-policy=no-user-gesture-required")
            if (interactiveLogin) {
                add("--window-size=980,740")
                add("--app=https://open.spotify.com/")
            } else {
                add("--window-size=880,620")
                add("--window-position=-2400,-2400")
                if (os == "windows") add("--start-minimized")
                add("--app=https://open.spotify.com/")
            }
        }
    }
}
