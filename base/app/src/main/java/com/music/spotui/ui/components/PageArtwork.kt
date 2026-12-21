package com.music.spotui.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.myspoti.extensions.Artwork
import app.myspoti.extensions.ExtensionMediaHttp
import app.myspoti.extensions.SurfaceGuard
import com.music.spotui.data.api.ArtistLogoResolver
import com.music.spotui.data.preferences.EntityLogoPref
import com.music.spotui.extensions.Extensions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/**
 * Resolves page artwork for artist logos, album logos, and artist headers.
 * Installed artwork extensions take priority; when none provide an artist or album logo and
 * [EntityLogoPref.enabled] is on, Lobo automatically looks up official logos via
 * [ArtistLogoResolver] (TheAudioDB, Wikidata/Wikimedia Commons, and Logopedia).
 */
@Composable
fun rememberPageArtwork(slot: String, uri: String, name: String, artist: String = "", originalUrl: String? = null): File? {
    val registry by Extensions.registry.collectAsState()
    val providers by Extensions.artworkProviders.collectAsState()
    val tick by Extensions.blocksTick.collectAsState()
    val guard by SurfaceGuard.app.state.collectAsState()
    val builtinLogos = EntityLogoPref.enabled
    val context = LocalContext.current.applicationContext
    val isLogoSlot = slot == Artwork.ARTIST_LOGO || slot == Artwork.ALBUM_LOGO
    val initialCached = remember(slot, uri, name, artist, builtinLogos) {
        if (builtinLogos && isLogoSlot && name.isNotBlank()) {
            ArtistLogoResolver.peekCached(context, slot, uri, name, artist)
        } else null
    }
    return key(slot, uri, name, artist, originalUrl, registry, providers.artwork, providers.ready, tick, guard, builtinLogos) {
        val file by produceState<File?>(initialCached) {
            // 1. Extension override first (preserves installed third-party artwork extensions).
            var resolved: File? = null
            if (guard.isEmpty() && uri.isNotBlank()) {
                val input = Artwork.request(slot, uri, name, artist, originalUrl)
                val extUrl = Extensions.artwork(input)
                if (extUrl != null) {
                    resolved = loadArtwork(context, extUrl)
                }
            }
            // 2. Built-in multi-source official artist/album logo resolver.
            if (resolved == null && builtinLogos && isLogoSlot && name.isNotBlank()) {
                resolved = ArtistLogoResolver.resolve(context, slot, uri, name, artist)
            }
            value = resolved
        }
        file
    }
}

private val artworkCacheLock = Mutex()

/**
 * In-memory LRU cache of already-decoded logo bitmaps so prefetched or previously visited
 * artist/album logos render synchronously on frame 0 with zero text-to-logo flash.
 */
private val decodedLogoCache = object : LruCache<String, ImageBitmap>(48) {}

private fun peekDecodedLogo(file: File): ImageBitmap? =
    synchronized(decodedLogoCache) { decodedLogoCache.get(file.path) }

private fun decodeAndCacheLogo(file: File): ImageBitmap? {
    peekDecodedLogo(file)?.let { return it }
    if (!file.isFile) return null
    val bmp = runCatching { BitmapFactory.decodeFile(file.path)?.asImageBitmap() }.getOrNull() ?: return null
    synchronized(decodedLogoCache) { decodedLogoCache.put(file.path, bmp) }
    return bmp
}

private val logoWarmHookInstalled: Boolean = run {
    ArtistLogoResolver.onLogoCached = { file -> decodeAndCacheLogo(file) }
    true
}

