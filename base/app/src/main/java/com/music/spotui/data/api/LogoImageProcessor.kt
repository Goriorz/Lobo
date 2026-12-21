package com.music.spotui.data.api

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Post-processes downloaded artist/album logos so they look crisp and native on Lobo's dark
 * Classic & Immersive headers:
 * - Rejects opaque full-color photos/covers accidentally returned by wiki thumbnails.
 * - Converts monochrome or flat logos on solid white/black canvases to clean transparent PNGs.
 * - Trims excess transparent padding so wide wordmarks fill the header cleanly.
 * - Recolors dark monochrome logos (e.g., black SVG/PNG wordmarks & signatures from Wikimedia
 *   and Logopedia) to crisp luminous white while preserving alpha and keeping colorful logos intact.
 */
object LogoImageProcessor {

    internal data class ProcessedPixels(
        val pixels: IntArray,
        val width: Int,
        val height: Int,
    )

    private const val MAX_DIM = 1024
    private const val MIN_DIM = 12
    private const val MIN_BOUND_W = 12
    private const val MIN_BOUND_H = 8

    fun processLogoFile(
        sourceFile: File,
        outputFile: File,
        allowOpaque: Boolean = false,
    ): Boolean {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(sourceFile.path, bounds)
        val rawW = bounds.outWidth
        val rawH = bounds.outHeight
        if (rawW !in MIN_DIM..8192 || rawH !in MIN_DIM..8192) return false
        if (rawW.toLong() * rawH.toLong() > 32_000_000L) return false

        var sampleSize = 1
        while (rawW / (sampleSize * 2) >= MAX_DIM || rawH / (sampleSize * 2) >= MAX_DIM) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeFile(sourceFile.path, decodeOpts) ?: return false
        val argb = if (decoded.config == Bitmap.Config.ARGB_8888) {
            decoded
        } else {
            val copy = decoded.copy(Bitmap.Config.ARGB_8888, false)
            decoded.recycle()
            copy ?: return false
        }

        try {
            val w = argb.width
            val h = argb.height
            val pixels = IntArray(w * h)
            argb.getPixels(pixels, 0, w, 0, 0, w, h)
            val processed = processPixels(pixels, w, h, allowOpaque = allowOpaque) ?: return false

            val outBitmap = Bitmap.createBitmap(
                processed.width,
                processed.height,
                Bitmap.Config.ARGB_8888,
            )
            try {
                outBitmap.setPixels(
                    processed.pixels,
                    0,
                    processed.width,
                    0,
                    0,
                    processed.width,
                    processed.height,
                )
                val finalBitmap = downscaleIfNeeded(outBitmap, MAX_DIM)
                try {
                    FileOutputStream(outputFile).use { fos ->
                        if (!finalBitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)) return false
                    }
                    return outputFile.isFile && outputFile.length() > 0L
                } finally {
                    if (finalBitmap !== outBitmap) finalBitmap.recycle()
                }
            } finally {
                outBitmap.recycle()
            }
        } catch (_: Throwable) {
            return false
        } finally {
            argb.recycle()
        }
    }

    private fun downscaleIfNeeded(src: Bitmap, maxEdge: Int): Bitmap {
        val w = src.width
        val h = src.height
        val longest = max(w, h)
        if (longest <= maxEdge) return src
        val scale = maxEdge.toFloat() / longest.toFloat()
        val nw = max(1, (w * scale).roundToInt())
        val nh = max(1, (h * scale).roundToInt())
        return Bitmap.createScaledBitmap(src, nw, nh, true)
    }

    /**
     * Pure-JVM pixel processing pipeline (unit-tested directly without Android Bitmap).
     */
    internal fun processPixels(
        input: IntArray,
        width: Int,
        height: Int,
        allowOpaque: Boolean = false,
    ): ProcessedPixels? {
        if (width < MIN_DIM || height < MIN_DIM || input.size < width * height) return null
        val total = width * height
        val pixels = input.copyOf(total)

        var transparentCount = 0
        for (i in 0 until total) {
            if (((pixels[i] ushr 24) and 0xFF) < 24) transparentCount++
        }
        val transparentRatio = transparentCount.toFloat() / total.toFloat()

        // Step 1: Handle opaque images (either knock out solid white/black logo canvas or reject photo).
        var alreadyRecoloredToWhite = false
        if (transparentRatio < 0.03f) {
            val border = analyzeBorder(pixels, width, height)
            when {
                border.whiteRatio >= 0.85f -> {
                    val fg = analyzeForegroundOnWhite(pixels)
                    if (fg.fgRatio < 0.005f || fg.fgRatio > 0.78f) return null
                    if (fg.meanChroma < 0.22f) {
                        // Monochrome dark logo on solid white background -> crisp transparent white logo.
                        convertMonochromeOnWhiteToTransparentWhite(pixels)
                        alreadyRecoloredToWhite = true
                    } else if (fg.whiteRatio >= 0.25f) {
                        // Colorful logo on solid white canvas -> flood-fill border white to transparent.
                        removeConnectedBackground(pixels, width, height, whiteBg = true)
                    } else {
                        if (!allowOpaque) return null
                    }
                }
                border.blackRatio >= 0.85f -> {
                    val fg = analyzeForegroundOnBlack(pixels)
                    if (fg.fgRatio < 0.005f || fg.fgRatio > 0.78f) return null
                    if (fg.blackRatio >= 0.25f) {
                        if (fg.meanChroma < 0.20f) {
                            convertMonochromeOnBlackToTransparentWhite(pixels)
                            alreadyRecoloredToWhite = true
                        } else {
                            removeConnectedBackground(pixels, width, height, whiteBg = false)
                        }
                    } else {
                        if (!allowOpaque) return null
                    }
                }
                else -> {
                    if (!allowOpaque) return null
                }
            }
        }

        // Step 2: Trim transparent margins tightly (+2px AA safety pad).
        val cropped = trimTransparentPadding(pixels, width, height) ?: return null
        val aspect = cropped.width.toFloat() / cropped.height.toFloat()
        if (cropped.width < MIN_BOUND_W || cropped.height < MIN_BOUND_H) return null
        if (aspect > 18f || aspect < 0.15f) return null

        // Step 3: Ensure dark monochrome logos remain clearly readable on dark themes.
        if (!alreadyRecoloredToWhite) {
            normalizeDarkLogoContrast(cropped.pixels)
        }

        return cropped
    }

    private data class BorderStats(val whiteRatio: Float, val blackRatio: Float)

    private fun analyzeBorder(pixels: IntArray, w: Int, h: Int): BorderStats {
        var borderTotal = 0
        var white = 0
        var black = 0
        fun check(px: Int) {
            borderTotal++
            val a = (px ushr 24) and 0xFF
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF
            if (a >= 235) {
                if (r >= 235 && g >= 235 && b >= 235) white++
                else if (r <= 20 && g <= 20 && b <= 20) black++
            }
        }
        for (x in 0 until w) {
            check(pixels[x])
            check(pixels[(h - 1) * w + x])
        }
        for (y in 1 until h - 1) {
            check(pixels[y * w])
            check(pixels[y * w + (w - 1)])
        }
        val denom = max(1, borderTotal).toFloat()
        return BorderStats(white / denom, black / denom)
    }

    private data class CanvasStats(
        val fgRatio: Float,
        val whiteRatio: Float,
        val blackRatio: Float,
        val meanChroma: Float,
    )

    private fun analyzeForegroundOnWhite(pixels: IntArray): CanvasStats {
        var white = 0
        var fg = 0
        var chromaSum = 0f
        for (px in pixels) {
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF
            if (r >= 235 && g >= 235 && b >= 235) {
                white++
            } else {
                fg++
                chromaSum += (max(r, max(g, b)) - min(r, min(g, b))) / 255f
            }
        }
        val total = max(1, pixels.size).toFloat()
        return CanvasStats(
            fgRatio = fg / total,
            whiteRatio = white / total,
            blackRatio = 0f,
            meanChroma = if (fg > 0) chromaSum / fg else 0f,
        )
    }

    private fun analyzeForegroundOnBlack(pixels: IntArray): CanvasStats {
        var black = 0
        var fg = 0
        var chromaSum = 0f
        for (px in pixels) {
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF
            if (r <= 22 && g <= 22 && b <= 22) {
                black++
            } else {
                fg++
                chromaSum += (max(r, max(g, b)) - min(r, min(g, b))) / 255f
            }
        }
        val total = max(1, pixels.size).toFloat()
        return CanvasStats(
            fgRatio = fg / total,
            whiteRatio = 0f,
            blackRatio = black / total,
            meanChroma = if (fg > 0) chromaSum / fg else 0f,
        )
    }

    private fun convertMonochromeOnWhiteToTransparentWhite(pixels: IntArray) {
        for (i in pixels.indices) {
            val px = pixels[i]
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF
            val lum = (0.2126f * r + 0.7152f * g + 0.0722f * b) / 255f
            val ink = ((1f - lum) / 0.90f).coerceIn(0f, 1f)
            pixels[i] = if (ink < 0.07f) {
                0x00FFFFFF
            } else {
                val alpha = (ink * 255f).roundToInt().coerceIn(0, 255)
                (alpha shl 24) or 0x00FFFFFF
            }
        }
    }

    private fun convertMonochromeOnBlackToTransparentWhite(pixels: IntArray) {
        for (i in pixels.indices) {
            val px = pixels[i]
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF
            val lum = (0.2126f * r + 0.7152f * g + 0.0722f * b) / 255f
            val ink = (lum / 0.90f).coerceIn(0f, 1f)
            pixels[i] = if (ink < 0.07f) {
                0x00FFFFFF
            } else {
                val alpha = (ink * 255f).roundToInt().coerceIn(0, 255)
                (alpha shl 24) or 0x00FFFFFF
            }
        }
    }

    /** Flood-fills solid white or black background connected to the outer border to transparent. */
    private fun removeConnectedBackground(pixels: IntArray, w: Int, h: Int, whiteBg: Boolean) {
        val total = w * h
        val visited = BooleanArray(total)
        val queue = IntArray(total)
        var head = 0
        var tail = 0

        fun isBg(px: Int): Boolean {
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF
            return if (whiteBg) {
                r >= 236 && g >= 236 && b >= 236
            } else {
                r <= 20 && g <= 20 && b <= 20
            }
        }

        fun enqueue(idx: Int) {
            if (!visited[idx] && isBg(pixels[idx])) {
                visited[idx] = true
                queue[tail++] = idx
            }
        }

        for (x in 0 until w) {
            enqueue(x)
            enqueue((h - 1) * w + x)
        }
        for (y in 1 until h - 1) {
            enqueue(y * w)
            enqueue(y * w + (w - 1))
        }

        while (head < tail) {
            val idx = queue[head++]
            pixels[idx] = pixels[idx] and 0x00FFFFFF // alpha = 0
            val x = idx % w
            val y = idx / w
            if (x > 0) enqueue(idx - 1)
            if (x + 1 < w) enqueue(idx + 1)
            if (y > 0) enqueue(idx - w)
            if (y + 1 < h) enqueue(idx + w)
        }
    }

    internal fun trimTransparentPadding(pixels: IntArray, w: Int, h: Int): ProcessedPixels? {
        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1
        for (y in 0 until h) {
            val rowOffset = y * w
            for (x in 0 until w) {
                val alpha = (pixels[rowOffset + x] ushr 24) and 0xFF
                if (alpha > 14) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX < minX || maxY < minY) return null

        val pad = 2
        val left = max(0, minX - pad)
        val top = max(0, minY - pad)
        val right = min(w - 1, maxX + pad)
        val bottom = min(h - 1, maxY + pad)
        val outW = right - left + 1
        val outH = bottom - top + 1
        if (outW == w && outH == h) return ProcessedPixels(pixels, w, h)

        val out = IntArray(outW * outH)
        for (y in 0 until outH) {
            System.arraycopy(pixels, (top + y) * w + left, out, y * outW, outW)
        }
        return ProcessedPixels(out, outW, outH)
    }

    /**
     * Checks visible pixels; if the logo is dark monochrome (like a black SVG/PNG from a white
     * wiki page), inverts RGB cleanly to luminous white while preserving alpha & anti-aliasing.
     */
    internal fun normalizeDarkLogoContrast(pixels: IntArray) {
        var weightSum = 0.0
        var lumSum = 0.0
        var chromaSum = 0.0

        for (px in pixels) {
            val a = (px ushr 24) and 0xFF
            if (a < 48) continue
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF
            val w = a / 255.0
            val lum = (0.2126 * r + 0.7152 * g + 0.0722 * b) / 255.0
            val chroma = (max(r, max(g, b)) - min(r, min(g, b))) / 255.0
            weightSum += w
            lumSum += lum * w
            chromaSum += chroma * w
        }
        if (weightSum <= 0.0) return

        val meanLum = (lumSum / weightSum).toFloat()
        val meanChroma = (chromaSum / weightSum).toFloat()

        when {
            // Classic black / charcoal monochrome logo -> invert to crisp white on dark headers.
            meanLum < 0.30f && meanChroma < 0.18f -> {
                for (i in pixels.indices) {
                    val px = pixels[i]
                    val a = (px ushr 24) and 0xFF
                    if (a == 0) continue
                    val r = 255 - ((px ushr 16) and 0xFF)
                    val g = 255 - ((px ushr 8) and 0xFF)
                    val b = 255 - (px and 0xFF)
                    pixels[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
            // Very dark low-saturation tinted logo (e.g., deep navy) -> lift for AMOLED legibility.
            meanLum < 0.18f && meanChroma < 0.35f -> {
                for (i in pixels.indices) {
                    val px = pixels[i]
                    val a = (px ushr 24) and 0xFF
                    if (a == 0) continue
                    val r = ((px ushr 16) and 0xFF)
                    val g = ((px ushr 8) and 0xFF)
                    val b = (px and 0xFF)
                    val nr = (r + (255 - r) * 0.72f).roundToInt().coerceIn(0, 255)
                    val ng = (g + (255 - g) * 0.72f).roundToInt().coerceIn(0, 255)
                    val nb = (b + (255 - b) * 0.72f).roundToInt().coerceIn(0, 255)
                    pixels[i] = (a shl 24) or (nr shl 16) or (ng shl 8) or nb
                }
            }
        }
    }
}
