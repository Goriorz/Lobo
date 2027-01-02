package com.music.spotui.ui.look

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.util.Size
import android.view.Surface
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.myspoti.host.android.AppLog
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.tanh

// ============================================================================
// TUNING CONSTANTS — Adjust depth intensity, filter smoothness & calibration
// ============================================================================

/**
 * Central tuning parameters for Lobo's **Off-Axis Window-Box 3D Projection Engine**.
 *
 * Quick tuning guide:
 * - **Steadier when head is still** → decrease [ONE_EURO_MIN_CUTOFF_HZ] (e.g. `0.6f`).
 * - **Snappier on rapid head turns** → increase [ONE_EURO_BETA] (e.g. `0.75f`) or [SPRING_OMEGA] (`22f`).
 * - **Deeper "portal / hollow box" feel** → decrease [EYE_DISTANCE_NEUTRAL_DP] (e.g. `360f`) or
 *   increase [MAX_HEAD_TRAVEL_DP] (`175f`).
 * - **Subtler telephoto feel** → increase [EYE_DISTANCE_NEUTRAL_DP] (`560f`).
 */
object ParallaxTuning {
    /** One-Euro Filter base cutoff frequency (Hz) when head is nearly motionless. Lower = zero micro-jitter. */
    const val ONE_EURO_MIN_CUTOFF_HZ = 0.85f
    /** One-Euro Filter velocity sensitivity. Higher = lower lag during fast head movements. */
    const val ONE_EURO_BETA = 0.55f
    /** One-Euro Filter cutoff frequency (Hz) for smoothing the velocity derivative itself. */
    const val ONE_EURO_D_CUTOFF_HZ = 1.0f

    /** Critically damped spring angular frequency (rad/s, ζ = 1.0). Controls 120Hz display interpolation speed. */
    const val SPRING_OMEGA = 17.5f
    /** Slower critically damped spring frequency used when smoothly returning to center on face-tracking loss. */
    const val LOST_RETURN_OMEGA = 5.2f

    /** Smooth asymptotic clamp ceiling applied via `limit * tanh(v / limit)` so UI never hits a harsh stop. */
    const val SOFT_CLAMP_XY = 1.15f
    const val SOFT_CLAMP_Z = 0.62f
    const val SOFT_CLAMP_ROLL_DEG = 22f
    const val SOFT_CLAMP_ANGLE = 1.0f

    /** Blending weights for head orientation angles (turning nose left/right = yaw, nodding = pitch, ear-to-shoulder = roll). */
    const val YAW_TILT_BLEND = 0.52f
    const val PITCH_TILT_BLEND = 0.45f
    const val ROLL_HORIZON_WEIGHT = 0.34f
    /** Scales how strongly leaning closer/farther (head Z distance via IPD) expands FOV & foreground magnification. */
    const val Z_DISTANCE_ZOOM_GAIN = 1.18f

    /** Virtual resting eye-to-screen distance in dp (sets virtual camera FOV / frustum depth). */
    const val EYE_DISTANCE_NEUTRAL_DP = 350f
    /** Maximum lateral head travel mapped at `headX = ±1.0` in virtual screen-space dp. */
    const val MAX_HEAD_TRAVEL_DP = 136f
    /** Far-wall perspective compression factor so background layers (`Z < 0`) move slower than foreground (`Z > 0`). */
    const val BACKGROUND_PARALLAX_DAMPING = 0.42f

    /** Number of initial valid face frames averaged to auto-calibrate neutral resting posture (sitting/lying down). */
    const val CALIBRATION_FRAMES = 10
    /** If no face is detected for longer than this (e.g., low light), smoothly spring back to neutral `(0, 0, 0)`. */
    const val TRACKING_LOSS_TIMEOUT_MS = 550L
    /** Ultra-slow baseline drift adaptation when head stays nearly still so gradual slouching self-centers. */
    const val IDLE_DRIFT_ALPHA = 0.0007f
}

/**
 * Standard physical Z-space UI depth tiers (in dp relative to the phone glass focal plane `Z = 0dp`):
 * - Negative Z = recessed **behind** the glass (deep background wall; scaled up `1.16×` to prevent edge clipping).
 * - Zero Z = anchored **on** the focal plane (midground cards/content).
 * - Positive Z = floating **in front of** the glass (elevated artwork, foreground widgets & dynamic drop shadows).
 */
enum class SpatialZLayer(
    val zDp: Dp,
    val baseScale: Float,
    val maxTiltDeg: Float,
    val castDynamicShadow: Boolean,
) {
    /** Background layer (`Z = -100dp`): slowest anchored movement, `1.18×` overscan prevents edge clipping. */
    BACKGROUND(zDp = (-100).dp, baseScale = 1.18f, maxTiltDeg = 2.2f, castDynamicShadow = false),
    /** Deep atmospheric bloom (`Z = -150dp`): deeper parallax background with `1.30×` overscan. */
    DEEP_BACKGROUND(zDp = (-150).dp, baseScale = 1.30f, maxTiltDeg = 1.6f, castDynamicShadow = false),
    /** Midground UI cards & content (`Z = 0dp`): neutral focal plane with subtle perspective slant. */
    MIDGROUND(zDp = 0.dp, baseScale = 1.00f, maxTiltDeg = 4.2f, castDynamicShadow = false),
    /** Elevated hero card / album sleeve (`Z = +52dp`): pronounced opposite-to-head shift, tilt & dynamic shadow. */
    FOREGROUND_CARD(zDp = 52.dp, baseScale = 1.00f, maxTiltDeg = 11.5f, castDynamicShadow = true),
    /** Floating foreground widget / dock / badge (`Z = +76dp`): fastest shift, highest elevation & directional shadow. */
    FOREGROUND_WIDGET(zDp = 76.dp, baseScale = 1.00f, maxTiltDeg = 13.5f, castDynamicShadow = true),
}

// ============================================================================
// PREFERENCES & LIVE CALIBRATION CONTROLLER
// ============================================================================

/**
 * Shared preferences & live status for Lobo's **Off-Axis 3D Eye/Face-Tracking Parallax Engine**,
 * powering both **Immersive** and **Kinetic 3D**.
 */
object SpatialParallaxPref {
    private const val PREFS = "lobo_spatial_parallax"
    private const val KEY_IMMERSIVE_PARALLAX = "immersive_parallax_3d"
    private const val KEY_FACE_TRACKING = "face_tracking_3d"
    private const val KEY_DEPTH_STRENGTH = "depth_strength"
    private const val KEY_OPTICAL_RGB_WAVE = "optical_rgb_wave"

    var immersiveParallax by mutableStateOf(true)
        private set
    var faceTracking by mutableStateOf(false)
        private set
    /** Depth multiplier (`0.5f` subtle .. `2.4f` deep portal window). Default `1.35f`. */
    var depthStrength by mutableFloatStateOf(1.35f)
        private set
    /** Optical RGB dot-matrix shimmer wave on Immersive state transitions (Ref 1). */
    var opticalRgbWave by mutableStateOf(true)
        private set

    /** True while the front camera eye/face tracker has an active lock on the viewer. */
    var faceLocked by mutableStateOf(false)
        internal set

    /** True once resting neutral posture has finished auto-calibrating. */
    var calibrated by mutableStateOf(false)
        internal set

