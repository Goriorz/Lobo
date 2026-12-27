package com.music.spotui.data.offline

import com.music.spotui.extensions.MediaHttp

/**
 * The first bytes of upcoming or warmed songs an extension streams (an `audio-source` answer with
 * a url), kept in a small multi-slot LRU cache in memory so taps and skips start immediately
 * without waiting for a cold HTTP round-trip. Each head is served once and dropped once served or
 * stale. Anything unusual (no range support, a short file, an error) leaves no head, and the song
 * opens as before.
 */
internal object StreamHead {
    /** How much is read ahead per track. */
    const val BYTES = 512 * 1024
    /** Max tracks kept pre-warmed simultaneously (~3 MB cap). */
    private const val MAX_SLOTS = 6

    class Head(val key: String, val url: String, val bytes: ByteArray, val total: Long, val until: Long)

    private val slots = LinkedHashMap<String, Head>(MAX_SLOTS + 2, 0.75f, true)

    @Synchronized fun put(head: Head) {
        slots[head.key] = head
        while (slots.size > MAX_SLOTS) {
            val eldest = slots.entries.iterator().next().key
            slots.remove(eldest)
        }
    }

    @Synchronized fun hasFresh(key: String, url: String, now: Long = System.currentTimeMillis()): Boolean {
        val h = slots[key] ?: return false
        if (now >= h.until) {
            slots.remove(key)
            return false
        }
        return h.url == url
    }

    /**
     * The head of the song [key] read from [url], given once; null when there is none, it is of
     * another address, or it went stale ([Head.until]).
     */
    @Synchronized fun take(key: String, url: String, now: Long = System.currentTimeMillis()): Head? {
        val it = slots.entries.iterator()
        while (it.hasNext()) {
            if (now >= it.next().value.until) it.remove()
        }
        val h = slots.remove(key) ?: return null
        return h.takeIf { it.url == url && now < it.until }
    }

    /** Pre-warms either a DASH manifest (init + first segment) or a direct HTTP stream head. */
    fun warmStream(
        key: String,
        stream: app.myspoti.extensions.AudioStream,
        keepMs: Long = 10 * 60_000L,
        active: () -> Boolean = { true },
    ) {
        if (key.isBlank() || stream.webVideoId != null || stream.transform != null) return
        val manifest = stream.manifest
        if (manifest != null) {
            runCatching { DashLive.open(manifest, stream.headers, OfflineDownloader.DownloadUa).warm() }
            return
        }
        val url = stream.url
        if (!url.startsWith("http://") && !url.startsWith("https://")) return
        if (hasFresh(key, url)) return
        runCatching {
            fetch(key, url, stream.headers, System.currentTimeMillis() + stream.keepMs(keepMs), active)
        }
    }

    /** The total of a `Content-Range: bytes 0-524287/9876543`, or null. */
    fun total(contentRange: String?): Long? =
        contentRange?.takeIf { it.trim().startsWith("bytes 0-") }?.substringAfter('/')?.trim()?.toLongOrNull()

    /**
     * Reads the first [BYTES] of [url] (with the extension's [headers]) and keeps them for the
     * song [key] until [until]. Stops early, keeping nothing, once [active] says the song changed.
     */
    fun fetch(key: String, url: String, headers: Map<String, String>, until: Long, active: () -> Boolean) {
        // The safe client: no local address, redirects re-checked, the extension's headers kept on its own host only.
        MediaHttp.open(url, headers = headers, fixed = mapOf("Range" to "bytes=0-${BYTES - 1}")).use { c ->
            if (c.response.code != 206) return
            val total = total(c.response.header("Content-Range")) ?: return
            if (total <= BYTES) return
            val buf = ByteArray(BYTES)
            var at = 0
            c.response.body.byteStream().use { s ->
                while (at < BYTES) {
                    if (!active()) return
                    val n = s.read(buf, at, BYTES - at)
                    if (n < 0) break
                    at += n
                }
            }
            if (at == BYTES && active()) put(Head(key, url, buf, total, until))
        }
    }
}
