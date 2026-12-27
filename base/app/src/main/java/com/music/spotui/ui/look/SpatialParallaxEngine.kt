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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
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
import kotlin.math.abs

/**
 * Shared preferences & live status for Lobo's **Deep 3D Spatial Parallax & Face-Tracking** engine,
 * powering both **Immersive** (deep multi-plane glass hologram depth) and **Playful** (3D comic depth).
 */
object SpatialParallaxPref {
    private const val PREFS = "lobo_spatial_parallax"
    private const val KEY_IMMERSIVE_PARALLAX = "immersive_parallax_3d"
    private const val KEY_FACE_TRACKING = "face_tracking_3d"
    private const val KEY_DEPTH_STRENGTH = "depth_strength"

    var immersiveParallax by mutableStateOf(true)
        private set
    var faceTracking by mutableStateOf(false)
        private set
    /** Depth multiplier (`0.5f` subtle .. `2.0f` extreme holographic window). Default `1.35f` for vivid depth! */
    var depthStrength by mutableFloatStateOf(1.35f)
        private set

    /** True while the front camera face tracker has an active lock on the viewer's face. */
    var faceLocked by mutableStateOf(false)
        internal set

    @Volatile private var loaded = false

    fun ensureLoaded(context: Context) {
        if (loaded) return
        loaded = true
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        immersiveParallax = p.getBoolean(KEY_IMMERSIVE_PARALLAX, true)
        faceTracking = p.getBoolean(KEY_FACE_TRACKING, false)
        depthStrength = p.getFloat(KEY_DEPTH_STRENGTH, 1.35f).coerceIn(0.5f, 2.0f)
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
        if (!enabled) faceLocked = false
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_FACE_TRACKING, enabled).apply()
    }

    fun setDepthStrength(context: Context, strength: Float) {
        ensureLoaded(context)
        val clamped = strength.coerceIn(0.5f, 2.0f)
        depthStrength = clamped
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putFloat(KEY_DEPTH_STRENGTH, clamped).apply()
    }

    fun hasCameraPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
}

/**
 * Normalized 3D off-axis viewer pose (`-1f..+1f` on X/Y, `-0.5f..+0.5f` depth Z) driven by either
 * **Front-Camera Hardware Face Tracking** (real head-tracked 3D window illusion!) or smooth
 * **Gravity/Gyroscope Tilt** fallback.
 */
@Immutable
data class SpatialParallaxPose(
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f,
    val faceTracked: Boolean = false,
) {
    val active: Boolean get() = abs(x) > 0.001f || abs(y) > 0.001f || abs(z) > 0.001f
}

val LocalSpatialParallax = compositionLocalOf { SpatialParallaxPose() }

/**
 * Applies multi-layer 3D depth parallax to any composable:
 * - Negative [shiftX]/[shiftY] creates a **background plane** receding behind the screen glass.
 * - Positive [shiftX]/[shiftY] + [tiltDeg] creates a **floating foreground plane** hovering in front.
 * - [depthZoom] scales gently as the viewer leans closer (`pose.z`) in Face-Tracking mode.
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
        val sx = shiftX.toPx()
        val sy = shiftY.toPx()
        translationX = pose.x * sx
        translationY = pose.y * sy
        if (tiltDeg != 0f) {
            rotationY = pose.x * tiltDeg
            rotationX = -pose.y * tiltDeg * 0.85f
            cameraDistance = 12f * density
        }
        val sc = baseScale * (1f + pose.z * depthZoom)
        if (sc != 1f) {
            scaleX = sc
            scaleY = sc
        }
    }
}

/**
 * Dynamic specular glass sheen sweeping across a floating surface (e.g. Immersive album art)
 * in response to the live 3D head/tilt angle — makes glass & artwork catch light like a real object!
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
        val cx = size.width * (0.5f - pose.x * 0.65f)
        val cy = size.height * (0.35f - pose.y * 0.55f)
        val radius = maxOf(size.width, size.height) * 0.92f
        val glow = (intensity * (0.65f + 0.5f * (abs(pose.x) + abs(pose.y)).coerceAtMost(1.2f))).coerceIn(0f, 0.36f)
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = glow),
                    Color.White.copy(alpha = glow * 0.25f),
                    Color.Transparent,
                ),
                center = Offset(cx, cy),
                radius = radius.coerceAtLeast(1f),
            ),
        )
    }
}

/**
 * Runs Lobo's unified **Gyro + Hardware Camera2 Face-Tracking 3D Parallax** sensor pipeline:
 * - Zero extra APK dependencies (uses Android's native ISP `STATISTICS_FACE_DETECT_MODE_SIMPLE`).
 * - Front camera opens ONLY when [enabled] AND `SpatialParallaxPref.faceTracking` AND camera
 *   permission is granted AND the Activity is actively `RESUMED` — closes immediately on `ON_PAUSE`!
 * - Smoothly blends to Gravity/Tilt whenever the face leaves frame or camera is off.
 */