    /** Monotonic trigger incremented by [recenter] to immediately re-calibrate the neutral head center. */
    var recenterToken by mutableIntStateOf(0)
        private set

    @Volatile private var loaded = false

    fun ensureLoaded(context: Context) {
        if (loaded) return
        loaded = true
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        immersiveParallax = p.getBoolean(KEY_IMMERSIVE_PARALLAX, true)
        faceTracking = p.getBoolean(KEY_FACE_TRACKING, false)
        depthStrength = p.getFloat(KEY_DEPTH_STRENGTH, 1.35f).coerceIn(0.5f, 2.4f)
        opticalRgbWave = p.getBoolean(KEY_OPTICAL_RGB_WAVE, true)
    }

    fun setImmersiveParallax(context: Context, enabled: Boolean) {
        ensureLoaded(context)
        immersiveParallax = enabled
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_IMMERSIVE_PARALLAX, enabled).apply()
    }

    fun setFaceTracking(context: Context, enabled: Boolean) {
        ensureLoaded(context)
        faceTracking = enabled
        if (!enabled) {
            faceLocked = false
            calibrated = false
        }
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_FACE_TRACKING, enabled).apply()
    }

    fun setDepthStrength(context: Context, strength: Float) {
        ensureLoaded(context)
        val clamped = strength.coerceIn(0.5f, 2.4f)
        depthStrength = clamped
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putFloat(KEY_DEPTH_STRENGTH, clamped).apply()
    }

    fun setOpticalRgbWave(context: Context, enabled: Boolean) {
        ensureLoaded(context)
        opticalRgbWave = enabled
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_OPTICAL_RGB_WAVE, enabled).apply()
    }

    /**
     * Re-calibrates the user's current sitting or lying-down head posture as the neutral `(0, 0, 0)` center.
     * Call from Settings or any subtle UI re-center gesture.
     */
    fun recenter() {
        calibrated = false
        recenterToken++
    }

    fun hasCameraPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
}

// ============================================================================
// SMOOTHING FILTERS — True One-Euro (1€) Filter + Critically Damped Spring
// ============================================================================

/**
 * Exact **One-Euro Filter (1€ Filter)** (Casiez, Roussel & Vogel, CHI 2012):
 * - At rest (low velocity), cutoff stays near [minCutoffHz] → completely eliminates face-landmark micro-jitter.
 * - During rapid head turns (high velocity), cutoff rises dynamically via [beta] → near-zero perceived lag.
 */
internal class OneEuroFilter1D(
    private val minCutoffHz: Float = ParallaxTuning.ONE_EURO_MIN_CUTOFF_HZ,
    private val beta: Float = ParallaxTuning.ONE_EURO_BETA,
    private val dCutoffHz: Float = ParallaxTuning.ONE_EURO_D_CUTOFF_HZ,
) {
    private var hasPrev = false
    private var xPrev = 0f
    private var dxPrev = 0f

    private fun smoothingAlpha(dtSec: Float, cutoffHz: Float): Float {
        val tau = 1f / (2f * PI.toFloat() * cutoffHz.coerceAtLeast(0.01f))
        return 1f / (1f + tau / dtSec.coerceAtLeast(1e-4f))
    }

    fun filter(value: Float, dtSec: Float): Float {
        val dt = dtSec.coerceIn(0.002f, 0.25f)
        if (!hasPrev) {
            hasPrev = true
            xPrev = value
            dxPrev = 0f
            return value
        }
        // 1. Estimate and low-pass filter velocity derivative
        val rawDx = (value - xPrev) / dt
        val aD = smoothingAlpha(dt, dCutoffHz)
        val dxHat = dxPrev + aD * (rawDx - dxPrev)
        dxPrev = dxHat

        // 2. Compute velocity-adaptive cutoff frequency and smooth value
        val cutoff = minCutoffHz + beta * abs(dxHat)
        val aX = smoothingAlpha(dt, cutoff)
        val xHat = xPrev + aX * (value - xPrev)
        xPrev = xHat
        return xHat
    }

    fun reset(initial: Float = 0f) {
        hasPrev = false
        xPrev = initial
        dxPrev = 0f
    }
}

/**
 * Analytical **Critically Damped Spring (`ζ = 1.0`)**:
 * Unconditionally stable at any display refresh rate (60Hz–144Hz), eliminates 30Hz camera stair-stepping,
 * and glides smoothly back to neutral center `(0, 0)` with zero overshoot or bounce when tracking is lost.
 */
internal class CriticallyDampedSpring1D(initial: Float = 0f) {
    var position: Float = initial
        private set
    var velocity: Float = 0f
        private set

    fun step(target: Float, dtSec: Float, omega: Float = ParallaxTuning.SPRING_OMEGA): Float {
        val dt = dtSec.coerceIn(0.0005f, 0.05f)
        val delta = position - target
        val decay = exp((-omega * dt).toDouble()).toFloat()
        val newPos = target + (delta + (velocity + omega * delta) * dt) * decay
        val newVel = (velocity - (velocity + omega * delta) * omega * dt) * decay
        position = newPos
        velocity = newVel
        return newPos
    }

    fun snap(value: Float) {
        position = value
        velocity = 0f
    }
}

/** Smooth hyperbolic tangent ease-out clamp: 1:1 linear near center, asymptotically capped at `±limit`. */
internal fun softClamp(value: Float, limit: Float): Float {
    if (limit <= 0f) return 0f
    return limit * tanh((value / limit).toDouble()).toFloat()
}

// ============================================================================
// OFF-AXIS POSE STATE & MULTI-LAYER Z-SPACE TRANSFORM WRAPPERS
// ============================================================================

/**
 * Calibrated, jitter-free 6-DOF off-axis viewer eye/head pose:
 * - [headX]: viewer head lateral displacement (`-1` = viewer moved LEFT, `+1` = viewer moved RIGHT).
 * - [headY]: viewer head vertical displacement (`-1` = viewer moved UP, `+1` = viewer moved DOWN).
 * - [eyeDistanceNorm]: physical distance ratio from screen via Inter-Pupillary Distance (IPD) / face width
 *   (`1.0` = neutral, `< 1.0` = leaning CLOSER → wider FOV / deeper magnification, `> 1.0` = leaning BACK).
 * - [headRollDeg]: calibrated head roll tilt angle in degrees (`+` = right ear tilted down, `-` = left ear down).
 * - [headYaw]: calibrated head yaw turn (`-1` = looking/turning left, `+1` = turning right).
 * - [headPitch]: calibrated head pitch nod (`-1` = chin tilted up, `+1` = chin tilted down).
 * - [x], [y]: camera-inverted foreground parallax axes (`x = -headX`, `y = -headY`).
 * - [z]: proximity delta (`1f - eyeDistanceNorm`, positive when leaning closer to the phone).
 */
