package com.music.spotui.data.api

import android.content.Context
import app.myspoti.extensions.Artwork
import com.music.spotui.data.DataSaver
import com.music.spotui.data.preferences.EntityLogoPref
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Automatic zero-configuration resolver for official artist, band, and album logos.
 *
 * Waterfall priority:
 *  - Artist:
 *      1. TheAudioDB (`strArtistLogo` transparent PNG curated for music players)
 *      2. Wikidata `P154` logo image (exact Spotify Artist ID `P1902`, then verified musician search)
 *      3. Logopedia (Fandom MediaWiki API — verified music categories; great coverage for Indonesian
 *         & global indie/pop/rock artists such as Hindia, Sheila On 7, Tulus, etc.)
 *      4. Wikidata `P109` official signature fallback (if found in step 2)
 *  - Album:
 *      1. Wikidata `P154` logo image (exact Spotify Album ID `P2205`, then verified album search)
 *      2. Logopedia (verified album/soundtrack/music categories)
 *
 * Results are post-processed via [LogoImageProcessor] (trimmed & contrast-normalized for dark UI)
 * and persisted in an LRU-bounded cache with 30-day positive TTL and 3-day negative TTL.
 */
object ArtistLogoResolver {

    enum class Kind { ARTIST, ALBUM }

    internal data class WikidataLogoMatch(
        val logoUrl: String? = null,
        val signatureUrl: String? = null,
    )

    internal data class LogopediaPageMatch(
        val pageTitle: String,
        val imageUrl: String?,
        val needsImagesFallback: Boolean,
    )

    private sealed class MemEntry {
        data class Hit(val file: File, val timestampMs: Long) : MemEntry()
        data class Miss(val timestampMs: Long) : MemEntry()
    }

    private const val CACHE_DIR_NAME = "entity-logos-v1"
    private const val HIT_TTL_MS = 30L * 24 * 60 * 60 * 1000
    private const val MISS_TTL_MS = 3L * 24 * 60 * 60 * 1000
    private const val MAX_CACHE_BYTES = 32L * 1024 * 1024
    private const val MAX_DOWNLOAD_BYTES = 6 * 1024 * 1024
    private const val USER_AGENT = "LoboMusic/1.0 (https://github.com/Goriorz/Lobo)"