/** Download through the extension media transport, including DNS and redirect checks, with bounded storage. */
private suspend fun loadArtwork(context: Context, url: String): File? = withContext(Dispatchers.IO) {
    artworkCacheLock.withLock {
        val dir = File(context.cacheDir, "page-artwork").apply { mkdirs() }
        val key = MessageDigest.getInstance("SHA-256").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }
        val target = File(dir, key)
        if (target.isFile && System.currentTimeMillis() - target.lastModified() < 7L * 24 * 60 * 60 * 1000) return@withLock target
        val temp = runCatching { File.createTempFile("download-", ".tmp", dir) }.getOrNull() ?: return@withLock null
        try {
            ExtensionMediaHttp().open(url).use { opened ->
                check(opened.response.isSuccessful)
                val body = opened.response.body ?: error("no image")
                require(body.contentLength() <= 8 * 1024 * 1024)
                body.byteStream().use { input -> temp.outputStream().use { output ->
                    val buffer = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= 8 * 1024 * 1024)
                        output.write(buffer, 0, count)
                    }
                } }
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(temp.path, bounds)
            require(bounds.outWidth in 1..8192 && bounds.outHeight in 1..8192 && bounds.outWidth.toLong() * bounds.outHeight <= 32_000_000)
            // Bound this cache to 32 MiB. It is separate from downloaded music.
            var bytes = dir.listFiles()?.filter { it != temp && it != target }?.sumOf { it.length() } ?: 0L
            for (old in dir.listFiles().orEmpty().filter { it != temp && it != target }.sortedBy { it.lastModified() }) {
                if (bytes + temp.length() <= 32L * 1024 * 1024) break
                val size = old.length()
                if (old.delete()) bytes -= size
            }
            check(temp.renameTo(target))
            target
        } catch (_: Exception) { null } finally { temp.delete() }
    }
}

/**
 * Displays the official artist/album logo prominently alongside a clean readable entity name
 * caption when a logo is available, smoothly falling back to [fallback] text when no source exists
 * or if decoding fails. Works cleanly in both Classic (left-aligned) and Immersive (centered) headers.
 */
@Composable
fun PageArtworkTitle(
    logo: File?,
    name: String,
    modifier: Modifier = Modifier,
    alignment: Alignment.Horizontal = Alignment.Start,
    maxLogoHeight: Dp = 76.dp,
    maxLogoWidth: Dp = 264.dp,
    subtitleColor: Color = Color.White.copy(alpha = 0.85f),
    captionFontFamily: FontFamily? = null,
    showNameCaption: Boolean = true,
    fallback: @Composable () -> Unit,
) {
    // Ensure the background prefetch bitmap-warmer hook is registered.
    val hookReady = logoWarmHookInstalled
    val initialBitmap = remember(logo?.path, hookReady) {
        logo?.let { peekDecodedLogo(it) }
    }
    // Decode cached local PNG off the main thread only on cold cache miss; warmed logos draw on frame 0.
    val decodedBitmap by produceState<ImageBitmap?>(initialValue = initialBitmap, key1 = logo?.path) {
        if (value != null && logo != null) return@produceState
        value = if (logo == null || !logo.isFile) {
            null
        } else {
            withContext(Dispatchers.IO) { decodeAndCacheLogo(logo) }
        }
    }

    Crossfade(
        targetState = decodedBitmap,
        animationSpec = tween(durationMillis = 220),
        label = "page-artwork-title",
    ) { bitmap ->
        if (bitmap == null) {
            fallback()
        } else {
            val aspect = (bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1).toFloat())
                .coerceIn(0.35f, 10f)
            val targetHeight = if (aspect < 1.6f) maxLogoHeight.coerceAtMost(64.dp) else maxLogoHeight
            val logoModifier = Modifier
                .widthIn(max = maxLogoWidth)
                .heightIn(min = 34.dp, max = targetHeight)
                .aspectRatio(aspect, matchHeightConstraintsFirst = aspect < 1.6f)

            val imageAlignment = when (alignment) {
                Alignment.CenterHorizontally -> Alignment.Center
                Alignment.End -> Alignment.CenterEnd
                else -> Alignment.CenterStart
            }
            val textAlign = when (alignment) {
                Alignment.CenterHorizontally -> TextAlign.Center
                Alignment.End -> TextAlign.End
                else -> TextAlign.Start
            }

            Column(
                modifier = modifier,
                horizontalAlignment = alignment,
            ) {
                Image(
                    bitmap = bitmap,
                    contentDescription = name,
                    alignment = imageAlignment,
                    contentScale = ContentScale.Fit,
                    filterQuality = FilterQuality.High,
                    modifier = logoModifier,
                )
                if (showNameCaption && name.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = name,
                        color = subtitleColor,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = captionFontFamily,
                        textAlign = textAlign,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