@Immutable
data class SpatialParallaxPose(
    val headX: Float = 0f,
    val headY: Float = 0f,
    val eyeDistanceNorm: Float = 1f,
    val headRollDeg: Float = 0f,
    val headYaw: Float = 0f,
    val headPitch: Float = 0f,
    val depthStrength: Float = 1.35f,
    val faceTracked: Boolean = false,
) {
    /** Camera-inverted lateral axis (`+` when head moves LEFT) for foreground parallax shift. */
    val x: Float get() = -headX
    /** Camera-inverted vertical axis (`+` when head moves UP) for foreground parallax shift. */
    val y: Float get() = -headY
    /** Normalized proximity delta (`> 0` leaning closer, `< 0` leaning farther). */
    val z: Float get() = (1f - eyeDistanceNorm).coerceIn(-0.62f, 0.72f)

    val active: Boolean
        get() = abs(headX) > 0.0015f ||
            abs(headY) > 0.0015f ||
            abs(eyeDistanceNorm - 1f) > 0.002f ||
            abs(headRollDeg) > 0.12f ||
            abs(headYaw) > 0.004f ||
            abs(headPitch) > 0.004f
}

val LocalSpatialParallax = compositionLocalOf { SpatialParallaxPose() }

/**
 * **True Off-Axis Frustum Projection UI Layer Wrapper** (supports full Z-space hierarchy + dynamic
 * directional elevation drop shadows):
 *
 * Physics:
 * - Ray from viewer eye `E = (headX * travel, headY * travel, eyeZ)` through layer depth `zLayer`:
 *   - Screen projection shift: `dx = (-zLayer / (eyeZ - zLayer)) * E_x`
 *     - Head moves **LEFT (`headX < 0`)** → **Foreground (`zLayer > 0`) shifts RIGHT (`+dx`)**;
 *       **Background (`zLayer < 0`) stays anchored / shifts minimally LEFT (`-dx`)**!
 *   - FOV / Depth Zoom: `scale = baseScale * (eyeZ / (eyeZ - zLayer))` — leaning closer shrinks `eyeZ`
 *     and organically magnifies elevated foreground layers while expanding FOV!
 *   - 3D Perspective Tilt: applies `rotationY` & `rotationX` proportional to head angle and depth tier,
 *     with dynamic `cameraDistance` tied to [SpatialParallaxPose.eyeDistanceNorm].
 *   - **Dynamic Drop Shadow**: for floating layers (`zDp > 0` with [castDynamicShadow] = true), renders a
 *     soft physical shadow behind the card shifting **opposite the head tilt** to anchor physical elevation.
 */
@Composable
fun Modifier.offAxisParallaxLayer(
    layer: SpatialZLayer,
    cornerRadius: Dp = 14.dp,
    depthMultiplier: Float = 1f,
    shadowAlpha: Float = 0.34f,
    enabled: Boolean = true,
): Modifier = offAxisParallaxLayer(
    zDp = layer.zDp,
    baseScale = layer.baseScale,
    maxTiltDeg = layer.maxTiltDeg,
    castDynamicShadow = layer.castDynamicShadow,
    cornerRadius = cornerRadius,
    depthMultiplier = depthMultiplier,
    shadowAlpha = shadowAlpha,
    enabled = enabled,
)

/**
 * Reusable directional elevation drop shadow that shifts **opposite** the floating card's parallax
 * offset (`+headX`, `+headY`) to reinforce physical Z elevation above the background.
 * Safe to combine with custom swipe/rotation `graphicsLayer` blocks!
 */
@Composable
fun Modifier.offAxisDynamicShadow(
    zDp: Dp = SpatialZLayer.FOREGROUND_CARD.zDp,
    cornerRadius: Dp = 14.dp,
    depthMultiplier: Float = 1f,
    shadowAlpha: Float = 0.34f,
    enabled: Boolean = true,
): Modifier {
    if (!enabled || zDp <= 0.dp || shadowAlpha <= 0.01f) return this
    val pose = LocalSpatialParallax.current
    return this.drawBehind {
        val zNorm = (zDp.value / 76f).coerceIn(0.25f, 1.4f)
        val spreadPx = (10f + 14f * zNorm).dp.toPx()
        // Shadow sits behind the card (untranslated by the card's foreground graphicsLayer) and shifts
        // gently opposite the foreground offset (+headX, +headY) to reinforce physical elevation.
        val closeness = (1f / pose.eyeDistanceNorm.coerceIn(0.72f, 1.35f))
        val offX = (pose.headX * 10f * zNorm * depthMultiplier * closeness).dp.toPx()
        val offY = (8f * zNorm + pose.headY * 9f * zNorm * depthMultiplier * closeness).dp.toPx()
        val cr = CornerRadius((cornerRadius.toPx() + spreadPx * 0.4f), (cornerRadius.toPx() + spreadPx * 0.4f))
        // Two-pass soft penumbra + umbra shadow (works cleanly on all Android API levels)
        drawRoundRect(
            color = Color.Black.copy(alpha = shadowAlpha * 0.42f),
            topLeft = Offset(offX - spreadPx * 0.55f, offY - spreadPx * 0.35f),
            size = androidx.compose.ui.geometry.Size(
                size.width + spreadPx * 1.10f,
                size.height + spreadPx * 1.10f,
            ),
            cornerRadius = cr,
        )
        drawRoundRect(
            color = Color.Black.copy(alpha = shadowAlpha * 0.72f),
            topLeft = Offset(offX - spreadPx * 0.22f, offY - spreadPx * 0.12f),
            size = androidx.compose.ui.geometry.Size(
                size.width + spreadPx * 0.44f,
                size.height + spreadPx * 0.44f,
            ),
            cornerRadius = CornerRadius(cornerRadius.toPx() + 4.dp.toPx(), cornerRadius.toPx() + 4.dp.toPx()),
        )
    }
}

