package app.lobo.desktop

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
import java.awt.Image
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.imageio.ImageIO
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure-JVM parallel official artist & album logo resolver + dark-theme contrast processor for
 * Lobo Desktop (Windows & macOS). Mirrors Lobo Android's 4-tier engine (TheAudioDB, Wikidata P154,
 * Logopedia music-verified categories, Wikidata P109 signature fallback) using `BufferedImage`.
 */
class DesktopLogoResolver(
    dataDir: File,
) {
    enum class Kind { ARTIST, ALBUM }

    internal data class WikidataLogoMatch(val logoUrl: String? = null, val signatureUrl: String? = null)
    internal data class LogopediaPageMatch(val pageTitle: String, val imageUrl: String?, val needsImagesFallback: Boolean)
    internal data class ProcessedPixels(val pixels: IntArray, val width: Int, val height: Int)

    private sealed class MemEntry {
        data class Hit(val file: File, val ts: Long) : MemEntry()
        data class Miss(val ts: Long) : MemEntry()
    }

    private val cacheDir = File(dataDir, "entity-logos-v1").apply { mkdirs() }
    private val memoryCache = ConcurrentHashMap<String, MemEntry>()
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<File?>>()
    private val diskLock = Mutex()
    private val prefetchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefetchPermits = Semaphore(4)

    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun prefetch(kind: Kind, uri: String, name: String, artist: String = "") {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return
        if (peekCached(kind, uri, trimmed, artist) != null) return
        prefetchScope.launch {
            prefetchPermits.withPermit {
                runCatching { resolve(kind, uri, trimmed, artist) }
            }
        }
    }

    fun peekCached(kind: Kind, uri: String, name: String, artist: String = ""): File? {
        val key = cacheKey(kind, uri, name, artist) ?: return null
        val now = System.currentTimeMillis()
        when (val mem = memoryCache[key]) {
            is MemEntry.Hit -> if (mem.file.isFile && now - mem.ts < HIT_TTL_MS) return mem.file
            is MemEntry.Miss -> if (now - mem.ts < MISS_TTL_MS) return null
            null -> {}
        }
        val hit = File(cacheDir, "$key.png")
        if (hit.isFile && hit.length() > 0L && now - hit.lastModified() < HIT_TTL_MS) {
            memoryCache[key] = MemEntry.Hit(hit, hit.lastModified())
            return hit
        }
        return null
    }

    suspend fun resolve(kind: Kind, uri: String, name: String, artist: String = ""): File? {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return null
        val key = cacheKey(kind, uri, trimmed, artist) ?: return null

        peekCached(kind, uri, trimmed, artist)?.let { return it }
        val now = System.currentTimeMillis()
        val mem = memoryCache[key]
        if (mem is MemEntry.Miss && now - mem.ts < MISS_TTL_MS) return null

        val miss = File(cacheDir, "$key.miss")
        if (miss.isFile && now - miss.lastModified() < MISS_TTL_MS) {
            memoryCache[key] = MemEntry.Miss(miss.lastModified())
            return null
        }

        val deferred = CompletableDeferred<File?>()
        val existing = inFlight.putIfAbsent(key, deferred)
        if (existing != null) return existing.await()

        return try {
            val result = withContext(Dispatchers.IO) {
                fetchAndCache(kind, uri, trimmed, artist.trim(), key)
            }
            deferred.complete(result)
            result
        } catch (_: Throwable) {
            deferred.complete(null)
            null
        } finally {
            inFlight.remove(key, deferred)
        }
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
        kind: Kind,
        uri: String,
        name: String,
        artist: String,
        key: String,
    ): File? = coroutineScope {
        val anyOnline = AtomicBoolean(false)
        val markOnline: () -> Unit = { anyOnline.set(true) }

        if (kind == Kind.ARTIST) {
            val tadbDeferred = async(Dispatchers.IO) {
                val json = getText("https://www.theaudiodb.com/api/v1/json/123/search.php?s=${urlEncode(name)}")
                if (json != null) {
                    markOnline()
                    parseTheAudioDbArtistLogo(json, name)
                } else null
            }
            val wdDeferred = async(Dispatchers.IO) { resolveWikidata(kind, uri, name, artist, markOnline) }
            val logoDeferred = async(Dispatchers.IO) { resolveLogopediaUrls(kind, name, artist, markOnline) }

            tadbDeferred.await()?.let { url ->
                downloadAndStore(key, url, allowOpaque = true)?.let {
                    wdDeferred.cancel()
                    logoDeferred.cancel()
                    return@coroutineScope it
                }
            }
            val wd = wdDeferred.await()
            wd?.logoUrl?.let { url ->
                downloadAndStore(key, url, allowOpaque = false)?.let {
                    logoDeferred.cancel()
                    return@coroutineScope it
                }
            }
            for (url in logoDeferred.await()) {
                downloadAndStore(key, url, allowOpaque = false)?.let { return@coroutineScope it }
            }
            wd?.signatureUrl?.let { url ->
                downloadAndStore(key, url, allowOpaque = false)?.let { return@coroutineScope it }
            }
        } else {
            val cleanAlbum = cleanAlbumQuery(name)
            val wdDeferred = async(Dispatchers.IO) { resolveWikidata(kind, uri, cleanAlbum, artist, markOnline) }
            val logoDeferred = async(Dispatchers.IO) { resolveLogopediaUrls(kind, cleanAlbum, artist, markOnline) }

            val wd = wdDeferred.await()
            wd?.logoUrl?.let { url ->
                downloadAndStore(key, url, allowOpaque = false)?.let {
                    logoDeferred.cancel()
                    return@coroutineScope it
                }
            }
            for (url in logoDeferred.await()) {
                downloadAndStore(key, url, allowOpaque = false)?.let { return@coroutineScope it }
            }
        }

        if (anyOnline.get()) recordMiss(key)
        null
    }

    private fun resolveWikidata(kind: Kind, uri: String, name: String, artist: String, onOk: () -> Unit): WikidataLogoMatch? {
        val prop = if (kind == Kind.ARTIST) "P1902" else "P2205"
        val spotifyId = extractSpotifyId(uri, if (kind == Kind.ARTIST) "artist" else "album")
        if (spotifyId != null) {
            val sJson = getText("https://www.wikidata.org/w/api.php?action=query&list=search&srsearch=${urlEncode("haswbstatement:$prop=$spotifyId")}&srlimit=3&format=json")
            if (sJson != null) {
                onOk()
                val ids = parseWikidataSearchIds(sJson)
                if (ids.isNotEmpty()) {
                    val eJson = getText("https://www.wikidata.org/w/api.php?action=wbgetentities&ids=${ids.joinToString("|")}&props=claims|labels|aliases&format=json")
                    if (eJson != null) {
                        return parseWikidataEntityLogo(eJson, ids, kind, name, artist, trustExactId = true)
                    }
                }
            }
        }
        for (lang in listOf("en", "id")) {
            val sJson = getText("https://www.wikidata.org/w/api.php?action=wbsearchentities&search=${urlEncode(name)}&language=$lang&limit=6&format=json") ?: continue
            onOk()
            val ids = parseWikidataSearchIds(sJson)
            if (ids.isEmpty()) continue
            val eJson = getText("https://www.wikidata.org/w/api.php?action=wbgetentities&ids=${ids.joinToString("|")}&props=claims|labels|aliases&format=json") ?: continue
            val match = parseWikidataEntityLogo(eJson, ids, kind, name, artist, trustExactId = false)
            if (match != null && (match.logoUrl != null || match.signatureUrl != null)) return match
        }
        return null
    }

    private fun resolveLogopediaUrls(kind: Kind, name: String, artist: String, onOk: () -> Unit): List<String> {
        val direct = queryLogopediaTitles(buildLogopediaCandidateTitles(kind, name, artist), kind, name, artist, onOk)
        val page = direct ?: run {
            val q = if (kind == Kind.ALBUM && artist.isNotBlank()) "$name $artist" else name
            val sJson = getText("https://logos.fandom.com/api.php?action=query&format=json&formatversion=2&list=search&srsearch=${urlEncode(q)}&srlimit=6") ?: return emptyList()
            onOk()
            val titles = parseLogopediaSearchTitles(sJson, name)
            if (titles.isEmpty()) return emptyList()
            queryLogopediaTitles(titles, kind, name, artist, onOk)
        } ?: return emptyList()

        val urls = LinkedHashSet<String>()
        page.imageUrl?.let { urls += it }
        if (page.needsImagesFallback || urls.isEmpty()) {
            val imgJson = getText("https://logos.fandom.com/api.php?action=query&format=json&formatversion=2&generator=images&titles=${urlEncode(page.pageTitle)}&gimlimit=30&prop=imageinfo&iiprop=url|mime|size&iiurlwidth=800")
            if (imgJson != null) {
                onOk()
                parseLogopediaImageInfo(imgJson, name)?.let { urls += it }
            }
        }
        return urls.toList()
    }

    private fun queryLogopediaTitles(titles: List<String>, kind: Kind, name: String, artist: String, onOk: () -> Unit): LogopediaPageMatch? {
        if (titles.isEmpty()) return null
        val joined = titles.distinct().take(8).joinToString("|")
        val json = getText("https://logos.fandom.com/api.php?action=query&format=json&formatversion=2&redirects=1&titles=${urlEncode(joined)}&prop=pageimages|categories&pithumbsize=800&piprop=thumbnail|original&cllimit=100")
            ?: return null
        onOk()
        return parseLogopediaQueryPages(json, kind, name, artist)
    }

    private suspend fun downloadAndStore(key: String, rawUrl: String, allowOpaque: Boolean): File? {
        val safeUrl = sanitizeHttpsUrl(rawUrl) ?: return null
        return diskLock.withLock {
            val target = File(cacheDir, "$key.png")
            val missFile = File(cacheDir, "$key.miss")
            val tempPng = runCatching { File.createTempFile("logo-out-", ".png", cacheDir) }.getOrNull() ?: return@withLock null
            try {
                val req = Request.Builder()
                    .url(safeUrl)
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "image/png,image/jpeg,image/*;q=0.8")
                    .build()
                val bytes = http.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withLock null
                    val ct = resp.header("Content-Type").orEmpty().lowercase(Locale.ROOT)
                    if (ct.contains("svg") || ct.contains("html") || ct.contains("json")) return@withLock null
                    val body = resp.body ?: return@withLock null
                    if (body.contentLength() > MAX_DOWNLOAD_BYTES) return@withLock null
                    body.bytes()
                }
                if (bytes.isEmpty() || bytes.size > MAX_DOWNLOAD_BYTES) return@withLock null
                val src = ImageIO.read(ByteArrayInputStream(bytes)) ?: return@withLock null
                val processed = processBufferedImage(src, allowOpaque = allowOpaque) ?: return@withLock null
                if (!ImageIO.write(processed, "png", tempPng)) return@withLock null

                if (target.exists()) target.delete()
                if (!tempPng.renameTo(target)) return@withLock null
                missFile.delete()
                memoryCache[key] = MemEntry.Hit(target, target.lastModified())
                target
            } catch (_: Throwable) {
                null
            } finally {
                tempPng.delete()
            }
        }
    }

    private suspend fun recordMiss(key: String) = diskLock.withLock {
        val now = System.currentTimeMillis()
        memoryCache[key] = MemEntry.Miss(now)
        runCatching {
            val missFile = File(cacheDir, "$key.miss")
            if (!missFile.exists()) missFile.createNewFile()
            missFile.setLastModified(now)
        }
    }

    private fun getText(url: String): String? = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .build()
        http.newCall(req).execute().use { resp -> if (resp.isSuccessful) resp.body?.string() else null }
    }.getOrNull()

    private fun urlEncode(v: String): String = URLEncoder.encode(v, "UTF-8")

    companion object {
        private const val HIT_TTL_MS = 30L * 24 * 60 * 60 * 1000
        private const val MISS_TTL_MS = 3L * 24 * 60 * 60 * 1000
        private const val MAX_DOWNLOAD_BYTES = 6 * 1024 * 1024
        private const val MAX_DIM = 1024
        private const val USER_AGENT = "LoboMusicDesktop/1.0 (https://github.com/Goriorz/Lobo)"

        internal fun processBufferedImage(src: BufferedImage, allowOpaque: Boolean = false): BufferedImage? {
            val w = src.width
            val h = src.height
            if (w < 12 || h < 12 || w > 8192 || h > 8192) return null
            val argb = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
            val g = argb.createGraphics()
            g.drawImage(src, 0, 0, null)
            g.dispose()

            val pixels = IntArray(w * h)
            argb.getRGB(0, 0, w, h, pixels, 0, w)
            val processed = processPixels(pixels, w, h, allowOpaque) ?: return null

            val out = BufferedImage(processed.width, processed.height, BufferedImage.TYPE_INT_ARGB)
            out.setRGB(0, 0, processed.width, processed.height, processed.pixels, 0, processed.width)

            val longest = max(out.width, out.height)
            if (longest <= MAX_DIM) return out
            val scale = MAX_DIM.toDouble() / longest.toDouble()
            val nw = max(1, (out.width * scale).roundToInt())
            val nh = max(1, (out.height * scale).roundToInt())
            val scaled = BufferedImage(nw, nh, BufferedImage.TYPE_INT_ARGB)
            val sg = scaled.createGraphics()
            sg.drawImage(out.getScaledInstance(nw, nh, Image.SCALE_SMOOTH), 0, 0, null)
            sg.dispose()
            return scaled
        }

        internal fun processPixels(input: IntArray, width: Int, height: Int, allowOpaque: Boolean = false): ProcessedPixels? {
            if (width < 12 || height < 12 || input.size < width * height) return null
            val total = width * height
            val pixels = input.copyOf(total)
            var transparent = 0
            for (i in 0 until total) if (((pixels[i] ushr 24) and 0xFF) < 24) transparent++
            val transparentRatio = transparent.toFloat() / total.toFloat()
            var alreadyWhite = false

            if (transparentRatio < 0.03f) {
                var borderTotal = 0; var whiteB = 0; var blackB = 0
                fun check(px: Int) {
                    borderTotal++
                    val a = (px ushr 24) and 0xFF; val r = (px ushr 16) and 0xFF; val g = (px ushr 8) and 0xFF; val b = px and 0xFF
                    if (a >= 235) {
                        if (r >= 235 && g >= 235 && b >= 235) whiteB++
                        else if (r <= 20 && g <= 20 && b <= 20) blackB++
                    }
                }
                for (x in 0 until width) { check(pixels[x]); check(pixels[(height - 1) * width + x]) }
                for (y in 1 until height - 1) { check(pixels[y * width]); check(pixels[y * width + width - 1]) }
                val whiteRatioB = whiteB.toFloat() / max(1, borderTotal)
                val blackRatioB = blackB.toFloat() / max(1, borderTotal)

                if (whiteRatioB >= 0.85f) {
                    var fg = 0; var whiteAll = 0; var chromaSum = 0f
                    for (px in pixels) {
                        val r = (px ushr 16) and 0xFF; val g = (px ushr 8) and 0xFF; val b = px and 0xFF
                        if (r >= 235 && g >= 235 && b >= 235) whiteAll++ else {
                            fg++; chromaSum += (max(r, max(g, b)) - min(r, min(g, b))) / 255f
                        }
                    }
                    val fgRatio = fg.toFloat() / total
                    if (fgRatio < 0.005f || fgRatio > 0.78f) return null
                    if (fg > 0 && chromaSum / fg < 0.22f) {
                        for (i in pixels.indices) {
                            val px = pixels[i]; val r = (px ushr 16) and 0xFF; val g = (px ushr 8) and 0xFF; val b = px and 0xFF
                            val ink = ((1f - (0.2126f * r + 0.7152f * g + 0.0722f * b) / 255f) / 0.90f).coerceIn(0f, 1f)
                            pixels[i] = if (ink < 0.07f) 0x00FFFFFF else (((ink * 255f).roundToInt().coerceIn(0, 255)) shl 24) or 0x00FFFFFF
                        }
                        alreadyWhite = true
                    } else if (whiteAll.toFloat() / total >= 0.25f) {
                        floodRemoveBackground(pixels, width, height, whiteBg = true)
                    } else if (!allowOpaque) return null
                } else if (blackRatioB >= 0.85f) {
                    var fg = 0; var blackAll = 0; var chromaSum = 0f
                    for (px in pixels) {
                        val r = (px ushr 16) and 0xFF; val g = (px ushr 8) and 0xFF; val b = px and 0xFF
                        if (r <= 22 && g <= 22 && b <= 22) blackAll++ else {
                            fg++; chromaSum += (max(r, max(g, b)) - min(r, min(g, b))) / 255f
                        }
                    }
                    val fgRatio = fg.toFloat() / total
                    if (fgRatio < 0.005f || fgRatio > 0.78f) return null
                    if (blackAll.toFloat() / total >= 0.25f) {
                        if (fg > 0 && chromaSum / fg < 0.20f) {
                            for (i in pixels.indices) {
                                val px = pixels[i]; val r = (px ushr 16) and 0xFF; val g = (px ushr 8) and 0xFF; val b = px and 0xFF
                                val ink = (((0.2126f * r + 0.7152f * g + 0.0722f * b) / 255f) / 0.90f).coerceIn(0f, 1f)
                                pixels[i] = if (ink < 0.07f) 0x00FFFFFF else (((ink * 255f).roundToInt().coerceIn(0, 255)) shl 24) or 0x00FFFFFF
                            }
                            alreadyWhite = true
                        } else {
                            floodRemoveBackground(pixels, width, height, whiteBg = false)
                        }
                    } else if (!allowOpaque) return null
                } else if (!allowOpaque) {
                    return null
                }
            }

            // Trim transparent padding
            var minX = width; var minY = height; var maxX = -1; var maxY = -1
            for (y in 0 until height) {
                val off = y * width
                for (x in 0 until width) {
                    if (((pixels[off + x] ushr 24) and 0xFF) > 14) {
                        if (x < minX) minX = x; if (x > maxX) maxX = x
                        if (y < minY) minY = y; if (y > maxY) maxY = y
                    }
                }
            }
            if (maxX < minX || maxY < minY) return null
            val left = max(0, minX - 2); val top = max(0, minY - 2)
            val right = min(width - 1, maxX + 2); val bottom = min(height - 1, maxY + 2)
            val outW = right - left + 1; val outH = bottom - top + 1
            if (outW < 12 || outH < 8) return null
            val aspect = outW.toFloat() / outH.toFloat()
            if (aspect > 18f || aspect < 0.15f) return null

            val out = IntArray(outW * outH)
            for (y in 0 until outH) System.arraycopy(pixels, (top + y) * width + left, out, y * outW, outW)

            if (!alreadyWhite) {
                var wSum = 0.0; var lumSum = 0.0; var chSum = 0.0
                for (px in out) {
                    val a = (px ushr 24) and 0xFF
                    if (a < 48) continue
                    val r = (px ushr 16) and 0xFF; val g = (px ushr 8) and 0xFF; val b = px and 0xFF
                    val wgt = a / 255.0
                    wSum += wgt
                    lumSum += ((0.2126 * r + 0.7152 * g + 0.0722 * b) / 255.0) * wgt
                    chSum += ((max(r, max(g, b)) - min(r, min(g, b))) / 255.0) * wgt
                }
                if (wSum > 0.0) {
                    val meanLum = (lumSum / wSum).toFloat()
                    val meanChroma = (chSum / wSum).toFloat()
                    if (meanLum < 0.30f && meanChroma < 0.18f) {
                        for (i in out.indices) {
                            val px = out[i]; val a = (px ushr 24) and 0xFF
                            if (a == 0) continue
                            val r = 255 - ((px ushr 16) and 0xFF); val g = 255 - ((px ushr 8) and 0xFF); val b = 255 - (px and 0xFF)
                            out[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
                        }
                    } else if (meanLum < 0.18f && meanChroma < 0.35f) {
                        for (i in out.indices) {
                            val px = out[i]; val a = (px ushr 24) and 0xFF
                            if (a == 0) continue
                            val r = (px ushr 16) and 0xFF; val g = (px ushr 8) and 0xFF; val b = px and 0xFF
                            val nr = (r + (255 - r) * 0.72f).roundToInt().coerceIn(0, 255)
                            val ng = (g + (255 - g) * 0.72f).roundToInt().coerceIn(0, 255)
                            val nb = (b + (255 - b) * 0.72f).roundToInt().coerceIn(0, 255)
                            out[i] = (a shl 24) or (nr shl 16) or (ng shl 8) or nb
                        }
                    }
                }
            }
            return ProcessedPixels(out, outW, outH)
        }

        private fun floodRemoveBackground(pixels: IntArray, w: Int, h: Int, whiteBg: Boolean) {
            val total = w * h
            val visited = BooleanArray(total)
            val q = IntArray(total)
            var head = 0; var tail = 0
            fun isBg(px: Int): Boolean {
                val r = (px ushr 16) and 0xFF; val g = (px ushr 8) and 0xFF; val b = px and 0xFF
                return if (whiteBg) r >= 236 && g >= 236 && b >= 236 else r <= 20 && g <= 20 && b <= 20
            }
            fun enq(idx: Int) { if (!visited[idx] && isBg(pixels[idx])) { visited[idx] = true; q[tail++] = idx } }
            for (x in 0 until w) { enq(x); enq((h - 1) * w + x) }
            for (y in 1 until h - 1) { enq(y * w); enq(y * w + w - 1) }
            while (head < tail) {
                val idx = q[head++]
                pixels[idx] = pixels[idx] and 0x00FFFFFF
                val x = idx % w; val y = idx / w
                if (x > 0) enq(idx - 1); if (x + 1 < w) enq(idx + 1)
                if (y > 0) enq(idx - w); if (y + 1 < h) enq(idx + w)
            }
        }

        internal fun normalizeTitle(raw: String): String =
            Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
                .replace(Regex("\\p{Mn}+"), "")
                .lowercase(Locale.ROOT)
                .replace('&', ' ')
                .replace(Regex("[^\\p{L}\\p{Nd}\\s]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()

        internal fun cleanAlbumQuery(raw: String): String {
            var s = raw.trim()
            val trailingParen = Regex("""\s*[\(\[]([^)\]]*(deluxe|remaster|expanded|special|bonus|anniversary|explicit|clean|edition|version|live|super|complete|collector|mono|stereo|instrumental|acoustic)[^)\]]*)[\)\]]\s*$""", RegexOption.IGNORE_CASE)
            while (trailingParen.containsMatchIn(s)) s = s.replace(trailingParen, "").trim()
            val trailingDash = Regex("""\s*[-–—]\s*(deluxe|remaster|expanded|special|bonus|anniversary|explicit|edition|version|20\d\d\s+remaster|19\d\d\s+remaster).*$""", RegexOption.IGNORE_CASE)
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
            val t = raw?.trim()?.ifEmpty { return null } ?: return null
            val https = if (t.startsWith("http://", ignoreCase = true)) "https://" + t.substring(7) else t
            return https.takeIf { it.startsWith("https://", ignoreCase = true) && it.length <= 4096 }
        }

        internal fun sanitizeRasterImageUrl(raw: String?): String? {
            val url = sanitizeHttpsUrl(raw) ?: return null
            val pathOnly = url.substringBefore('?').lowercase(Locale.ROOT)
            val looksRawSvg = pathOnly.endsWith(".svg") || pathOnly.contains(".svg/")
            if (looksRawSvg && !url.contains("/scale-to-width", ignoreCase = true) && !url.contains("Special:FilePath", ignoreCase = true)) return null
            return url
        }

        internal fun buildWikimediaFileUrl(fileName: String, widthPx: Int = 800): String {
            val clean = fileName.trim().removePrefix("File:").removePrefix("Image:").replace(' ', '_')
            val encoded = URLEncoder.encode(clean, "UTF-8").replace("+", "%20")
            return "https://commons.wikimedia.org/wiki/Special:FilePath/$encoded?width=$widthPx"
        }

        internal fun parseTheAudioDbArtistLogo(json: String, artistName: String): String? {
            val target = normalizeTitle(artistName)
            if (target.isBlank()) return null
            val artists = runCatching { JSONObject(json).optJSONArray("artists") }.getOrNull() ?: return null
            for (i in 0 until artists.length()) {
                val item = artists.optJSONObject(i) ?: continue
                val logo = sanitizeHttpsUrl(item.optString("strArtistLogo", "")) ?: continue
                if (normalizeTitle(item.optString("strArtist", "")) == target) return logo
                val alts = item.optString("strArtistAlternate", "").split(',', '/', '|', ';').map { normalizeTitle(it) }
                if (target in alts) return logo
            }
            return null
        }

        internal fun parseWikidataSearchIds(json: String): List<String> {
            val root = runCatching { JSONObject(json) }.getOrNull() ?: return emptyList()
            val ids = LinkedHashSet<String>()
            root.optJSONObject("query")?.optJSONArray("search")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val t = arr.optJSONObject(i)?.optString("title", "").orEmpty()
                    if (t.startsWith("Q") && t.drop(1).all { it.isDigit() }) ids += t
                }
            }
            root.optJSONArray("search")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val id = arr.optJSONObject(i)?.optString("id", "").orEmpty()
                    if (id.startsWith("Q") && id.drop(1).all { it.isDigit() }) ids += id
                }
            }
            return ids.toList()
        }

        private val ARTIST_P31 = setOf("Q215380", "Q2088357", "Q5741069", "Q56816954", "Q105756498", "Q216337", "Q641066", "Q281643", "Q12973014", "Q9212979", "Q25110269", "Q1184718", "Q61002")
        private val ARTIST_P106 = setOf("Q177220", "Q639669", "Q488205", "Q2252262", "Q183945", "Q36834", "Q753110", "Q130857", "Q2643890", "Q55960555")
        private val ALBUM_P31 = setOf("Q482994", "Q208569", "Q169930", "Q209939", "Q222910", "Q24672043", "Q217199", "Q1892995", "Q134556", "Q59481898")

        internal fun parseWikidataEntityLogo(
            json: String,
            entityIds: List<String>,
            kind: Kind,
            expectedName: String,
            expectedArtist: String = "",
            trustExactId: Boolean = false,
        ): WikidataLogoMatch? {
            val entities = runCatching { JSONObject(json).optJSONObject("entities") }.getOrNull() ?: return null
            val targetNorm = normalizeTitle(expectedName)
            var fallbackSig: String? = null
            for (qid in entityIds) {
                val entity = entities.optJSONObject(qid) ?: continue
                val claims = entity.optJSONObject("claims") ?: continue
                if (!trustExactId) {
                    if (!matchesLabels(entity, targetNorm)) continue
                    val p31 = entityIdsOf(claims, "P31")
                    val ok = if (kind == Kind.ARTIST) {
                        claims.has("P1902") || claims.has("P434") || claims.has("P264") ||
                            p31.any { it in ARTIST_P31 } || entityIdsOf(claims, "P106").any { it in ARTIST_P106 }
                    } else {
                        claims.has("P2205") || claims.has("P436") || p31.any { it in ALBUM_P31 }
                    }
                    if (!ok) continue
                }
                val logoFile = bestCommonsClaim(claims, "P154")
                val sigFile = if (kind == Kind.ARTIST) bestCommonsClaim(claims, "P109") else null
                if (logoFile != null) return WikidataLogoMatch(buildWikimediaFileUrl(logoFile, 800), sigFile?.let { buildWikimediaFileUrl(it, 800) })
                if (sigFile != null && fallbackSig == null) fallbackSig = buildWikimediaFileUrl(sigFile, 800)
            }
            return fallbackSig?.let { WikidataLogoMatch(null, it) }
        }

        private fun matchesLabels(entity: JSONObject, targetNorm: String): Boolean {
            if (targetNorm.isBlank()) return false
            entity.optJSONObject("labels")?.let { labels ->
                val it = labels.keys()
                while (it.hasNext()) if (normalizeTitle(labels.optJSONObject(it.next())?.optString("value", "").orEmpty()) == targetNorm) return true
            }
            entity.optJSONObject("aliases")?.let { aliases ->
                val it = aliases.keys()
                while (it.hasNext()) {
                    val arr = aliases.optJSONArray(it.next()) ?: continue
                    for (i in 0 until arr.length()) if (normalizeTitle(arr.optJSONObject(i)?.optString("value", "").orEmpty()) == targetNorm) return true
                }
            }
            return false
        }

        private fun entityIdsOf(claims: JSONObject, prop: String): Set<String> {
            val arr = claims.optJSONArray(prop) ?: return emptySet()
            val out = HashSet<String>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                if (o.optString("rank") == "deprecated") continue
                val id = o.optJSONObject("mainsnak")?.optJSONObject("datavalue")?.optJSONObject("value")?.optString("id", "").orEmpty()
                if (id.isNotBlank()) out += id
            }
            return out
        }

        private fun bestCommonsClaim(claims: JSONObject, prop: String): String? {
            val arr = claims.optJSONArray(prop) ?: return null
            var fallback: String? = null
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val rank = o.optString("rank", "normal")
                if (rank == "deprecated") continue
                val v = o.optJSONObject("mainsnak")?.optJSONObject("datavalue")?.optString("value", "")?.trim().orEmpty()
                val lower = v.lowercase(Locale.ROOT)
                if (v.isBlank() || (!lower.endsWith(".svg") && !lower.endsWith(".png") && !lower.endsWith(".webp") && !lower.endsWith(".jpg") && !lower.endsWith(".jpeg"))) continue
                if (rank == "preferred") return v
                if (fallback == null) fallback = v
            }
            return fallback
        }

        private val ARTIST_DISAMBIG = listOf("band", "musician", "singer", "rapper", "musical group", "musical project", "duo", "trio", "dj", "vocalist", "composer", "music", "artist", "record producer", "group")
        private val ALBUM_DISAMBIG = listOf("album", "ep", "mixtape", "soundtrack", "single", "record")
        private val NON_MUSIC_DISAMBIG = listOf("company", "corporation", "film", "movie", "video game", "game", "television", "tv series", "tv channel", "network", "software", "website", "airline", "bank", "restaurant", "automobile", "car", "magazine", "newspaper", "comic", "toy", "clothing", "shoe", "brand", "supermarket", "store", "hotel", "sports", "football", "university", "school", "book", "novel", "anime", "manga", "podcast")
        private val ARTIST_CATS = listOf("musician", "band", "singer", "rapper", "music", "vocalist", "composer", "discograph", "record label", "dj", "hip hop", "hip-hop", "rock", "pop", "indie", "metal", "jazz", "k-pop", "j-pop", "boy band", "girl group", "musical", "choir", "orchestra", "songwriter", "edm", "electronic")
        private val ALBUM_CATS = listOf("album", "soundtrack", "discograph", "mixtape", "extended play", "ep", "music")
        private val IGNORED_FILES = listOf("logo_unavailable", "no_logo", "commons-logo", "flag_of", "flag-of", "stub", "padlock", "question", "disambig", "warning", "edit-", "edit_", "arrow", "star_icon", "wikipedia", "fandom", "wikia", "icon_", "_icon", "youtube", "spotify", "instagram", "twitter", "facebook", "tiktok", "apple_music", "soundcloud", "bandcamp", "ambox", "notice", "merge", "delete", "cleanup")

        internal fun buildLogopediaCandidateTitles(kind: Kind, name: String, artist: String): List<String> {
            val out = LinkedHashSet<String>()
            val t = name.trim()
            if (t.isBlank()) return emptyList()
            if (kind == Kind.ARTIST) {
                out += t; out += "$t (band)"; out += "$t (musician)"; out += "$t (singer)"; out += "$t (musical group)"; out += "$t (rapper)"
                val stripped = t.trimStart('.', '!', '$', '#').trim()
                if (stripped.isNotBlank() && stripped != t) { out += stripped; out += "$stripped (band)" }
            } else {
                if (artist.isNotBlank()) out += "$t ($artist album)"
                out += "$t (album)"; out += t; out += "$t (EP)"; out += "$t (soundtrack)"
            }
            return out.toList()
        }

        internal fun parseLogopediaSearchTitles(json: String, expectedName: String): List<String> {
            val targetNorm = normalizeTitle(expectedName)
            val results = runCatching { JSONObject(json).optJSONObject("query")?.optJSONArray("search") }.getOrNull() ?: return emptyList()
            val out = LinkedHashSet<String>()
            for (i in 0 until results.length()) {
                val title = results.optJSONObject(i)?.optString("title", "").orEmpty().trim()
                if (title.isBlank()) continue
                val (base, _) = splitTitle(title)
                if (normalizeTitle(base) == targetNorm) out += title
            }
            return out.toList()
        }

        internal fun parseLogopediaQueryPages(json: String, kind: Kind, expectedName: String, expectedArtist: String = ""): LogopediaPageMatch? {
            val targetNorm = normalizeTitle(expectedName)
            val artistNorm = normalizeTitle(expectedArtist)
            val pages = runCatching { JSONObject(json).optJSONObject("query")?.optJSONArray("pages") }.getOrNull() ?: return null
            var best: LogopediaPageMatch? = null
            var bestScore = Int.MIN_VALUE
            for (i in 0 until pages.length()) {
                val page = pages.optJSONObject(i) ?: continue
                if (page.optBoolean("missing", false)) continue
                val title = page.optString("title", "").trim()
                val (base, disambig) = splitTitle(title)
                if (normalizeTitle(base) != targetNorm) continue
                val dLow = disambig.lowercase(Locale.ROOT)
                if (dLow.isNotBlank() && NON_MUSIC_DISAMBIG.any { dLow.contains(it) }) continue
                val cats = buildList {
                    val arr = page.optJSONArray("categories")
                    if (arr != null) for (c in 0 until arr.length()) {
                        val s = arr.optJSONObject(c)?.optString("title", "").orEmpty().removePrefix("Category:").lowercase(Locale.ROOT).trim()
                        if (s.isNotBlank()) add(s)
                    }
                }
                val hasDis = dLow.isNotBlank() && (if (kind == Kind.ARTIST) ARTIST_DISAMBIG else ALBUM_DISAMBIG).any { dLow.contains(it) }
                val hasCat = cats.any { cat -> (if (kind == Kind.ARTIST) ARTIST_CATS else ALBUM_CATS).any { cat.contains(it) } }
                if (!hasDis && !hasCat) continue
                val url = sanitizeRasterImageUrl(page.optJSONObject("thumbnail")?.optString("source", ""))
                    ?: sanitizeRasterImageUrl(page.optJSONObject("original")?.optString("source", ""))
                var score = 0
                if (hasDis) score += 30
                if (hasCat) score += 20
                if (kind == Kind.ALBUM && artistNorm.isNotBlank() && normalizeTitle(disambig).contains(artistNorm)) score += 25
                if (url != null) score += 10
                if (score > bestScore) {
                    bestScore = score
                    best = LogopediaPageMatch(title, url, url == null)
                }
            }
            return best
        }

        internal fun parseLogopediaImageInfo(json: String, expectedName: String): String? {
            val pages = runCatching { JSONObject(json).optJSONObject("query")?.optJSONArray("pages") }.getOrNull() ?: return null
            val tokens = normalizeTitle(expectedName).split(' ').filter { it.length >= 2 }
            var bestUrl: String? = null
            var bestScore = Int.MIN_VALUE
            for (i in 0 until pages.length()) {
                val page = pages.optJSONObject(i) ?: continue
                val fileTitle = page.optString("title", "").removePrefix("File:")
                val fLow = fileTitle.lowercase(Locale.ROOT)
                if (fLow.isBlank() || IGNORED_FILES.any { fLow.contains(it) }) continue
                val info = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
                val mime = info.optString("mime", "").lowercase(Locale.ROOT)
                val w = info.optInt("width", 0); val h = info.optInt("height", 0)
                if (w in 1..47 || h in 1..19) continue
                val thumb = sanitizeHttpsUrl(info.optString("thumburl", ""))
                val raw = sanitizeHttpsUrl(info.optString("url", ""))
                val url = when {
                    mime.contains("svg") -> thumb
                    mime.contains("png") || mime.contains("webp") || mime.contains("jpeg") || mime.contains("jpg") -> thumb ?: raw
                    else -> null
                } ?: continue
                var score = tokens.count { normalizeTitle(fileTitle).contains(it) } * 40
                if (mime.contains("svg") || mime.contains("png")) score += 20
                if (fLow.contains("wordmark") || fLow.contains("logo")) score += 15
                if (fLow.contains("present") || fLow.contains("current")) score += 25
                val years = Regex("(?<!\\d)(19[5-9]\\d|20[0-3]\\d)(?!\\d)").findAll(fileTitle).mapNotNull { it.groupValues[1].toIntOrNull() }.toList()
                years.maxOrNull()?.let { score += (it - 1950) / 2 }
                if (score > bestScore) { bestScore = score; bestUrl = url }
            }
            return bestUrl
        }

        private fun splitTitle(title: String): Pair<String, String> {
            val m = Regex("""^(.*?)\s*\(([^)]+)\)\s*$""").find(title.trim()) ?: return title.trim() to ""
            return m.groupValues[1].trim() to m.groupValues[2].trim()
        }
    }
}
