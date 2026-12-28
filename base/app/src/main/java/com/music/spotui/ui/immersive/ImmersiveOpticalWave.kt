package com.music.spotui.ui.immersive

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.music.spotui.ui.look.LocalSpatialParallax
import com.music.spotui.ui.look.SpatialParallaxPref
import com.music.spotui.ui.look.rememberReduceMotion
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin

/**
 * **Ref 1 Optical Micro-Dot RGB Chromatic Shimmer (`boyegorka` shader style)**:
 *
 * Closely reproduces the dense fine-pitch RGB LED micro-dot matrix + horizontal chromatic prism
 * dispersion seen in Pinterest Ref #1 (`pin/234187249371415762`):
 * 1. **Continuous Perimeter Micro-Dot Dispersion Aura**: A subtle, fine-grained prismatic RGB
 *    micro-dot rim breathes softly along the card's dark matte perimeter & corners (reacting to
 *    3D eye/head parallax so the optical refraction shifts as you tilt!).
 * 2. **State-Transition Sweeping Halftone Wave**: Whenever [triggerKey] changes (track switch,
 *    play/pause, lossless upgrade, panel toggle), a dense horizontal/diagonal micro-dot RGB wave
 *    (`cyan → emerald → gold → orange → magenta`) dissolves smoothly across the surface (`~760 ms`)
 *    with authentic RGB channel offset, then settles back to razor-sharp dark glass.
 */