@Composable
fun Modifier.offAxisParallaxLayer(
    zDp: Dp,
    baseScale: Float = if (zDp < 0.dp) 1.18f else 1f,
    maxTiltDeg: Float = if (zDp > 0.dp) 10f else if (zDp < 0.dp) 2.2f else 4f,
    castDynamicShadow: Boolean = zDp > 12.dp,
    cornerRadius: Dp = 14.dp,
    depthMultiplier: Float = 1f,
    shadowAlpha: Float = 0.34f,
    enabled: Boolean = true,
): Modifier {
    if (!enabled) return this
    val pose = LocalSpatialParallax.current
    if (!pose.active && baseScale == 1f) return this

    val shadowMod = if (castDynamicShadow && zDp > 0.dp && shadowAlpha > 0.01f) {
        Modifier.offAxisDynamicShadow(
            zDp = zDp,
            cornerRadius = cornerRadius,
            depthMultiplier = depthMultiplier,
            shadowAlpha = shadowAlpha,
            enabled = true,
        )
    } else Modifier

    return this
        .then(shadowMod)
        .graphicsLayer {
            val strength = (pose.depthStrength * depthMultiplier).coerceIn(0.3f, 2.5f)
            val eyeZ = (ParallaxTuning.EYE_DISTANCE_NEUTRAL_DP / strength.coerceAtLeast(0.65f)) *
                pose.eyeDistanceNorm.coerceIn(0.58f, 1.50f)
            val zVal = zDp.value * strength.coerceIn(0.65f, 1.75f)
            val denom = (eyeZ - zVal).coerceAtLeast(135f)

            // True off-axis frustum projection:
            // - Foreground (zVal > 0): headX < 0 (head LEFT) => projRatio < 0 => txDp > 0 (shifts RIGHT, fastest!)
            // - Midground (zVal == 0): neutral focal plane (0dp translation, subtle tilt)
            // - Background (zVal < 0): damped far-wall motion (slowest!) + strict overscan edge guard!
            val rawProj = -zVal / denom
            val projRatio = if (zVal < 0f) rawProj * ParallaxTuning.BACKGROUND_PARALLAX_DAMPING else rawProj
            var txPx = (projRatio * pose.headX * ParallaxTuning.MAX_HEAD_TRAVEL_DP).dp.toPx()
            var tyPx = (projRatio * pose.headY * ParallaxTuning.MAX_HEAD_TRAVEL_DP * 0.85f).dp.toPx()

            // Dynamic perspective magnification from real IPD head distance (palpable FOV expansion when leaning in!)
            val zWeight = if (zVal > 0f) (zVal / denom).coerceIn(0.10f, 0.55f) else 0f
            val relativePerspectiveScale = if (zVal >= 0f) {
                (1f + (0.14f + zWeight * 0.92f) * pose.z * ParallaxTuning.Z_DISTANCE_ZOOM_GAIN * depthMultiplier.coerceAtMost(1.25f))
                    .coerceIn(0.88f, 1.22f)
            } else {
                // Background keeps overscan baseScale (>=1.18x) and deepens subtly when leaning closer
                (1f + pose.z * 0.09f).coerceIn(0.96f, 1.14f)
            }
            val sc = baseScale * relativePerspectiveScale
            scaleX = sc
            scaleY = sc

            // Mathematical edge-clipping guard for overscanned background layers:
            // never translate beyond 78% of the available overscan margin so blank edges NEVER appear!
            if (zVal < 0f && sc > 1.01f && size.width > 1f && size.height > 1f) {
                val maxSafeX = (size.width * (sc - 1f) * 0.38f).coerceAtLeast(4f)
                val maxSafeY = (size.height * (sc - 1f) * 0.38f).coerceAtLeast(4f)
                txPx = softClamp(txPx, maxSafeX)
                tyPx = softClamp(tyPx, maxSafeY)
            }

            translationX = txPx
            translationY = tyPx

            // 6-DOF Frustum Perspective Tilt (combines head position + head yaw/pitch/roll angle + head distance!)
            if (maxTiltDeg != 0f) {
                val closenessBoost = (1f / pose.eyeDistanceNorm.coerceIn(0.65f, 1.40f))
                val effYaw = pose.headX + pose.headYaw * ParallaxTuning.YAW_TILT_BLEND
                val effPitch = pose.headY + pose.headPitch * ParallaxTuning.PITCH_TILT_BLEND
                rotationY = -effYaw * maxTiltDeg * closenessBoost * depthMultiplier
                rotationX = effPitch * maxTiltDeg * 0.85f * closenessBoost * depthMultiplier
                val rollScale = when {
                    zVal > 60f -> 1.15f
                    zVal > 10f -> 1.00f
                    zVal >= 0f -> 0.45f
                    else -> 0.24f
                }
                rotationZ = (-pose.headRollDeg * ParallaxTuning.ROLL_HORIZON_WEIGHT * rollScale * depthMultiplier.coerceAtMost(1.25f))
                    .coerceIn(-9f, 9f)
                cameraDistance = (11.5f * pose.eyeDistanceNorm.coerceIn(0.64f, 1.42f).pow(1.22f)) * this.density
            }
        }
}

/**
 * Backward-compatible depth modifier upgraded internally to use true camera-inverted off-axis math
 * and IPD dynamic perspective zoom.
 */
@Composable
fun Modifier.spatialDepthLayer(
    shiftX: Dp,
    shiftY: Dp,
    tiltDeg: Float = 0f,
    depthZoom: Float = 0f,
    baseScale: Float = 1f,
    enabled: Boolean = true,
): Modifier {
    if (!enabled) return this
    val pose = LocalSpatialParallax.current
    if (!pose.active && baseScale == 1f) return this
    return this.graphicsLayer {
        val closeness = (1f / pose.eyeDistanceNorm.coerceIn(0.65f, 1.40f))
        val sx = shiftX.toPx() * closeness
        val sy = shiftY.toPx() * closeness
        // pose.x = -headX => positive shiftX moves foreground RIGHT when head moves LEFT!
        translationX = pose.x * sx
        translationY = pose.y * sy
        if (tiltDeg != 0f) {
            val effYaw = pose.headX + pose.headYaw * ParallaxTuning.YAW_TILT_BLEND
            val effPitch = pose.headY + pose.headPitch * ParallaxTuning.PITCH_TILT_BLEND
            rotationY = -effYaw * tiltDeg * closeness
            rotationX = effPitch * tiltDeg * 0.85f * closeness
            rotationZ = (-pose.headRollDeg * ParallaxTuning.ROLL_HORIZON_WEIGHT * 0.65f).coerceIn(-7f, 7f)
            cameraDistance = (11.5f * pose.eyeDistanceNorm.coerceIn(0.64f, 1.42f).pow(1.22f)) * this.density
        }
        val sc = baseScale * (1f + pose.z * depthZoom * ParallaxTuning.Z_DISTANCE_ZOOM_GAIN).coerceIn(0.88f, 1.22f)
        if (sc != 1f) {
            scaleX = sc
            scaleY = sc
        }
    }
}

/**
 * Dynamic specular glass reflection sweeping smoothly across floating cards/covers opposite head angle.
 */
@Composable
fun Modifier.spatialSpecularSheen(
    intensity: Float = 0.18f,
    enabled: Boolean = true,
): Modifier {
    if (!enabled || intensity <= 0f) return this
    val pose = LocalSpatialParallax.current
    return this.drawWithContent {
        drawContent()
        val cx = size.width * (0.5f + pose.headX * 0.65f)
        val cy = size.height * (0.35f + pose.headY * 0.55f)
        val radius = maxOf(size.width, size.height) * 0.92f
        val glow = (intensity * (0.62f + 0.48f * (abs(pose.headX) + abs(pose.headY)).coerceAtMost(1.3f))).coerceIn(0f, 0.34f)
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = glow),
                    Color.White.copy(alpha = glow * 0.24f),
                    Color.Transparent,
                ),
                center = Offset(cx, cy),
                radius = radius.coerceAtLeast(1f),
            ),
        )
    }
}

// ============================================================================
// 120Hz INTEGRATED TRACKING + AUTO-CALIBRATION + GRACEFUL LOSS PIPELINE
// ============================================================================

/**
 * Runs Lobo's **Off-Axis 3D Window-Box Parallax Pipeline**:
 * 1. **Front-Camera Hardware Eye/Face Tracking** (`STATISTICS_FACE_DETECT_MODE_FULL` eye midpoint +
 *    real **Inter-Pupillary Distance (IPD)** Z-depth, with automatic `SIMPLE` bounds fallback).
 * 2. **Auto-Calibration** of neutral resting head posture `(neutralX, neutralY, neutralIpd)` on launch,
 *    resume, or whenever [SpatialParallaxPref.recenter] is triggered (works sitting or lying down!).
 * 3. **Casiez One-Euro Filter (1€)** on raw camera/sensor coordinates → zero micro-jitter at rest,
 *    zero sluggishness on fast movement, plus smooth `tanh` soft-clamping near max angle.
 * 4. **120Hz `withFrameNanos` Critically Damped Spring (`ζ = 1.0`)** interpolating between camera frames
 *    and gracefully returning the UI to `(0, 0, 1.0)` neutral center if face tracking is lost in low light.
 */