@Composable
fun rememberSpatialParallax(enabled: Boolean): SpatialParallaxPose {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val reduce = rememberReduceMotion()
    SpatialParallaxPref.ensureLoaded(context)

    val wantFace = SpatialParallaxPref.faceTracking
    val strength = SpatialParallaxPref.depthStrength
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
    var pose by remember { mutableStateOf(SpatialParallaxPose()) }

    DisposableEffect(context, active, faceActive, strength) {
        if (!active) {
            SpatialParallaxPref.faceLocked = false
            pose = SpatialParallaxPose()
            return@DisposableEffect onDispose { }
        }

        val mainHandler = Handler(Looper.getMainLooper())
        var smoothX = 0f
        var smoothY = 0f
        var smoothZ = 0f
        var lastFaceMs = 0L
        var targetFaceX = 0f
        var targetFaceY = 0f
        var targetFaceZ = 0f
        var lastEmitMs = 0L
        val disposed = java.util.concurrent.atomic.AtomicBoolean(false)

        fun emit(rawX: Float, rawY: Float, rawZ: Float, fromFace: Boolean) {
            if (disposed.get()) return
            val now = SystemClock.uptimeMillis()
            if (now - lastEmitMs < 16L) return // ~60 Hz
            lastEmitMs = now

            val alpha = if (fromFace) 0.24f else 0.16f
            val tx = (rawX * strength).coerceIn(-1.25f, 1.25f)
            val ty = (rawY * strength).coerceIn(-1.25f, 1.25f)
            val tz = (rawZ * strength).coerceIn(-0.6f, 0.6f)
            smoothX += (tx - smoothX) * alpha
            smoothY += (ty - smoothY) * alpha
            smoothZ += (tz - smoothZ) * alpha

            val out = SpatialParallaxPose(
                x = smoothX.coerceIn(-1.25f, 1.25f),
                y = smoothY.coerceIn(-1.25f, 1.25f),
                z = smoothZ.coerceIn(-0.6f, 0.6f),
                faceTracked = fromFace,
            )
            mainHandler.post {
                if (!disposed.get()) {
                    pose = out
                    if (SpatialParallaxPref.faceLocked != fromFace) {
                        SpatialParallaxPref.faceLocked = fromFace
                    }
                }
            }
        }

        // 1) Gravity / Accelerometer baseline (instant response, fallback when no face in view)
        val sm = runCatching { context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager }.getOrNull()
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        var baseInit = false
        var baseX = 0f
        var baseY = 0f

        val sensorListener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val now = SystemClock.uptimeMillis()
                // If hardware face tracking updated recently (<450 ms), let face tracker own the pose!
                if (faceActive && now - lastFaceMs < 450L) {
                    emit(targetFaceX, targetFaceY, targetFaceZ, fromFace = true)
                    return
                }
                val gx = (event.values.getOrNull(0) ?: 0f) / 9.81f
                val gy = (event.values.getOrNull(1) ?: 0f) / 9.81f
                if (!baseInit) {
                    baseInit = true
                    baseX = gx
                    baseY = gy
                } else {
                    baseX += (gx - baseX) * 0.012f
                    baseY += (gy - baseY) * 0.012f
                }
                val rawX = ((gx - baseX) * 2.5f).coerceIn(-1f, 1f)
                val rawY = ((gy - baseY) * 2.5f).coerceIn(-1f, 1f)
                emit(rawX, rawY, 0f, fromFace = false)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (sm != null && sensor != null) {
            runCatching { sm.registerListener(sensorListener, sensor, SensorManager.SENSOR_DELAY_GAME) }
        }

        // 2) Optional Camera2 Hardware Face Tracker (ISP-level face coordinates, ultra low power)
        val faceTracker = if (faceActive) {
            HardwareFaceTracker(context) { fx, fy, fz ->
                targetFaceX = fx
                targetFaceY = fy
                targetFaceZ = fz
                lastFaceMs = SystemClock.uptimeMillis()
                emit(fx, fy, fz, fromFace = true)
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

    return pose
}

/**
 * Lightweight Camera2 front-camera hardware face detector (`STATISTICS_FACE_DETECT_MODE_SIMPLE`).
 * Uses a tiny `160×120` drain surface (zero bitmap/ML overhead) and streams normalized viewer
 * head coordinates `(x, y, z)` for authentic off-axis 3D hologram parallax!
 */
private class HardwareFaceTracker(
    private val context: Context,
    private val onFace: (x: Float, y: Float, z: Float) -> Unit,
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
                    (modes.contains(CaptureRequest.STATISTICS_FACE_DETECT_MODE_SIMPLE) ||
                        modes.contains(CaptureRequest.STATISTICS_FACE_DETECT_MODE_FULL))
            } ?: return

            val chars = cm.getCameraCharacteristics(frontId)
            val activeArray = chars.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE) ?: return
            val sensorOrientation = chars.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 270
            val modes = chars.get(CameraCharacteristics.STATISTICS_INFO_AVAILABLE_FACE_DETECT_MODES) ?: IntArray(0)
            val detectMode = if (modes.contains(CaptureRequest.STATISTICS_FACE_DETECT_MODE_SIMPLE)) {
                CaptureRequest.STATISTICS_FACE_DETECT_MODE_SIMPLE
            } else {
                CaptureRequest.STATISTICS_FACE_DETECT_MODE_FULL
            }

            // Pick the smallest available YUV size to keep ISP & memory footprint tiny!
            val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            val sizes = map?.getOutputSizes(ImageFormat.YUV_420_888).orEmpty()
            val tiny = sizes.minByOrNull { it.width * it.height } ?: Size(160, 120)

            val ht = HandlerThread("lobo-face-parallax").apply { start() }
            val h = Handler(ht.looper)
            thread = ht
            handler = h

            val imgReader = ImageReader.newInstance(tiny.width.coerceAtLeast(64), tiny.height.coerceAtLeast(64), ImageFormat.YUV_420_888, 2)
            imgReader.setOnImageAvailableListener({ r ->
                runCatching { r.acquireLatestImage()?.close() }
            }, h)
            reader = imgReader

            var baseSize = 0f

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
                                                    // Sensor-space normalized [-1..+1] around center
                                                    val sx = ((b.centerX() - activeArray.left) / aw - 0.5f) * 2f
                                                    val sy = ((b.centerY() - activeArray.top) / ah - 0.5f) * 2f
                                                    // Map sensor orientation (portrait phone front cam is usually 270 deg, mirrored)
                                                    val (ux, uy) = when (sensorOrientation) {
                                                        270 -> sy to sx
                                                        90 -> -sy to -sx
                                                        180 -> sx to -sy
                                                        else -> -sx to sy
                                                    }
                                                    // Amplify subtle head shifts for dramatic yet natural 3D window depth
                                                    val fx = (ux * 1.95f).coerceIn(-1f, 1f)
                                                    val fy = (uy * 1.95f).coerceIn(-1f, 1f)
                                                    // Estimate depth Z from relative face width (leaning closer = positive Z!)
                                                    val relSize = (b.width().toFloat() / aw).coerceIn(0.05f, 0.9f)
                                                    if (baseSize == 0f) baseSize = relSize
                                                    else baseSize += (relSize - baseSize) * 0.008f
                                                    val fz = (((relSize - baseSize) / baseSize.coerceAtLeast(0.1f)) * 0.85f).coerceIn(-0.45f, 0.45f)
                                                    onFace(fx, fy, fz)
                                                }
                                            },
                                            h,
                                        )
                                    }
                                }

                                override fun onConfigureFailed(s: CameraCaptureSession) {
                                    AppLog.d("face-parallax: camera capture session configure failed")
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
                    AppLog.d("face-parallax: front camera error $error")
                    runCatching { dev.close() }
                    if (camera === dev) camera = null
                }
            }, h)
        }.onFailure {
            AppLog.d("face-parallax: unavailable (${it.javaClass.simpleName})")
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