@Composable
fun Modifier.immersiveRgbDotWave(
    triggerKey: Any?,
    enabled: Boolean = true,
    cornerRadius: Dp = 22.dp,
    intensity: Float = 1f,
    ambientRim: Boolean = true,
): Modifier {
    val reduce = rememberReduceMotion()
    val allow = enabled && !reduce && SpatialParallaxPref.opticalRgbWave
    val sweep = remember { Animatable(1f) }
    val firstRun = remember { booleanArrayOf(true) }
    val pose = LocalSpatialParallax.current

    val inf = rememberInfiniteTransition(label = "ref1Rim")
    val drift by inf.animateFloat(
        initialValue = 0f,
        targetValue = (PI * 2.0).toFloat(),
        animationSpec = infiniteRepeatable(tween(7_200, easing = LinearEasing), RepeatMode.Restart),
        label = "ref1Drift",
    )

    LaunchedEffect(triggerKey, allow) {
        if (!allow) return@LaunchedEffect
        if (firstRun[0]) {
            firstRun[0] = false
            return@LaunchedEffect
        }
        sweep.snapTo(0f)
        sweep.animateTo(1f, animationSpec = tween(durationMillis = 760, easing = FastOutSlowInEasing))
    }

    if (!allow) return this

    return this.drawWithContent {
        drawContent()
        val w = size.width
        val h = size.height
        if (w <= 4f || h <= 4f) return@drawWithContent

        val cr = cornerRadius.toPx()
        val p = sweep.value
        val waveActive = p > 0.002f && p < 0.998f
        val waveEnv = if (waveActive) sin(p * PI).toFloat().coerceIn(0f, 1f) * intensity else 0f

        // Fine optical micro-dot spacing (~4.5dp pitch just like Ref 1's tight LED matrix!)
        val pitch = 5.2.dp.toPx().coerceAtLeast(6f)
        val dotR = (pitch * 0.23f).coerceIn(1.1f, 2.3f)
        val rimDepth = 26.dp.toPx().coerceAtMost(min(w, h) * 0.24f)

        // 1) Crisp 1px matte-glass inner border + shifting prismatic dispersion edge
        val edgeShiftX = (sin(drift.toDouble()).toFloat() * 0.25f - pose.x * 0.4f) * w
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color(0xFF00D4FF).copy(alpha = (0.22f + 0.42f * waveEnv).coerceAtMost(0.75f)),
                    Color(0xFF28E07B).copy(alpha = (0.16f + 0.36f * waveEnv).coerceAtMost(0.65f)),
                    Color(0xFFFFB020).copy(alpha = (0.18f + 0.38f * waveEnv).coerceAtMost(0.70f)),
                    Color(0xFFFF3366).copy(alpha = (0.20f + 0.42f * waveEnv).coerceAtMost(0.75f)),
                    Color(0xFF5B6CFF).copy(alpha = (0.22f + 0.38f * waveEnv).coerceAtMost(0.70f)),
                ),
                start = Offset(edgeShiftX, 0f),
                end = Offset(w + edgeShiftX * 0.5f, h),
            ),
            cornerRadius = CornerRadius(cr, cr),
            style = Stroke(width = 1.dp.toPx()),
        )

        // 2) Fine micro-dot RGB matrix: subtle ambient perimeter rim + sweeping transition wavefront
        val bandCenter = -0.18f + p * 1.36f
        val bandHalf = 0.22f
        val fringe = (1.6.dp.toPx() + 1.8.dp.toPx() * waveEnv)
        val maxCols = (w / pitch).toInt().coerceAtMost(96)
        val maxRows = (h / pitch).toInt().coerceAtMost(140)
        val stepX = w / maxCols.coerceAtLeast(1)
        val stepY = h / maxRows.coerceAtLeast(1)

        var row = 0
        while (row < maxRows) {
            val y = (row + 0.5f) * stepY
            val yn = y / h
            val edgeY = min(y, h - y)
            var col = 0
            while (col < maxCols) {
                val x = (col + 0.5f) * stepX
                val xn = x / w
                val edgeX = min(x, w - x)
                val edgeDist = min(edgeX, edgeY)

                // Ambient border micro-dot falloff (concentrated cleanly along outer border & corners like Ref 1!)
                val rimAlpha = if (ambientRim && edgeDist < rimDepth) {
                    val f = 1f - (edgeDist / rimDepth)
                    val cornerBoost = if (edgeX < rimDepth * 1.3f && edgeY < rimDepth * 1.3f) 1.35f else 0.78f
                    val shimmer = 0.55f + 0.45f * sin(drift + xn * 5.2f + yn * 3.8f + pose.x * 2.4f)
                    (f * f * 0.26f * cornerBoost * shimmer * intensity).coerceIn(0f, 0.42f)
                } else 0f

                // Sweeping chromatic state-change wavefront
                val sweepAlpha = if (waveActive) {
                    val waveCoord = xn * 0.78f + yn * 0.22f
                    val d = abs(waveCoord - bandCenter)
                    if (d < bandHalf) {
                        val local = 1f - d / bandHalf
                        // Organic micro-dither modulation
                        val grain = 0.65f + 0.35f * sin(col * 1.7f + row * 2.3f + p * 14f)
                        (local * local * 0.62f * waveEnv * grain).coerceIn(0f, 0.72f)
                    } else 0f
                } else 0f

                val a = maxOf(rimAlpha, sweepAlpha)
                if (a > 0.035f) {
                    // Spectral hue position across the card (cool cyan/green -> warm gold/amber -> crimson/blue)
                    val phase = (xn * 1.4f + yn * 0.8f + sin(drift * 0.5f) * 0.25f) % 1f
                    val colA = when {
                        phase < 0.33f -> Color(0xFF00E5FF)
                        phase < 0.66f -> Color(0xFF2EFF8B)
                        else -> Color(0xFFFFB020)
                    }
                    val colB = when {
                        phase < 0.33f -> Color(0xFF6366F1)
                        phase < 0.66f -> Color(0xFFFFA000)
                        else -> Color(0xFFFF2E63)
                    }
                    val r = dotR * (0.75f + 0.45f * (a / 0.65f).coerceAtMost(1f))
                    // Tight horizontal chromatic aberration pair (Ref 1 signature RGB split!)
                    drawCircle(color = colA.copy(alpha = a * 0.85f), radius = r, center = Offset(x - fringe * 0.5f, y))
                    drawCircle(color = colB.copy(alpha = a * 0.80f), radius = r * 0.92f, center = Offset(x + fringe * 0.5f, y))
                }
                col++
            }
            row++
        }
    }
}