@Composable
fun rememberSpatialParallax(enabled: Boolean): SpatialParallaxPose {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val reduce = rememberReduceMotion()
    SpatialParallaxPref.ensureLoaded(context)

    val wantFace = SpatialParallaxPref.faceTracking
    val strength = SpatialParallaxPref.depthStrength
    val recenterToken = SpatialParallaxPref.recenterToken
    var resumed by remember { mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> resumed = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> resumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val active = enabled && !reduce && resumed
    val faceActive = active && wantFace && SpatialParallaxPref.hasCameraPermission(context)

    // Thread-safe shared 6-DOF target state fed by Camera2 + Sensors, consumed at 120Hz by Compose frame loop
    val targetState = remember {
        object {
            val lock = Any()
            var targetHeadX = 0f
            var targetHeadY = 0f
            var targetDistNorm = 1f
            var targetRollDeg = 0f
            var targetYaw = 0f
            var targetPitch = 0f
            var lastFaceMs = 0L
            var hasFaceLock = false
            var requestRecalibrate = true
        }
    }

    // Trigger clean re-calibration whenever user taps Re-Center or returns from background
    LaunchedEffect(recenterToken, resumed) {
        synchronized(targetState.lock) {
            targetState.requestRecalibrate = true
        }
    }

    var pose by remember { mutableStateOf(SpatialParallaxPose(depthStrength = strength)) }

    // 1) Camera2 Eye/Face Tracker + 200Hz Gyro/Gravity sensor producer
    DisposableEffect(context, active, faceActive, strength) {
        if (!active) {
            SpatialParallaxPref.faceLocked = false
            SpatialParallaxPref.calibrated = false
            pose = SpatialParallaxPose(depthStrength = strength)
            return@DisposableEffect onDispose { }
        }

        val disposed = AtomicBoolean(false)
        val filterX = OneEuroFilter1D()
        val filterY = OneEuroFilter1D()
        val filterDist = OneEuroFilter1D(minCutoffHz = 0.72f, beta = 0.35f)
        val filterRoll = OneEuroFilter1D(minCutoffHz = 0.75f, beta = 0.42f)
        val filterYaw = OneEuroFilter1D(minCutoffHz = 0.80f, beta = 0.45f)
        val filterPitch = OneEuroFilter1D(minCutoffHz = 0.80f, beta = 0.45f)

        var lastFaceTsMs = 0L
        var gyroMicroX = 0f
        var gyroMicroY = 0f
        var lastGyroNs = 0L

        // Neutral baseline calibration state for Gravity fallback
        var gravInit = false
        var gravBaseX = 0f
        var gravBaseY = 0f
        var gravBaseRollDeg = 0f
        var lastSensorTsMs = 0L

        val sm = runCatching { context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager }.getOrNull()
        val gravSensor = sm?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val gyroSensor = sm?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

        val sensorListener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (disposed.get()) return
                val now = SystemClock.uptimeMillis()

                if (event.sensor.type == Sensor.TYPE_GYROSCOPE) {
                    val ts = event.timestamp
                    if (lastGyroNs != 0L) {
                        val dt = ((ts - lastGyroNs) * 1e-9f).coerceIn(0f, 0.05f)
                        val wy = event.values.getOrNull(1) ?: 0f // yaw (turning phone right = head appears left)
                        val wx = event.values.getOrNull(0) ?: 0f // pitch
                        synchronized(targetState.lock) {
                            // Subtle high-frequency gyro bridge between 30fps camera frames (heavily decayed so zero drift)
                            gyroMicroX = (gyroMicroX * 0.86f - wy * dt * 0.38f).coerceIn(-0.22f, 0.22f)
                            gyroMicroY = (gyroMicroY * 0.86f - wx * dt * 0.38f).coerceIn(-0.22f, 0.22f)
                        }
                    }
                    lastGyroNs = ts
                    return
                }

                // When Face Tracking is enabled, DO NOT fight the graceful return-to-center with gravity jitter;
                // only use gravity tilt when face tracking is OFF!
                if (faceActive) return

                val gx = (event.values.getOrNull(0) ?: 0f) / 9.81f
                val gy = (event.values.getOrNull(1) ?: 0f) / 9.81f
                val dt = if (lastSensorTsMs == 0L) 0.016f else ((now - lastSensorTsMs).coerceIn(4L, 120L) / 1000f)
                lastSensorTsMs = now

                val shouldRecal = synchronized(targetState.lock) {
                    if (targetState.requestRecalibrate) {
                        targetState.requestRecalibrate = false
                        true
                    } else false
                }
                val rawRoll = Math.toDegrees(atan2(gx.toDouble(), gy.toDouble().coerceAtLeast(0.25))).toFloat()
                if (!gravInit || shouldRecal) {
                    gravInit = true
                    gravBaseX = gx
                    gravBaseY = gy
                    gravBaseRollDeg = rawRoll
                    filterX.reset(0f)
                    filterY.reset(0f)
                    filterRoll.reset(0f)
                    SpatialParallaxPref.calibrated = true
                } else {
                    gravBaseX += (gx - gravBaseX) * 0.008f
                    gravBaseY += (gy - gravBaseY) * 0.008f
                    gravBaseRollDeg += (rawRoll - gravBaseRollDeg) * 0.008f
                }

                // Tilting right edge of phone down (gx < base) => viewer peeking from RIGHT (headX > 0) => foreground shifts LEFT
                // Tilting top of phone away from viewer (gy < base) => viewer looking from ABOVE (headY < 0) => foreground shifts DOWN
                val rawHeadX = -((gx - gravBaseX) * 2.4f) + gyroMicroX * 0.5f
                val rawHeadY = ((gy - gravBaseY) * 2.4f) + gyroMicroY * 0.5f
                val fx = softClamp(filterX.filter(rawHeadX, dt), ParallaxTuning.SOFT_CLAMP_XY)
                val fy = softClamp(filterY.filter(rawHeadY, dt), ParallaxTuning.SOFT_CLAMP_XY)
                val fRoll = softClamp(filterRoll.filter((rawRoll - gravBaseRollDeg) * 0.55f, dt), ParallaxTuning.SOFT_CLAMP_ROLL_DEG)

                synchronized(targetState.lock) {
                    targetState.targetHeadX = fx
                    targetState.targetHeadY = fy
                    targetState.targetDistNorm = 1f
                    targetState.targetRollDeg = fRoll
                    targetState.targetYaw = 0f
                    targetState.targetPitch = 0f
                    targetState.hasFaceLock = false
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        if (sm != null) {
            if (gravSensor != null) runCatching { sm.registerListener(sensorListener, gravSensor, SensorManager.SENSOR_DELAY_GAME) }
            if (gyroSensor != null) runCatching { sm.registerListener(sensorListener, gyroSensor, SensorManager.SENSOR_DELAY_GAME) }
        }

        val faceTracker = if (faceActive) {
            // 6-DOF Auto-calibration accumulator for resting neutral posture (sitting, standing, or lying down)
            var calibCount = 0
            var sumX = 0f
            var sumY = 0f
            var sumIpd = 0f
            var sumRoll = 0f
            var sumYaw = 0f
            var sumPitch = 0f
            var neutralX = 0f
            var neutralY = 0f
            var neutralIpd = 0f
            var neutralRoll = 0f
            var neutralYaw = 0f
            var neutralPitch = 0f

            HardwareEyeFaceTracker(context) { rawUx, rawUy, rawIpd, rawRollDeg, rawYaw, rawPitch ->
                if (disposed.get()) return@HardwareEyeFaceTracker
                val now = SystemClock.uptimeMillis()
                val dt = if (lastFaceTsMs == 0L) 0.033f else ((now - lastFaceTsMs).coerceIn(8L, 150L) / 1000f)
                lastFaceTsMs = now

                val needCal = synchronized(targetState.lock) {
                    if (targetState.requestRecalibrate) {
                        targetState.requestRecalibrate = false
                        true
                    } else false
                }
                if (needCal) {
                    calibCount = 0
                    sumX = 0f; sumY = 0f; sumIpd = 0f
                    sumRoll = 0f; sumYaw = 0f; sumPitch = 0f
                    filterX.reset(0f)
                    filterY.reset(0f)
                    filterDist.reset(1f)
                    filterRoll.reset(0f)
                    filterYaw.reset(0f)
                    filterPitch.reset(0f)
                }

                // Auto-calibrate resting neutral 6-DOF pose across initial N valid samples
                if (calibCount < ParallaxTuning.CALIBRATION_FRAMES) {
                    sumX += rawUx
                    sumY += rawUy
                    sumIpd += rawIpd
                    sumRoll += rawRollDeg
                    sumYaw += rawYaw
                    sumPitch += rawPitch
                    calibCount++
                    neutralX = sumX / calibCount
                    neutralY = sumY / calibCount
                    neutralIpd = (sumIpd / calibCount).coerceAtLeast(0.05f)
                    neutralRoll = sumRoll / calibCount
                    neutralYaw = sumYaw / calibCount
                    neutralPitch = sumPitch / calibCount
                    if (calibCount >= ParallaxTuning.CALIBRATION_FRAMES) {
                        SpatialParallaxPref.calibrated = true
                    }
                } else {
                    // Ultra-gentle posture drift tracking ONLY when viewer is nearly centered/still
                    val dev = abs(rawUx - neutralX) + abs(rawUy - neutralY)
                    if (dev < 0.09f) {
                        neutralX += (rawUx - neutralX) * ParallaxTuning.IDLE_DRIFT_ALPHA
                        neutralY += (rawUy - neutralY) * ParallaxTuning.IDLE_DRIFT_ALPHA
                        neutralIpd += (rawIpd - neutralIpd) * (ParallaxTuning.IDLE_DRIFT_ALPHA * 0.45f)
                        neutralRoll += (rawRollDeg - neutralRoll) * ParallaxTuning.IDLE_DRIFT_ALPHA
                        neutralYaw += (rawYaw - neutralYaw) * ParallaxTuning.IDLE_DRIFT_ALPHA
                        neutralPitch += (rawPitch - neutralPitch) * ParallaxTuning.IDLE_DRIFT_ALPHA
                    }
                }

                // Calibrated relative 6-DOF head offset & orientation angles:
                // rawUx < neutralX => head moved LEFT => headX < 0
                // rawUy < neutralY => head moved UP   => headY < 0
                val relHeadX = (rawUx - neutralX) * 2.65f
                val relHeadY = (rawUy - neutralY) * 2.65f
                val relRollDeg = rawRollDeg - neutralRoll
                val relYaw = (rawYaw - neutralYaw) * 1.45f
                val relPitch = (rawPitch - neutralPitch) * 1.35f

                // Real physical pinhole distance ratio from Inter-Pupillary Distance (IPD):
                // distance_norm = neutralIpd / currentIpd (leaning closer => larger IPD => smaller eyeDistanceNorm!)
                val rawDistNorm = (neutralIpd / rawIpd.coerceAtLeast(0.04f)).coerceIn(0.52f, 1.58f)

                // Exact One-Euro Filter on all 6 axes (rock-steady when still, zero lag on fast head turns!)
                val filteredX = softClamp(filterX.filter(relHeadX, dt), ParallaxTuning.SOFT_CLAMP_XY)
                val filteredY = softClamp(filterY.filter(relHeadY, dt), ParallaxTuning.SOFT_CLAMP_XY)
                val zDelta = softClamp(1f - filterDist.filter(rawDistNorm, dt), ParallaxTuning.SOFT_CLAMP_Z)
                val filteredDist = (1f - zDelta).coerceIn(0.52f, 1.55f)
                val filteredRoll = softClamp(filterRoll.filter(relRollDeg, dt), ParallaxTuning.SOFT_CLAMP_ROLL_DEG)
                val filteredYaw = softClamp(filterYaw.filter(relYaw, dt), ParallaxTuning.SOFT_CLAMP_ANGLE)
                val filteredPitch = softClamp(filterPitch.filter(relPitch, dt), ParallaxTuning.SOFT_CLAMP_ANGLE)

                synchronized(targetState.lock) {
                    targetState.targetHeadX = (filteredX + gyroMicroX * 0.35f).coerceIn(-ParallaxTuning.SOFT_CLAMP_XY, ParallaxTuning.SOFT_CLAMP_XY)
                    targetState.targetHeadY = (filteredY + gyroMicroY * 0.35f).coerceIn(-ParallaxTuning.SOFT_CLAMP_XY, ParallaxTuning.SOFT_CLAMP_XY)
                    targetState.targetDistNorm = filteredDist
                    targetState.targetRollDeg = filteredRoll
                    targetState.targetYaw = filteredYaw
                    targetState.targetPitch = filteredPitch
                    targetState.lastFaceMs = now
                    targetState.hasFaceLock = true
                    gyroMicroX *= 0.25f
                    gyroMicroY *= 0.25f
                }
            }.also { it.start() }
        } else {
            SpatialParallaxPref.faceLocked = false
            null
        }

        onDispose {
            disposed.set(true)
            faceTracker?.stop()
            if (sm != null) runCatching { sm.unregisterListener(sensorListener) }
            SpatialParallaxPref.faceLocked = false
        }
    }

    // 2) Native 60–120Hz Critically Damped Spring Display Integrator + Graceful Loss Return-to-Center
    LaunchedEffect(active, faceActive, strength) {
        if (!active) {
            pose = SpatialParallaxPose(depthStrength = strength)
            return@LaunchedEffect
        }
        val springX = CriticallyDampedSpring1D(pose.headX)
        val springY = CriticallyDampedSpring1D(pose.headY)
        val springDist = CriticallyDampedSpring1D(pose.eyeDistanceNorm)
        val springRoll = CriticallyDampedSpring1D(pose.headRollDeg)
        val springYaw = CriticallyDampedSpring1D(pose.headYaw)
        val springPitch = CriticallyDampedSpring1D(pose.headPitch)
        var lastFrameNs = 0L

        while (true) {
            withFrameNanos { nowNs ->
                val dt = if (lastFrameNs == 0L) 0.016f else ((nowNs - lastFrameNs) * 1e-9f).coerceIn(0.002f, 0.05f)
                lastFrameNs = nowNs

                val nowMs = SystemClock.uptimeMillis()
                var tx: Float
                var ty: Float
                var tDist: Float
                var tRoll: Float
                var tYaw: Float
                var tPitch: Float
                var locked: Boolean

                synchronized(targetState.lock) {
                    if (faceActive) {
                        val faceRecent = targetState.hasFaceLock &&
                            (nowMs - targetState.lastFaceMs) <= ParallaxTuning.TRACKING_LOSS_TIMEOUT_MS
                        if (faceRecent) {
                            tx = targetState.targetHeadX
                            ty = targetState.targetHeadY
                            tDist = targetState.targetDistNorm
                            tRoll = targetState.targetRollDeg
                            tYaw = targetState.targetYaw
                            tPitch = targetState.targetPitch
                            locked = true
                        } else {
                            // Graceful loss-of-tracking in low light: smoothly return UI to neutral 6-DOF center
                            tx = 0f; ty = 0f; tDist = 1f; tRoll = 0f; tYaw = 0f; tPitch = 0f
                            locked = false
                        }
                    } else {
                        tx = targetState.targetHeadX
                        ty = targetState.targetHeadY
                        tDist = 1f
                        tRoll = targetState.targetRollDeg
                        tYaw = 0f
                        tPitch = 0f
                        locked = false
                    }
                }

                val omega = if (faceActive && !locked) ParallaxTuning.LOST_RETURN_OMEGA else ParallaxTuning.SPRING_OMEGA
                val sx = springX.step(tx, dt, omega)
                val sy = springY.step(ty, dt, omega)
                val sDist = springDist.step(tDist, dt, omega * 0.82f)
                val sRoll = springRoll.step(tRoll, dt, omega * 0.85f)
                val sYaw = springYaw.step(tYaw, dt, omega * 0.90f)
                val sPitch = springPitch.step(tPitch, dt, omega * 0.90f)

                if (SpatialParallaxPref.faceLocked != locked) {
                    SpatialParallaxPref.faceLocked = locked
                }

                // Skip unnecessary state churn when completely settled at rest
                val changed = abs(sx - pose.headX) > 0.0006f ||
                    abs(sy - pose.headY) > 0.0006f ||
                    abs(sDist - pose.eyeDistanceNorm) > 0.0008f ||
                    abs(sRoll - pose.headRollDeg) > 0.03f ||
                    abs(sYaw - pose.headYaw) > 0.001f ||
                    abs(sPitch - pose.headPitch) > 0.001f ||
                    pose.faceTracked != locked ||
                    pose.depthStrength != strength

                if (changed) {
                    pose = SpatialParallaxPose(
                        headX = sx,
                        headY = sy,
                        eyeDistanceNorm = sDist,
                        headRollDeg = sRoll,
                        headYaw = sYaw,
                        headPitch = sPitch,
                        depthStrength = strength,
                        faceTracked = locked,
                    )
                }
            }
        }
    }

    return pose
}

// ============================================================================
// CAMERA2 HARDWARE EYE-LANDMARK & IPD FACE COORDINATE PROCESSOR
// ============================================================================

/**
 * Low-latency Camera2 front-camera **Eye-Midpoint & Inter-Pupillary Distance (IPD) Processor**:
 * - Prefers `STATISTICS_FACE_DETECT_MODE_FULL` (direct hardware left/right eye landmarks for true IPD
 *   depth calculation!), seamlessly falling back to `SIMPLE` face bounding box width when unsupported.
 * - Outputs raw orientation-normalized viewer coordinates:
 *   - `ux`: `-1` (user's LEFT) .. `+1` (user's RIGHT)
 *   - `uy`: `-1` (user's UP) .. `+1` (user's DOWN)
 *   - `ipdNorm`: normalized inter-pupillary distance (or face width ratio) inversely proportional to physical Z distance!
 */
private class HardwareEyeFaceTracker(
    private val context: Context,
    private val onFace: (
        ux: Float,
        uy: Float,
        ipdNorm: Float,
        rollDeg: Float,
        yawNorm: Float,
        pitchNorm: Float,
    ) -> Unit,
) {
    private var thread: HandlerThread? = null
    private var handler: Handler? = null
    private var camera: CameraDevice? = null
    private var session: CameraCaptureSession? = null
    private var reader: ImageReader? = null
    @Volatile private var stopped = false

    @SuppressLint("MissingPermission")
    fun start() {
        runCatching {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return
            val frontId = cm.cameraIdList.firstOrNull { id ->
                val chars = cm.getCameraCharacteristics(id)
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                val modes = chars.get(CameraCharacteristics.STATISTICS_INFO_AVAILABLE_FACE_DETECT_MODES) ?: IntArray(0)
                facing == CameraCharacteristics.LENS_FACING_FRONT &&
                    (modes.contains(CaptureRequest.STATISTICS_FACE_DETECT_MODE_FULL) ||
                        modes.contains(CaptureRequest.STATISTICS_FACE_DETECT_MODE_SIMPLE))
            } ?: return

            val chars = cm.getCameraCharacteristics(frontId)
            val activeArray = chars.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE) ?: return
            val sensorOrientation = chars.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 270
            val modes = chars.get(CameraCharacteristics.STATISTICS_INFO_AVAILABLE_FACE_DETECT_MODES) ?: IntArray(0)
            val detectMode = if (modes.contains(CaptureRequest.STATISTICS_FACE_DETECT_MODE_FULL)) {
                CaptureRequest.STATISTICS_FACE_DETECT_MODE_FULL
            } else {
                CaptureRequest.STATISTICS_FACE_DETECT_MODE_SIMPLE
            }

            val fpsRanges = chars.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES).orEmpty()
            val bestFps = fpsRanges.maxWithOrNull(compareBy<android.util.Range<Int>> { it.upper }.thenBy { it.lower })

            val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            val sizes = map?.getOutputSizes(ImageFormat.YUV_420_888).orEmpty()
            val tiny = sizes.minByOrNull { it.width * it.height } ?: Size(160, 120)

            val ht = HandlerThread("lobo-eye-parallax", android.os.Process.THREAD_PRIORITY_DISPLAY).apply { start() }
            val h = Handler(ht.looper)
            thread = ht
            handler = h

            val imgReader = ImageReader.newInstance(tiny.width.coerceAtLeast(64), tiny.height.coerceAtLeast(64), ImageFormat.YUV_420_888, 2)
            imgReader.setOnImageAvailableListener({ r ->
                runCatching { r.acquireLatestImage()?.close() }
            }, h)
            reader = imgReader

            cm.openCamera(frontId, object : CameraDevice.StateCallback() {
                override fun onOpened(dev: CameraDevice) {
                    if (stopped) {
                        runCatching { dev.close() }
                        return
                    }
                    camera = dev
                    val surface = imgReader.surface
                    @Suppress("DEPRECATION")
                    runCatching {
                        dev.createCaptureSession(
                            listOf(surface),
                            object : CameraCaptureSession.StateCallback() {
                                override fun onConfigured(s: CameraCaptureSession) {
                                    if (stopped) {
                                        runCatching { s.close() }
                                        return
                                    }
                                    session = s
                                    runCatching {
                                        val req = dev.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                                            addTarget(surface)
                                            set(CaptureRequest.STATISTICS_FACE_DETECT_MODE, detectMode)
                                            set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
                                            set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                                            if (bestFps != null) set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, bestFps)
                                            runCatching { set(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE, CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_OFF) }
                                            runCatching { set(CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE, CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_OFF) }
                                        }
                                        s.setRepeatingRequest(
                                            req.build(),
                                            object : CameraCaptureSession.CaptureCallback() {
                                                override fun onCaptureCompleted(
                                                    session: CameraCaptureSession,
                                                    request: CaptureRequest,
                                                    result: TotalCaptureResult,
                                                ) {
                                                    if (stopped) return
                                                    val faces = result.get(CaptureResult.STATISTICS_FACES)
                                                    if (faces.isNullOrEmpty()) return
                                                    val mainFace = faces.maxByOrNull { it.bounds.width() * it.bounds.height() } ?: return
                                                    val b = mainFace.bounds
                                                    val aw = activeArray.width().toFloat().coerceAtLeast(1f)
                                                    val ah = activeArray.height().toFloat().coerceAtLeast(1f)
                                                    val diag = hypot(aw.toDouble(), ah.toDouble()).toFloat().coerceAtLeast(1f)

                                                    @Suppress("DEPRECATION")
                                                    val displayRot = runCatching {
                                                        val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
                                                        wm?.defaultDisplay?.rotation ?: Surface.ROTATION_0
                                                    }.getOrDefault(Surface.ROTATION_0)
                                                    val displayDeg = when (displayRot) {
                                                        Surface.ROTATION_90 -> 90
                                                        Surface.ROTATION_180 -> 180
                                                        Surface.ROTATION_270 -> 270
                                                        else -> 0
                                                    }
                                                    val totalRot = (sensorOrientation + displayDeg) % 360

                                                    fun mapSensorPt(px: Float, py: Float): Pair<Float, Float> {
                                                        val sx = ((px - activeArray.left) / aw - 0.5f) * 2f
                                                        val sy = ((py - activeArray.top) / ah - 0.5f) * 2f
                                                        return when (totalRot) {
                                                            270 -> -sy to -sx
                                                            90 -> sy to sx
                                                            180 -> sx to -sy
                                                            else -> -sx to sy
                                                        }
                                                    }

                                                    // True Eye Midpoint, Inter-Pupillary Distance (IPD), Head Roll, Yaw & Pitch!
                                                    val le = mainFace.leftEyePosition
                                                    val re = mainFace.rightEyePosition
                                                    val mouth = mainFace.mouthPosition
                                                    val hasEyes = le != null && re != null &&
                                                        (le.x != 0 || le.y != 0) && (re.x != 0 || re.y != 0)
                                                    val hasMouth = mouth != null && (mouth.x != 0 || mouth.y != 0)

                                                    val (boxCx, boxCy) = mapSensorPt(b.centerX().toFloat(), b.centerY().toFloat())
                                                    val (ux, uy) = if (hasEyes) {
                                                        mapSensorPt((le!!.x + re!!.x) * 0.5f, (le.y + re.y) * 0.5f)
                                                    } else {
                                                        boxCx to boxCy
                                                    }

                                                    // Exact Head Roll (ear-to-shoulder tilt in degrees) from left/right eye line!
                                                    var rollDeg = 0f
                                                    var yawNorm = 0f
                                                    var pitchNorm = 0f
                                                    if (hasEyes) {
                                                        val (elx, ely) = mapSensorPt(le!!.x.toFloat(), le.y.toFloat())
                                                        val (erx, ery) = mapSensorPt(re!!.x.toFloat(), re.y.toFloat())
                                                        // Ensure left-to-right eye vector regardless of camera eye-label swap
                                                        val dx = if (erx >= elx) erx - elx else elx - erx
                                                        val dy = if (erx >= elx) ery - ely else ely - ery
                                                        if (dx > 0.004f) {
                                                            rollDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat().coerceIn(-35f, 35f)
                                                        }
                                                        val boxSpanW = ((if (totalRot == 90 || totalRot == 270) b.height() else b.width()).toFloat() /
                                                            (if (totalRot == 90 || totalRot == 270) ah else aw)).coerceAtLeast(0.06f) * 2f
                                                        val boxSpanH = ((if (totalRot == 90 || totalRot == 270) b.width() else b.height()).toFloat() /
                                                            (if (totalRot == 90 || totalRot == 270) aw else ah)).coerceAtLeast(0.06f) * 2f
                                                        // Head Yaw: turning nose right shifts eye/mouth landmarks right inside face silhouette!
                                                        val eyeYaw = ((ux - boxCx) / boxSpanW).coerceIn(-0.6f, 0.6f) * 2.4f
                                                        if (hasMouth) {
                                                            val (mx, my) = mapSensorPt(mouth!!.x.toFloat(), mouth.y.toFloat())
                                                            val mouthYaw = ((mx - boxCx) / boxSpanW).coerceIn(-0.6f, 0.6f) * 1.8f
                                                            yawNorm = ((eyeYaw + mouthYaw) * 0.55f).coerceIn(-1.2f, 1.2f)
                                                            // Head Pitch: nodding chin up/down shifts eye-to-mouth midpoint vertically inside face bounds!
                                                            val faceCenterY = (uy + my) * 0.5f
                                                            pitchNorm = (((faceCenterY - boxCy) / boxSpanH) * 2.2f).coerceIn(-1.2f, 1.2f)
                                                        } else {
                                                            yawNorm = eyeYaw.coerceIn(-1.2f, 1.2f)
                                                            pitchNorm = (((uy - boxCy) / boxSpanH) * 1.8f).coerceIn(-1.2f, 1.2f)
                                                        }
                                                    }

                                                    // Real IPD (scaled cleanly to match face-width scale) or bounding-box width fallback
                                                    val ipdNorm = if (hasEyes) {
                                                        val eyeDistPx = hypot((re!!.x - le!!.x).toDouble(), (re.y - le.y).toDouble()).toFloat()
                                                        ((eyeDistPx / diag) * 2.6f).coerceIn(0.04f, 0.95f)
                                                    } else {
                                                        (minOf(b.width(), b.height()).toFloat() / minOf(aw, ah)).coerceIn(0.05f, 0.95f)
                                                    }

                                                    onFace(ux, uy, ipdNorm, rollDeg, yawNorm, pitchNorm)
                                                }
                                            },
                                            h,
                                        )
                                    }
                                }

                                override fun onConfigureFailed(s: CameraCaptureSession) {
                                    AppLog.d("eye-parallax: camera capture session configure failed")
                                }
                            },
                            h,
                        )
                    }
                }

                override fun onDisconnected(dev: CameraDevice) {
                    runCatching { dev.close() }
                    if (camera === dev) camera = null
                }

                override fun onError(dev: CameraDevice, error: Int) {
                    AppLog.d("eye-parallax: front camera error $error")
                    runCatching { dev.close() }
                    if (camera === dev) camera = null
                }
            }, h)
        }.onFailure {
            AppLog.d("eye-parallax: unavailable (${it.javaClass.simpleName})")
        }
    }

    fun stop() {
        stopped = true
        runCatching { session?.stopRepeating() }
        runCatching { session?.close() }
        session = null
        runCatching { camera?.close() }
        camera = null
        runCatching { reader?.close() }
        reader = null
        runCatching { thread?.quitSafely() }
        thread = null
        handler = null
    }
}