    private val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .callTimeout(10, TimeUnit.SECONDS)
            .followRedirects(true)
            .addInterceptor(DataSaver.interceptor)
            .build()
    }

    private val memoryCache = ConcurrentHashMap<String, MemEntry>()
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<File?>>()
    private val diskLock = Mutex()
    private val prefetchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefetchPermits = Semaphore(4)

    /** Optional hook invoked right after a logo file is cached so UI can warm its decoded bitmap cache. */
    @Volatile
    var onLogoCached: ((File) -> Unit)? = null

    data class PrefetchRequest(
        val slot: String,
        val uri: String,
        val name: String,
        val artist: String = "",
    )

    /**
     * Proactively resolves and caches artist/album logos in the background (e.g., as soon as
     * search results, home shelves, or related artists appear on screen) so opening the page
     * displays the logo instantaneously on frame 0 with no text-to-logo flash.
     */
    fun prefetch(context: Context, slot: String, uri: String, name: String, artist: String = "") {
        val appContext = context.applicationContext
        if (!EntityLogoPref.enabled || DataSaver.active) return
        val trimmed = name.trim()
        if (trimmed.isBlank()) return
        val cached = peekCached(appContext, slot, uri, trimmed, artist)
        if (cached != null) {
            prefetchScope.launch { runCatching { onLogoCached?.invoke(cached) } }
            return
        }
        prefetchScope.launch {
            prefetchPermits.withPermit {
                val file = runCatching { resolve(appContext, slot, uri, trimmed, artist) }.getOrNull()
                if (file != null) runCatching { onLogoCached?.invoke(file) }
            }
        }
    }

    fun prefetchAll(context: Context, items: List<PrefetchRequest>, maxItems: Int = 8) {
        if (items.isEmpty() || !EntityLogoPref.enabled || DataSaver.active) return
        val seen = HashSet<String>()
        var count = 0
        for (item in items) {
            if (count >= maxItems) break
            val norm = "${item.slot}|${normalizeTitle(item.name)}"
            if (item.name.isBlank() || !seen.add(norm)) continue
            count++
            prefetch(context, item.slot, item.uri, item.name, item.artist)
        }
    }

    /** Fast non-blocking check so cached logos paint on frame 0 without a text flash. */
    fun peekCached(context: Context, slot: String, uri: String, name: String, artist: String = ""): File? {
        val kind = kindForSlot(slot) ?: return null
        val key = cacheKey(kind, uri, name, artist) ?: return null
        val now = System.currentTimeMillis()
        when (val mem = memoryCache[key]) {
            is MemEntry.Hit -> if (mem.file.isFile && now - mem.timestampMs < HIT_TTL_MS) return mem.file
            is MemEntry.Miss -> if (now - mem.timestampMs < MISS_TTL_MS) return null
            null -> {}
        }
        val dir = File(context.cacheDir, CACHE_DIR_NAME)
        val hitFile = File(dir, "$key.png")
        if (hitFile.isFile && hitFile.length() > 0L && now - hitFile.lastModified() < HIT_TTL_MS) {
            memoryCache[key] = MemEntry.Hit(hitFile, hitFile.lastModified())
            return hitFile
        }
        return null
    }

    suspend fun resolve(
        context: Context,
        slot: String,
        uri: String,
        name: String,
        artist: String = "",
    ): File? {
        val kind = kindForSlot(slot) ?: return null
        val trimmedName = name.trim()
        if (trimmedName.isBlank()) return null
        val key = cacheKey(kind, uri, trimmedName, artist) ?: return null

        // Check memory + disk cache first (works even when offline or Data Saver is ON).
        peekCached(context, slot, uri, trimmedName, artist)?.let { return it }
        val now = System.currentTimeMillis()
        val mem = memoryCache[key]
        if (mem is MemEntry.Miss && now - mem.timestampMs < MISS_TTL_MS) return null

        val dir = File(context.cacheDir, CACHE_DIR_NAME)
        val missFile = File(dir, "$key.miss")
        if (missFile.isFile && now - missFile.lastModified() < MISS_TTL_MS) {
            memoryCache[key] = MemEntry.Miss(missFile.lastModified())
            return null
        }

        // Respect Data Saver for uncached remote lookups.
        if (DataSaver.active) return null

        // Deduplicate concurrent resolutions for the same entity.
        val deferred = CompletableDeferred<File?>()
        val existing = inFlight.putIfAbsent(key, deferred)
        if (existing != null) return existing.await()

        try {
            val result = withContext(Dispatchers.IO) {
                fetchAndCache(context, kind, uri, trimmedName, artist.trim(), key)
            }
            deferred.complete(result)
            return result
        } catch (t: Throwable) {
            deferred.complete(null)
            return null
        } finally {
            inFlight.remove(key, deferred)
        }
    }

    private fun kindForSlot(slot: String): Kind? = when (slot) {
        Artwork.ARTIST_LOGO -> Kind.ARTIST
        Artwork.ALBUM_LOGO -> Kind.ALBUM
        else -> null
    }

    private fun cacheKey(kind: Kind, uri: String, name: String, artist: String): String? {
        val normName = normalizeTitle(if (kind == Kind.ALBUM) cleanAlbumQuery(name) else name)
        if (normName.isBlank()) return null
        val spotifyId = extractSpotifyId(uri, if (kind == Kind.ARTIST) "artist" else "album").orEmpty()
        val normArtist = if (kind == Kind.ALBUM) normalizeTitle(artist) else ""
        val raw = "${kind.name}|$spotifyId|$normName|$normArtist"
        return MessageDigest.getInstance("SHA-256")
            .digest(raw.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }

    private suspend fun fetchAndCache(
        context: Context,
        kind: Kind,
        uri: String,
        name: String,
        artist: String,
        key: String,
    ): File? = coroutineScope {
        val anyNetworkSuccess = java.util.concurrent.atomic.AtomicBoolean(false)
        val markOnline: () -> Unit = { anyNetworkSuccess.set(true) }

        if (kind == Kind.ARTIST) {
            // Fire all 3 metadata providers in parallel so cold lookups finish in ~300-600ms
            // instead of waiting sequentially for 2+ seconds.
            val tadbDeferred = async(Dispatchers.IO) {
                val json = getText("https://www.theaudiodb.com/api/v1/json/123/search.php?s=${urlEncode(name)}")
                if (json != null) {
                    markOnline()
                    parseTheAudioDbArtistLogo(json, name)
                } else null
            }
            val wdDeferred = async(Dispatchers.IO) {
                resolveWikidata(kind, uri, name, artist, markOnline)
            }
            val logoDeferred = async(Dispatchers.IO) {
                resolveLogopediaUrls(kind, name, artist, markOnline)
            }

            // Tier 1: TheAudioDB (curated transparent PNG wordmarks)
            tadbDeferred.await()?.let { url ->
                downloadAndStore(context, key, url, allowOpaque = true)?.let { file ->
                    wdDeferred.cancel()
                    logoDeferred.cancel()
                    return@coroutineScope file
                }
            }

            // Tier 2: Wikidata P154 logo image
            val wd = wdDeferred.await()
            wd?.logoUrl?.let { url ->
                downloadAndStore(context, key, url, allowOpaque = false)?.let { file ->
                    logoDeferred.cancel()
                    return@coroutineScope file
                }
            }

            // Tier 3: Logopedia (verified music categories — Hindia, Sheila On 7, Tulus, etc.)
            for (url in logoDeferred.await()) {
                downloadAndStore(context, key, url, allowOpaque = false)?.let { file ->
                    return@coroutineScope file
                }
            }

            // Tier 4: Wikidata P109 official signature fallback
            wd?.signatureUrl?.let { url ->
                downloadAndStore(context, key, url, allowOpaque = false)?.let { file ->
                    return@coroutineScope file
                }
            }
        } else {
            val cleanAlbum = cleanAlbumQuery(name)
            val wdDeferred = async(Dispatchers.IO) {
                resolveWikidata(kind, uri, cleanAlbum, artist, markOnline)
            }
            val logoDeferred = async(Dispatchers.IO) {
                resolveLogopediaUrls(kind, cleanAlbum, artist, markOnline)
            }

            // Tier 1: Wikidata P154 album logo
            val wd = wdDeferred.await()
            wd?.logoUrl?.let { url ->
                downloadAndStore(context, key, url, allowOpaque = false)?.let { file ->
                    logoDeferred.cancel()
                    return@coroutineScope file
                }
            }

            // Tier 2: Logopedia verified album/soundtrack logo
            for (url in logoDeferred.await()) {
                downloadAndStore(context, key, url, allowOpaque = false)?.let { file ->
                    return@coroutineScope file
                }
            }
        }

        // Only write negative cache when at least one upstream query actually succeeded online.
        if (anyNetworkSuccess.get()) {
            recordMiss(context, key)
        }
        null
    }

    private fun resolveWikidata(
        kind: Kind,
        uri: String,
        name: String,
        artist: String,
        onNetworkOk: () -> Unit,
    ): WikidataLogoMatch? {
        val spotifyProp = if (kind == Kind.ARTIST) "P1902" else "P2205"
        val spotifyId = extractSpotifyId(uri, if (kind == Kind.ARTIST) "artist" else "album")

        // 1. Exact Spotify ID statement match (100% unambiguous).
        if (spotifyId != null) {
            val searchUrl = "https://www.wikidata.org/w/api.php?action=query&list=search" +
                "&srsearch=${urlEncode("haswbstatement:$spotifyProp=$spotifyId")}&srlimit=3&format=json"
            val searchJson = getText(searchUrl)
            if (searchJson != null) {
                onNetworkOk()
                val ids = parseWikidataSearchIds(searchJson)
                if (ids.isNotEmpty()) {
                    val entityUrl = "https://www.wikidata.org/w/api.php?action=wbgetentities" +
                        "&ids=${ids.joinToString("|")}&props=claims|labels|aliases&format=json"
                    val entityJson = getText(entityUrl)
                    if (entityJson != null) {
                        // We already found the exact Wikidata entity for this Spotify ID;
                        // return immediately (even if it only has P109 or null) instead of wasting
                        // extra round trips on name-search fallbacks.
                        return parseWikidataEntityLogo(
                            json = entityJson,
                            entityIds = ids,
                            kind = kind,
                            expectedName = name,
                            expectedArtist = artist,
                            trustExactId = true,
                        )
                    }
                }
            }
        }

        // 2. Fallback name lookup (EN, then ID for Indonesian artists/albums) with strict music verification.
        for (lang in listOf("en", "id")) {
            val searchUrl = "https://www.wikidata.org/w/api.php?action=wbsearchentities" +
                "&search=${urlEncode(name)}&language=$lang&limit=6&format=json"
            val searchJson = getText(searchUrl) ?: continue
            onNetworkOk()
            val ids = parseWikidataSearchIds(searchJson)
            if (ids.isEmpty()) continue
            val entityUrl = "https://www.wikidata.org/w/api.php?action=wbgetentities" +
                "&ids=${ids.joinToString("|")}&props=claims|labels|aliases&format=json"
            val entityJson = getText(entityUrl) ?: continue
            val match = parseWikidataEntityLogo(
                json = entityJson,
                entityIds = ids,
                kind = kind,
                expectedName = name,
                expectedArtist = artist,
                trustExactId = false,
            )
            if (match != null && (match.logoUrl != null || match.signatureUrl != null)) {
                return match
            }
        }
        return null
    }

    private fun resolveLogopediaUrls(
        kind: Kind,
        name: String,
        artist: String,
        onNetworkOk: () -> Unit,
    ): List<String> {
        val candidateTitles = buildLogopediaCandidateTitles(kind, name, artist)
        val directMatch = queryLogopediaTitles(candidateTitles, kind, name, artist, onNetworkOk)
        val resolvedPage = directMatch ?: searchLogopediaFallback(kind, name, artist, onNetworkOk) ?: return emptyList()

        val urls = LinkedHashSet<String>()
        resolvedPage.imageUrl?.let { urls += it }

        // Always allow generator=images fallback if pageimages was absent or if we want a backup logo.
        if (resolvedPage.needsImagesFallback || urls.isEmpty()) {
            val imagesUrl = "https://logos.fandom.com/api.php?action=query&format=json&formatversion=2" +
                "&generator=images&titles=${urlEncode(resolvedPage.pageTitle)}&gimlimit=30" +
                "&prop=imageinfo&iiprop=url|mime|size&iiurlwidth=800"
            val imagesJson = getText(imagesUrl)
            if (imagesJson != null) {
                onNetworkOk()
                parseLogopediaImageInfo(imagesJson, name)?.let { urls += it }
            }
        }
        return urls.toList()
    }

    private fun queryLogopediaTitles(
        titles: List<String>,
        kind: Kind,
        name: String,
        artist: String,
        onNetworkOk: () -> Unit,
    ): LogopediaPageMatch? {
        if (titles.isEmpty()) return null
        val joined = titles.distinct().take(8).joinToString("|")
        val url = "https://logos.fandom.com/api.php?action=query&format=json&formatversion=2" +
            "&redirects=1&titles=${urlEncode(joined)}" +
            "&prop=pageimages|categories&pithumbsize=800&piprop=thumbnail|original&cllimit=100"
        val json = getText(url) ?: return null
        onNetworkOk()
        return parseLogopediaQueryPages(json, kind, name, artist)
    }

    private fun searchLogopediaFallback(
        kind: Kind,
        name: String,
        artist: String,
        onNetworkOk: () -> Unit,
    ): LogopediaPageMatch? {
        val query = if (kind == Kind.ALBUM && artist.isNotBlank()) "$name $artist" else name
        val url = "https://logos.fandom.com/api.php?action=query&format=json&formatversion=2" +
            "&list=search&srsearch=${urlEncode(query)}&srlimit=6"
        val json = getText(url) ?: return null
        onNetworkOk()
        val titles = parseLogopediaSearchTitles(json, name)
        if (titles.isEmpty()) return null
        return queryLogopediaTitles(titles, kind, name, artist, onNetworkOk)
    }

    private suspend fun downloadAndStore(
        context: Context,
        key: String,
        rawUrl: String,
        allowOpaque: Boolean,
    ): File? {
        val safeUrl = sanitizeHttpsUrl(rawUrl) ?: return null
        return diskLock.withLock {
            val dir = File(context.cacheDir, CACHE_DIR_NAME).apply { mkdirs() }
            val target = File(dir, "$key.png")
            val missFile = File(dir, "$key.miss")
            val tempRaw = runCatching { File.createTempFile("logo-raw-", ".tmp", dir) }.getOrNull()
                ?: return@withLock null
            val tempPng = runCatching { File.createTempFile("logo-out-", ".png", dir) }.getOrNull()
                ?: run { tempRaw.delete(); return@withLock null }
            try {
                val request = Request.Builder()
                    .url(safeUrl)
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "image/png,image/webp,image/jpeg,image/*;q=0.8")
                    .build()
                http.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) return@withLock null
                    val contentType = resp.header("Content-Type").orEmpty().lowercase(Locale.ROOT)
                    if (contentType.contains("svg") || contentType.contains("html") || contentType.contains("json")) {
                        return@withLock null
                    }
                    val body = resp.body ?: return@withLock null
                    if (body.contentLength() > MAX_DOWNLOAD_BYTES) return@withLock null
                    body.byteStream().use { input ->
                        tempRaw.outputStream().use { output ->
                            val buf = ByteArray(8192)
                            var total = 0
                            while (true) {
                                val read = input.read(buf)
                                if (read < 0) break
                                total += read
                                if (total > MAX_DOWNLOAD_BYTES) return@withLock null
                                output.write(buf, 0, read)
                            }
                        }
                    }
                }

                val ok = LogoImageProcessor.processLogoFile(tempRaw, tempPng, allowOpaque = allowOpaque)
                if (!ok) return@withLock null

                evictCacheIfNeeded(dir, tempPng.length(), keep = setOf(target, tempRaw, tempPng))
                if (target.exists()) target.delete()
                if (!tempPng.renameTo(target)) return@withLock null
                missFile.delete()
                memoryCache[key] = MemEntry.Hit(target, target.lastModified())
                runCatching { onLogoCached?.invoke(target) }
                target
            } catch (_: Throwable) {
                null
            } finally {
                tempRaw.delete()
                tempPng.delete()
            }
        }
    }

    private suspend fun recordMiss(context: Context, key: String) {
        diskLock.withLock {
            val now = System.currentTimeMillis()
            memoryCache[key] = MemEntry.Miss(now)
            runCatching {
                val dir = File(context.cacheDir, CACHE_DIR_NAME).apply { mkdirs() }
                val missFile = File(dir, "$key.miss")
                if (!missFile.exists()) missFile.createNewFile()
                missFile.setLastModified(now)
            }
        }
    }

    private fun evictCacheIfNeeded(dir: File, incomingBytes: Long, keep: Set<File>) {
        val files = dir.listFiles()?.filter { it !in keep }.orEmpty()
        var total = files.sumOf { it.length() }
        if (total + incomingBytes <= MAX_CACHE_BYTES) return
        for (old in files.sortedBy { it.lastModified() }) {
            if (total + incomingBytes <= MAX_CACHE_BYTES) break
            val size = old.length()
            if (old.delete()) total -= size
        }
    }

    private fun getText(url: String): String? = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            resp.body?.string()
        }
    }.getOrNull()

    private fun urlEncode(value: String): String = URLEncoder.encode(value, "UTF-8")

    // ============================================================================================
    // Pure Parsing & Matching Helpers (internal for thorough JVM unit tests)
    // ============================================================================================

    internal fun normalizeTitle(raw: String): String {
        val decomposed = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
        val noMarks = decomposed.replace(Regex("\\p{Mn}+"), "")
        return noMarks
            .lowercase(Locale.ROOT)
            .replace('&', ' ')
            .replace(Regex("[^\\p{L}\\p{Nd}\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    internal fun cleanAlbumQuery(raw: String): String {
        var s = raw.trim()
        val trailingParen = Regex(
            """\s*[\(\[]([^)\]]*(deluxe|remaster|expanded|special|bonus|anniversary|explicit|clean|edition|version|live|super|complete|collector|mono|stereo|instrumental|acoustic)[^)\]]*)[\)\]]\s*$""",
            RegexOption.IGNORE_CASE,
        )
        while (trailingParen.containsMatchIn(s)) {
            s = s.replace(trailingParen, "").trim()
        }
        val trailingDash = Regex(
            """\s*[-–—]\s*(deluxe|remaster|expanded|special|bonus|anniversary|explicit|edition|version|20\d\d\s+remaster|19\d\d\s+remaster).*$""",
            RegexOption.IGNORE_CASE,
        )
        s = s.replace(trailingDash, "").trim()
        return s.ifBlank { raw.trim() }
    }

    internal fun extractSpotifyId(uri: String, expectedType: String): String? {
        val prefix = "spotify:$expectedType:"
        if (!uri.startsWith(prefix)) return null
        val id = uri.removePrefix(prefix).substringBefore('?').substringBefore('/').trim()
        return id.takeIf { it.length in 15..32 && it.all { ch -> ch.isLetterOrDigit() } }
    }

    internal fun sanitizeHttpsUrl(raw: String?): String? {
        val trimmed = raw?.trim()?.ifEmpty { return null } ?: return null
        val https = if (trimmed.startsWith("http://", ignoreCase = true)) {
            "https://" + trimmed.substring(7)
        } else {
            trimmed
        }
        if (!https.startsWith("https://", ignoreCase = true)) return null
        if (https.length > 4096) return null
        return https
    }

    internal fun buildWikimediaFileUrl(fileName: String, widthPx: Int = 800): String {
        val clean = fileName.trim().removePrefix("File:").removePrefix("Image:").replace(' ', '_')
        val encoded = URLEncoder.encode(clean, "UTF-8").replace("+", "%20")
        return "https://commons.wikimedia.org/wiki/Special:FilePath/$encoded?width=$widthPx"
    }

    internal fun parseTheAudioDbArtistLogo(json: String, artistName: String): String? {
        val target = normalizeTitle(artistName)
        if (target.isBlank()) return null
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return null
        val artists = root.optJSONArray("artists") ?: return null
        for (i in 0 until artists.length()) {
            val item = artists.optJSONObject(i) ?: continue
            val logo = sanitizeHttpsUrl(item.optString("strArtistLogo", "")) ?: continue
            val main = normalizeTitle(item.optString("strArtist", ""))
            if (main == target) return logo
            val alts = item.optString("strArtistAlternate", "")
                .split(',', '/', '|', ';')
                .map { normalizeTitle(it) }
                .filter { it.isNotBlank() }
            if (target in alts) return logo
        }
        return null
    }

    internal fun parseWikidataSearchIds(json: String): List<String> {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return emptyList()
        val ids = LinkedHashSet<String>()
        // action=query&list=search format
        root.optJSONObject("query")?.optJSONArray("search")?.let { arr ->
            for (i in 0 until arr.length()) {
                val title = arr.optJSONObject(i)?.optString("title", "").orEmpty()
                if (title.startsWith("Q") && title.drop(1).all { it.isDigit() }) ids += title
            }
        }
        // action=wbsearchentities format
        root.optJSONArray("search")?.let { arr ->
            for (i in 0 until arr.length()) {
                val id = arr.optJSONObject(i)?.optString("id", "").orEmpty()
                if (id.startsWith("Q") && id.drop(1).all { it.isDigit() }) ids += id
            }
        }
        return ids.toList()
    }

    private val MUSIC_ARTIST_P31_IDS = setOf(
        "Q215380",   // musical group
        "Q2088357",  // musical ensemble
        "Q5741069",  // rock band
        "Q56816954", // heavy metal band
        "Q105756498",// musical duo
        "Q216337",   // boy band
        "Q641066",   // girl group
        "Q281643",   // musical trio
        "Q12973014", // rap group
        "Q9212979",  // musical duo/group
        "Q25110269", // pop group
        "Q1184718",  // indie rock band
        "Q61002",    // pseudonym / solo project
        "Q163740",   // band/org fallback only with music props
    )

    private val MUSIC_OCCUPATION_P106_IDS = setOf(
        "Q177220",   // singer
        "Q639669",   // musician
        "Q488205",   // singer-songwriter
        "Q2252262",  // rapper
        "Q183945",   // record producer
        "Q36834",    // composer
        "Q753110",   // songwriter
        "Q130857",   // disc jockey
        "Q2643890",  // vocalist
        "Q855091",   // guitarist
        "Q386854",   // drummer
        "Q486748",   // pianist
        "Q55960555", // recording artist
    )

    private val MUSIC_ALBUM_P31_IDS = setOf(
        "Q482994",   // album
        "Q208569",   // studio album
        "Q169930",   // extended play (EP)
        "Q209939",   // live album
        "Q222910",   // compilation album
        "Q24672043", // soundtrack album
        "Q217199",   // soundtrack
        "Q1892995",  // mixtape
        "Q134556",   // single
        "Q59481898", // remix album
    )

    internal fun parseWikidataEntityLogo(
        json: String,
        entityIds: List<String>,
        kind: Kind,
        expectedName: String,
        expectedArtist: String = "",
        trustExactId: Boolean = false,
    ): WikidataLogoMatch? {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return null
        val entities = root.optJSONObject("entities") ?: return null
        val targetNorm = normalizeTitle(expectedName)
        var fallbackSignature: String? = null

        for (qid in entityIds) {
            val entity = entities.optJSONObject(qid) ?: continue
            val claims = entity.optJSONObject("claims") ?: continue

            if (!trustExactId) {
                if (!matchesWikidataLabels(entity, targetNorm)) continue
                if (!isVerifiedMusicEntity(claims, kind)) continue
            }

            val logoFile = extractBestCommonsStringClaim(claims, "P154")
            val sigFile = if (kind == Kind.ARTIST) extractBestCommonsStringClaim(claims, "P109") else null

            if (logoFile != null) {
                return WikidataLogoMatch(
                    logoUrl = buildWikimediaFileUrl(logoFile, 800),
                    signatureUrl = sigFile?.let { buildWikimediaFileUrl(it, 800) },
                )
            }
            if (sigFile != null && fallbackSignature == null) {
                fallbackSignature = buildWikimediaFileUrl(sigFile, 800)
            }
        }
        return fallbackSignature?.let { WikidataLogoMatch(logoUrl = null, signatureUrl = it) }
    }

    private fun matchesWikidataLabels(entity: JSONObject, targetNorm: String): Boolean {
        if (targetNorm.isBlank()) return false
        entity.optJSONObject("labels")?.let { labels ->
            val keys = labels.keys()
            while (keys.hasNext()) {
                val lang = keys.next()
                val v = labels.optJSONObject(lang)?.optString("value", "").orEmpty()
                if (normalizeTitle(v) == targetNorm) return true
            }
        }
        entity.optJSONObject("aliases")?.let { aliases ->
            val keys = aliases.keys()
            while (keys.hasNext()) {
                val lang = keys.next()
                val arr = aliases.optJSONArray(lang) ?: continue
                for (i in 0 until arr.length()) {
                    val v = arr.optJSONObject(i)?.optString("value", "").orEmpty()
                    if (normalizeTitle(v) == targetNorm) return true
                }
            }
        }
        return false
    }

    private fun isVerifiedMusicEntity(claims: JSONObject, kind: Kind): Boolean {
        val p31 = extractEntityIdClaims(claims, "P31")
        return if (kind == Kind.ARTIST) {
            claims.has("P1902") || // Spotify artist ID
                claims.has("P434") || // MusicBrainz artist ID
                claims.has("P264") || // record label
                p31.any { it in MUSIC_ARTIST_P31_IDS } ||
                extractEntityIdClaims(claims, "P106").any { it in MUSIC_OCCUPATION_P106_IDS }
        } else {
            claims.has("P2205") || // Spotify album ID
                claims.has("P436") || // MusicBrainz release group ID
                p31.any { it in MUSIC_ALBUM_P31_IDS }
        }
    }

    private fun extractEntityIdClaims(claims: JSONObject, prop: String): Set<String> {
        val arr = claims.optJSONArray(prop) ?: return emptySet()
        val out = HashSet<String>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            if (obj.optString("rank") == "deprecated") continue
            val id = obj.optJSONObject("mainsnak")
                ?.optJSONObject("datavalue")
                ?.optJSONObject("value")
                ?.optString("id", "")
                .orEmpty()
            if (id.isNotBlank()) out += id
        }
        return out
    }

    private fun extractBestCommonsStringClaim(claims: JSONObject, prop: String): String? {
        val arr = claims.optJSONArray(prop) ?: return null
        var fallback: String? = null
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val rank = obj.optString("rank", "normal")
            if (rank == "deprecated") continue
            val value = obj.optJSONObject("mainsnak")
                ?.optJSONObject("datavalue")
                ?.optString("value", "")
                ?.trim()
                .orEmpty()
            if (value.isBlank()) continue
            val lower = value.lowercase(Locale.ROOT)
            if (!lower.endsWith(".svg") && !lower.endsWith(".png") && !lower.endsWith(".webp") && !lower.endsWith(".jpg") && !lower.endsWith(".jpeg")) {
                continue
            }
            if (rank == "preferred") return value
            if (fallback == null) fallback = value
        }
        return fallback
    }

    internal fun buildLogopediaCandidateTitles(kind: Kind, name: String, artist: String): List<String> {
        val out = LinkedHashSet<String>()
        val trimmed = name.trim()
        if (trimmed.isBlank()) return emptyList()
        if (kind == Kind.ARTIST) {
            out += trimmed
            out += "$trimmed (band)"
            out += "$trimmed (musician)"
            out += "$trimmed (singer)"
            out += "$trimmed (musical group)"
            out += "$trimmed (rapper)"
            val stripped = trimmed.trimStart('.', '!', '$', '#').trim()
            if (stripped.isNotBlank() && stripped != trimmed) {
                out += stripped
                out += "$stripped (band)"
            }
        } else {
            if (artist.isNotBlank()) {
                out += "$trimmed ($artist album)"
            }
            out += "$trimmed (album)"
            out += trimmed
            out += "$trimmed (EP)"
            out += "$trimmed (soundtrack)"
        }
        return out.toList()
    }

    private val ARTIST_DISAMBIG_KEYWORDS = listOf(
        "band", "musician", "singer", "rapper", "musical group", "musical project",
        "duo", "trio", "dj", "vocalist", "composer", "music", "artist", "record producer", "group",
    )

    private val ALBUM_DISAMBIG_KEYWORDS = listOf(
        "album", "ep", "mixtape", "soundtrack", "single", "record",
    )

    private val NON_MUSIC_DISAMBIG_KEYWORDS = listOf(
        "company", "corporation", "film", "movie", "video game", "game", "television",
        "tv series", "tv channel", "network", "software", "website", "airline", "bank",
        "restaurant", "automobile", "car", "magazine", "newspaper", "comic", "toy",
        "clothing", "shoe", "brand", "supermarket", "store", "hotel", "sports", "football",
        "university", "school", "book", "novel", "anime", "manga", "podcast",
    )

    private val ARTIST_CATEGORY_KEYWORDS = listOf(
        "musician", "band", "singer", "rapper", "music", "vocalist", "composer",
        "discograph", "record label", "dj", "hip hop", "hip-hop", "rock", "pop",
        "indie", "metal", "jazz", "k-pop", "j-pop", "boy band", "girl group",
        "musical", "choir", "orchestra", "songwriter", "edm", "electronic",
    )

    private val ALBUM_CATEGORY_KEYWORDS = listOf(
        "album", "soundtrack", "discograph", "mixtape", "extended play", "ep", "music",
    )

    internal fun parseLogopediaSearchTitles(json: String, expectedName: String): List<String> {
        val targetNorm = normalizeTitle(expectedName)
        if (targetNorm.isBlank()) return emptyList()
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return emptyList()
        val results = root.optJSONObject("query")?.optJSONArray("search") ?: return emptyList()
        val matched = LinkedHashSet<String>()
        for (i in 0 until results.length()) {
            val title = results.optJSONObject(i)?.optString("title", "").orEmpty().trim()
            if (title.isBlank()) continue
            val (base, _) = splitTitleDisambiguator(title)
            if (normalizeTitle(base) == targetNorm) {
                matched += title
            }
        }
        return matched.toList()
    }

    internal fun parseLogopediaQueryPages(
        json: String,
        kind: Kind,
        expectedName: String,
        expectedArtist: String = "",
    ): LogopediaPageMatch? {
        val targetNorm = normalizeTitle(expectedName)
        val artistNorm = normalizeTitle(expectedArtist)
        if (targetNorm.isBlank()) return null
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return null
        val pages = root.optJSONObject("query")?.optJSONArray("pages") ?: return null

        var bestMatch: LogopediaPageMatch? = null
        var bestScore = Int.MIN_VALUE

        for (i in 0 until pages.length()) {
            val page = pages.optJSONObject(i) ?: continue
            if (page.optBoolean("missing", false)) continue
            val title = page.optString("title", "").trim()
            if (title.isBlank()) continue

            val (baseTitle, disambig) = splitTitleDisambiguator(title)
            val baseNorm = normalizeTitle(baseTitle)
            if (baseNorm != targetNorm) continue

            val disambigLower = disambig.lowercase(Locale.ROOT)
            if (disambigLower.isNotBlank() && NON_MUSIC_DISAMBIG_KEYWORDS.any { disambigLower.contains(it) }) {
                continue
            }

            val categories = extractCategories(page)
            val hasMusicDisambig = if (kind == Kind.ARTIST) {
                disambigLower.isNotBlank() && ARTIST_DISAMBIG_KEYWORDS.any { disambigLower.contains(it) }
            } else {
                disambigLower.isNotBlank() && ALBUM_DISAMBIG_KEYWORDS.any { disambigLower.contains(it) }
            }
            val hasMusicCategory = if (kind == Kind.ARTIST) {
                categories.any { cat -> ARTIST_CATEGORY_KEYWORDS.any { kw -> cat.contains(kw) } }
            } else {
                categories.any { cat -> ALBUM_CATEGORY_KEYWORDS.any { kw -> cat.contains(kw) } }
            }

            if (!hasMusicDisambig && !hasMusicCategory) continue

            // For albums, if a different artist is named inside the parenthetical disambiguator, skip.
            if (kind == Kind.ALBUM && artistNorm.isNotBlank() && disambigLower.isNotBlank()) {
                val disambigWithoutType = normalizeTitle(
                    disambigLower.replace(Regex("\\b(album|ep|mixtape|soundtrack|single|record)\\b"), ""),
                )
                if (disambigWithoutType.isNotBlank() && !disambigWithoutType.contains(artistNorm) && !artistNorm.contains(disambigWithoutType)) {
                    continue
                }
            }

            val thumbUrl = sanitizeRasterImageUrl(page.optJSONObject("thumbnail")?.optString("source", ""))
            val origUrl = sanitizeRasterImageUrl(page.optJSONObject("original")?.optString("source", ""))
            val chosenUrl = thumbUrl ?: origUrl

            var score = 0
            if (hasMusicDisambig) score += 30
            if (hasMusicCategory) score += 20
            if (kind == Kind.ALBUM && artistNorm.isNotBlank() && normalizeTitle(disambig).contains(artistNorm)) score += 25
            if (chosenUrl != null) score += 10

            if (score > bestScore) {
                bestScore = score
                bestMatch = LogopediaPageMatch(
                    pageTitle = title,
                    imageUrl = chosenUrl,
                    needsImagesFallback = chosenUrl == null,
                )
            }
        }
        return bestMatch
    }

    private val IGNORED_WIKI_IMAGE_TOKENS = listOf(
        "logo_unavailable", "no_logo", "commons-logo", "flag_of", "flag-of", "stub",
        "padlock", "question", "disambig", "warning", "edit-", "edit_", "arrow",
        "star_icon", "wikipedia", "fandom", "wikia", "icon_", "_icon", "youtube",
        "spotify", "instagram", "twitter", "facebook", "tiktok", "apple_music",
        "soundcloud", "bandcamp", "ambox", "notice", "merge", "delete", "cleanup",
    )

    internal fun parseLogopediaImageInfo(json: String, expectedName: String): String? {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return null
        val pages = root.optJSONObject("query")?.optJSONArray("pages") ?: return null
        val nameTokens = normalizeTitle(expectedName)
            .split(' ')
            .filter { it.length >= 2 }

        var bestUrl: String? = null
        var bestScore = Int.MIN_VALUE

        for (i in 0 until pages.length()) {
            val page = pages.optJSONObject(i) ?: continue
            val fileTitle = page.optString("title", "").removePrefix("File:")
            val fileLower = fileTitle.lowercase(Locale.ROOT)
            if (fileLower.isBlank()) continue
            if (IGNORED_WIKI_IMAGE_TOKENS.any { fileLower.contains(it) }) continue

            val info = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
            val mime = info.optString("mime", "").lowercase(Locale.ROOT)
            val width = info.optInt("width", 0)
            val height = info.optInt("height", 0)
            if (width in 1..47 || height in 1..19) continue

            val thumbUrl = sanitizeHttpsUrl(info.optString("thumburl", ""))
            val rawUrl = sanitizeHttpsUrl(info.optString("url", ""))
            val url = when {
                mime.contains("svg") -> thumbUrl // Always require rasterized PNG thumbnail for SVGs.
                mime.contains("png") || mime.contains("webp") -> thumbUrl ?: rawUrl
                mime.contains("jpeg") || mime.contains("jpg") -> thumbUrl ?: rawUrl
                else -> null
            } ?: continue

            var score = 0
            val fileNorm = normalizeTitle(fileTitle)
            val tokenMatches = nameTokens.count { fileNorm.contains(it) }
            score += tokenMatches * 40
            if (mime.contains("svg") || mime.contains("png")) score += 20
            if (fileLower.contains("wordmark") || fileLower.contains("logo")) score += 15
            if (fileLower.contains("present") || fileLower.contains("current")) score += 25
            // Prefer the most recent era logo if filenames carry 4-digit years (1950..2035).
            // Use digit boundaries rather than \b because wiki filenames use underscores (e.g. Hindia_2023.svg).
            val years = Regex("(?<!\\d)(19[5-9]\\d|20[0-3]\\d)(?!\\d)")
                .findAll(fileTitle)
                .mapNotNull { it.groupValues[1].toIntOrNull() }
                .toList()
            years.maxOrNull()?.let { latestYear ->
                score += (latestYear - 1950) / 2
            }

            if (score > bestScore) {
                bestScore = score
                bestUrl = url
            }
        }
        return bestUrl
    }

    private fun splitTitleDisambiguator(title: String): Pair<String, String> {
        val m = Regex("""^(.*?)\s*\(([^)]+)\)\s*$""").find(title.trim()) ?: return title.trim() to ""
        return m.groupValues[1].trim() to m.groupValues[2].trim()
    }

    private fun extractCategories(page: JSONObject): List<String> {
        val arr = page.optJSONArray("categories") ?: return emptyList()
        val out = ArrayList<String>(arr.length())
        for (i in 0 until arr.length()) {
            val cat = arr.optJSONObject(i)?.optString("title", "").orEmpty()
                .removePrefix("Category:")
                .lowercase(Locale.ROOT)
                .trim()
            if (cat.isNotBlank()) out += cat
        }
        return out
    }

    internal fun sanitizeRasterImageUrl(raw: String?): String? {
        val url = sanitizeHttpsUrl(raw) ?: return null
        val pathOnly = url.substringBefore('?').lowercase(Locale.ROOT)
        // Reject raw unrasterized SVG URLs unless it's a scaled Wikia/Wikimedia thumbnail URL.
        val looksRawSvg = pathOnly.endsWith(".svg") || pathOnly.contains(".svg/")
        if (looksRawSvg && !url.contains("/scale-to-width", ignoreCase = true) && !url.contains("Special:FilePath", ignoreCase = true)) {
            return null
        }
        return url
    }
}
