package com.music.spotui.ui.playful

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.spotui.di.Haptics
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Design tokens and tactile liquid-spring physics for Lobo's **Playful** Neo-Brutalist Pop UI.
 * Inspired by bold comic-stroke cards, hard offset ink shadows, pop-arcade sliders, and juicy
 * spring interactions that squish into their shadow on press.
 */
object Playful {
    val Cream = Color(0xFFFFF6E5)
    val SunYellow = Color(0xFFFFCF33)
    val Coral = Color(0xFFFF4B42)
    val ArcadeRose = Color(0xFFF25566)
    val Lime = Color(0xFFD9FF32)
    val LoboMint = Color(0xFF19F089)
    val Sky = Color(0xFF7BE8FF)
    val Pink = Color(0xFFFF88B5)
    val Lavender = Color(0xFFCBB6FF)
    val Card = Color(0xFFFFFFFF)
    val Ink = Color(0xFF121419)
    val MutedInk = Color(0xFF555C6B)

    val BorderWidth = 2.5.dp
    val ShadowOffset = 4.dp

    val PopPalette = listOf(SunYellow, Coral, Lime, Sky, Pink, Lavender, LoboMint)

    enum class PlayerMood(val label: String, val bg: Color, val accent: Color, val onBg: Color) {
        YELLOW("Sunburst", SunYellow, Coral, Ink),
        CORAL("Pop Coral", Coral, SunYellow, Color.White),
        CREAM("Cream Pop", Cream, Lime, Ink),
        ROSE("Arcade", ArcadeRose, SunYellow, Color.White),
    }

    var activeMood by mutableStateOf(PlayerMood.YELLOW)

    fun <T> liquidSpring() = spring<T>(dampingRatio = 0.48f, stiffness = 360f)
    fun <T> snapSpring() = spring<T>(dampingRatio = 0.56f, stiffness = 520f)
    fun <T> jellySpring() = spring<T>(dampingRatio = 0.40f, stiffness = 320f)
}

/**
 * Balatro-inspired tactile juice & animated CRT filter state for the **Playful** UI.
 *
 * - [screenShake]: damped micro-shake + tilt kick whenever buttons, cards, or transport controls
 *   are tapped (inspired directly by Balatro's punchy arcade feedback & Reference #2's
 *   `SCREENSHAKE` arcade setting).
 * - [crtMode]: live animated retro CRT scanline + rolling phosphor refresh beam + warm corner
 *   vignette overlay floating cleanly above Playful screens without intercepting touch input.
 */
object PlayfulJuice {
    private const val PREFS = "lobo_playful_juice"
    private const val KEY_SHAKE = "shake_level"
    private const val KEY_CRT = "crt_mode"
    private const val KEY_MOOD = "player_mood"
    private const val KEY_PARALLAX = "parallax_3d"

    enum class ShakeLevel(val label: String, val multiplier: Float) {
        OFF("OFF", 0f),
        NORMAL("NORMAL", 1f),
        WILD("WILD", 1.75f),
    }

    enum class CrtMode(val label: String, val intensity: Float) {
        OFF("OFF", 0f),
        SUBTLE("ON", 1f),
        ARCADE("ARCADE", 1.7f),
    }

    var screenShake by mutableStateOf(ShakeLevel.NORMAL)
        private set
    var crtMode by mutableStateOf(CrtMode.SUBTLE)
        private set
    var parallax3d by mutableStateOf(true)
        private set

    internal var shakeTick by mutableIntStateOf(0)
        private set
    internal var shakeStrength by mutableFloatStateOf(1f)
        private set
    internal var shakeDirection by mutableFloatStateOf(1f)
        private set

    @Volatile private var loaded = false

    fun ensureLoaded(context: Context) {
        if (loaded) return
        loaded = true
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        p.getString(KEY_SHAKE, null)?.let { name ->
            runCatching { screenShake = ShakeLevel.valueOf(name) }
        }
        p.getString(KEY_CRT, null)?.let { name ->
            runCatching { crtMode = CrtMode.valueOf(name) }
        }
        p.getString(KEY_MOOD, null)?.let { name ->
            runCatching { Playful.activeMood = Playful.PlayerMood.valueOf(name) }
        }
        parallax3d = p.getBoolean(KEY_PARALLAX, true)
    }

    fun setParallax3d(context: Context, enabled: Boolean) {
        parallax3d = enabled
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_PARALLAX, enabled).apply()
        triggerShake(0.8f)
    }

    fun setShakeLevel(context: Context, level: ShakeLevel) {
        screenShake = level
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_SHAKE, level.name).apply()
        if (level != ShakeLevel.OFF) triggerShake(1.15f)
    }

    fun cycleShakeLevel(context: Context) {
        val entries = ShakeLevel.entries
        val next = entries[(entries.indexOf(screenShake) + 1) % entries.size]
        setShakeLevel(context, next)
    }

    fun setCrtMode(context: Context, mode: CrtMode) {
        crtMode = mode
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_CRT, mode.name).apply()
        triggerShake(0.85f)
    }

    fun cycleCrtMode(context: Context) {
        val entries = CrtMode.entries
        val next = entries[(entries.indexOf(crtMode) + 1) % entries.size]
        setCrtMode(context, next)
    }

    fun setPlayerMood(context: Context, mood: Playful.PlayerMood) {
        Playful.activeMood = mood
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_MOOD, mood.name).apply()
        triggerShake(0.9f)
    }

    /** Fires a crisp Balatro-style damped screen shake pulse! */
    fun triggerShake(intensity: Float = 1f) {
        if (screenShake == ShakeLevel.OFF) return
        if (screenShake == ShakeLevel.WILD && intensity >= 1.0f) Haptics.thud()
        shakeStrength = intensity.coerceIn(0.35f, 2.2f)
        shakeDirection = if (shakeTick % 2 == 0) 1f else -1f
        shakeTick++
    }
}

/**
 * Tracks the exact screen position (`0..1` normalized) of the button or card just tapped so Playful
 * page transitions can **zoom organically straight out of / back into that exact button** (like
 * diving into the tapped card!).
 */
object PlayfulTransitionOrigin {
    @Volatile var x: Float = 0.5f
    @Volatile var y: Float = 0.5f
    @Volatile var capturedAtMs: Long = 0L

    fun capture(normX: Float, normY: Float) {
        x = normX.coerceIn(0.08f, 0.92f)
        y = normY.coerceIn(0.08f, 0.92f)
        capturedAtMs = System.currentTimeMillis()
    }

    fun current(): TransformOrigin {
        val fresh = System.currentTimeMillis() - capturedAtMs < 1_800L
        return if (fresh) TransformOrigin(x, y) else TransformOrigin.Center
    }
}

/** Smooth normalized device tilt (`-1f..1f` on X and Y) driving live 3D depth parallax. */
@Immutable
data class PlayfulTilt(val x: Float = 0f, val y: Float = 0f)

val LocalPlayfulTilt = compositionLocalOf { PlayfulTilt() }

/**
 * Registers a single ultra-lightweight gravity/accelerometer listener for Playful 3D parallax.
 * Auto-recenters slowly around the user's comfortable holding angle so tilting the phone in any
 * posture creates instant, silky 3D pop-out depth between background, shadows, and foreground cards!
 */
@Composable
fun rememberPlayfulTilt(enabled: Boolean): PlayfulTilt {
    val context = LocalContext.current
    val reduce = com.music.spotui.ui.look.rememberReduceMotion()
    val active = enabled && !reduce && PlayfulJuice.parallax3d
    var tilt by remember { mutableStateOf(PlayfulTilt()) }

    DisposableEffect(context, active) {
        if (!active) {
            tilt = PlayfulTilt()
            return@DisposableEffect onDispose { }
        }
        val sm = runCatching { context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager }.getOrNull()
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sm == null || sensor == null) {
            tilt = PlayfulTilt()
            return@DisposableEffect onDispose { }
        }

        var baseInit = false
        var baseX = 0f
        var baseY = 0f
        var smoothX = 0f
        var smoothY = 0f
        var lastEmitNs = 0L

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val now = event.timestamp
                if (now - lastEmitNs < 16_000_000L) return // ~60fps cap
                lastEmitNs = now

                val gx = (event.values.getOrNull(0) ?: 0f) / 9.81f
                val gy = (event.values.getOrNull(1) ?: 0f) / 9.81f
                if (!baseInit) {
                    baseInit = true
                    baseX = gx
                    baseY = gy
                } else {
                    // Gently adapt baseline to comfortable holding posture
                    baseX += (gx - baseX) * 0.012f
                    baseY += (gy - baseY) * 0.012f
                }

                val targetX = (-(gx - baseX) * 2.8f).coerceIn(-1f, 1f)
                val targetY = ((gy - baseY) * 2.8f).coerceIn(-1f, 1f)
                smoothX += (targetX - smoothX) * 0.18f
                smoothY += (targetY - smoothY) * 0.18f

                if (kotlin.math.abs(smoothX - tilt.x) > 0.008f || kotlin.math.abs(smoothY - tilt.y) > 0.008f) {
                    tilt = PlayfulTilt(smoothX, smoothY)
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }

        runCatching { sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME) }
        onDispose {
            runCatching { sm.unregisterListener(listener) }
        }
    }

    return tilt
}

/** Tracks this composable's center in root coordinates so clicking it can launch a zoom-through transition! */
@Composable
internal fun rememberOriginTracker(): Pair<Modifier, () -> Unit> {
    val metrics = LocalContext.current.resources.displayMetrics
    val coords = remember { floatArrayOf(0.5f, 0.5f) }
    val mod = Modifier.onGloballyPositioned { layout ->
        val pos = layout.positionInRoot()
        val cx = pos.x + layout.size.width * 0.5f
        val cy = pos.y + layout.size.height * 0.5f
        val w = metrics.widthPixels.coerceAtLeast(1).toFloat()
        val h = metrics.heightPixels.coerceAtLeast(1).toFloat()
        coords[0] = (cx / w).coerceIn(0.08f, 0.92f)
        coords[1] = (cy / h).coerceIn(0.08f, 0.92f)
    }
    val fire: () -> Unit = { PlayfulTransitionOrigin.capture(coords[0], coords[1]) }
    return mod to fire
}

/**
 * Balatro-inspired screen shake host modifier. Wrap Playful root containers with this so every
 * button press delivers a snappy, damped micro-jolt (`translationX/Y` + subtle `rotationZ` kick)
 * without re-laying out any children. Automatically disabled when Reduce Motion or Shake OFF is set.
 */
fun Modifier.balatroShakeHost(): Modifier = composed {
    val reduce = com.music.spotui.ui.look.rememberReduceMotion()
    val level = PlayfulJuice.screenShake
    val tick = PlayfulJuice.shakeTick
    val decay = remember { Animatable(0f) }

    LaunchedEffect(tick) {
        if (tick == 0 || reduce || level == PlayfulJuice.ShakeLevel.OFF) return@LaunchedEffect
        decay.snapTo(1f)
        decay.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = 195, easing = FastOutSlowInEasing),
        )
    }

    graphicsLayer {
        val d = decay.value
        if (d > 0.001f && !reduce && level != PlayfulJuice.ShakeLevel.OFF) {
            val amp = d * d * PlayfulJuice.shakeStrength * level.multiplier
            val dir = PlayfulJuice.shakeDirection
            val wave = (1f - d) * 26f
            translationX = sin(wave) * 5.8.dp.toPx() * amp * dir
            translationY = cos(wave * 1.35f) * 3.8.dp.toPx() * amp
            rotationZ = sin(wave * 0.9f) * 0.65f * amp * dir
        }
    }
}

/**
 * Animated retro CRT arcade glass filter floating cleanly over the Playful UI.
 * Draws drifting horizontal scanlines, a smooth rolling phosphor refresh beam, subtle RGB
 * phosphor edge glow, gentle CRT flicker, and rounded arcade vignette corners — purely visual
 * with zero touch interception.
 */
@Composable
fun PlayfulCrtOverlay(modifier: Modifier = Modifier) {
    val mode = PlayfulJuice.crtMode
    if (mode == PlayfulJuice.CrtMode.OFF) return
    val reduce = com.music.spotui.ui.look.rememberReduceMotion()
    val scale = mode.intensity
    val inf = rememberInfiniteTransition(label = "playfulCrt")

    val scanDrift by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 1800, easing = LinearEasing)),
        label = "crtDrift",
    )
    val rollBeam by inf.animateFloat(
        initialValue = -0.22f,
        targetValue = 1.22f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 4600, easing = LinearEasing)),
        label = "crtRollBeam",
    )
    val flicker by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 290, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "crtFlicker",
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // 1. Subtle animated CRT horizontal scanlines
        val lineStep = 3.5.dp.toPx().coerceAtLeast(4f)
        val lineThickness = 1.15.dp.toPx().coerceAtLeast(1.3f)
        val yOffset = if (reduce) 0f else scanDrift * lineStep
        val flickerAlpha = if (reduce) 0f else (flicker - 0.5f) * 0.012f * scale
        val scanAlpha = (0.075f * scale + flickerAlpha).coerceIn(0.02f, 0.22f)
        val scanColor = Color.Black.copy(alpha = scanAlpha)

        var y = yOffset
        while (y < h) {
            drawRect(
                color = scanColor,
                topLeft = Offset(0f, y),
                size = Size(w, lineThickness),
            )
            y += lineStep
        }

        // 2. Smooth rolling phosphor CRT refresh scan beam
        if (!reduce) {
            val beamHeight = h * 0.14f
            val beamTop = rollBeam * h - beamHeight * 0.5f
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = (0.055f * scale).coerceAtMost(0.14f)),
                        Playful.Sky.copy(alpha = (0.032f * scale).coerceAtMost(0.08f)),
                        Color.Transparent,
                    ),
                    startY = beamTop,
                    endY = beamTop + beamHeight,
                ),
                topLeft = Offset(0f, beamTop),
                size = Size(w, beamHeight),
            )
        }

        // 3. Subtle Balatro RGB phosphor vertical chromatic shimmer at outer edges
        val edgeW = 10.dp.toPx()
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(Color(0xFFFF3864).copy(alpha = 0.075f * scale), Color.Transparent),
                startX = 0f,
                endX = edgeW,
            ),
            topLeft = Offset.Zero,
            size = Size(edgeW, h),
        )
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(Color.Transparent, Color(0xFF00F0FF).copy(alpha = 0.075f * scale)),
                startX = w - edgeW,
                endX = w,
            ),
            topLeft = Offset(w - edgeW, 0f),
            size = Size(edgeW, h),
        )

        // 4. Warm curved arcade CRT vignette around screen perimeter
        val vignetteR = maxOf(w, h) * 0.78f
        drawRect(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to Color.Transparent,
                    0.72f to Color.Transparent,
                    0.92f to Color(0xFF140B1A).copy(alpha = (0.10f * scale).coerceAtMost(0.24f)),
                    1.0f to Color(0xFF0A0610).copy(alpha = (0.22f * scale).coerceAtMost(0.42f)),
                ),
                center = Offset(w * 0.5f, h * 0.5f),
                radius = vignetteR,
            ),
            size = size,
        )
    }
}

/**
 * Signature Neo-Brutalist card with thick crisp [Playful.Ink] border and a solid hard offset comic
 * shadow. On press, the surface physically depresses smoothly into its shadow and rebounds with a
 * juicy liquid spring.
 */
@Composable
fun PlayfulCard(
    modifier: Modifier = Modifier,
    containerColor: Color = Playful.Card,
    borderColor: Color = Playful.Ink,
    shadowColor: Color = Playful.Ink,
    cornerRadius: Dp = 18.dp,
    borderWidth: Dp = Playful.BorderWidth,
    shadowOffset: Dp = Playful.ShadowOffset,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val parallaxTilt = LocalPlayfulTilt.current
    val (originMod, captureOrigin) = rememberOriginTracker()
    val shift by animateDpAsState(
        targetValue = if (pressed && onClick != null) shadowOffset * 0.85f else 0.dp,
        animationSpec = Playful.snapSpring(),
        label = "playfulCardShift",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed && onClick != null) 0.96f else 1f,
        animationSpec = Playful.liquidSpring(),
        label = "playfulCardScale",
    )
    val pressTilt by animateFloatAsState(
        targetValue = if (pressed && onClick != null) -1.3f else 0f,
        animationSpec = Playful.jellySpring(),
        label = "playfulCardTilt",
    )
    val shape = RoundedCornerShape(cornerRadius)
    val shadowX = shadowOffset - (parallaxTilt.x * 3.0f).dp
    val shadowY = shadowOffset - (parallaxTilt.y * 2.4f).dp

    Box(
        modifier = modifier
            .then(originMod)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                rotationZ = pressTilt
                rotationY = parallaxTilt.x * 4.2f
                rotationX = -parallaxTilt.y * 3.4f
                cameraDistance = 15f * density
            }
            .padding(end = shadowOffset, bottom = shadowOffset),
        propagateMinConstraints = true,
    ) {
        // Hard solid comic offset shadow reacting in 3D parallax opposite to tilt!
        Box(
            Modifier
                .matchParentSize()
                .offset(x = shadowX, y = shadowY)
                .clip(shape)
                .background(shadowColor),
        )
        // Tactile foreground surface elevated in 3D space
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset(x = shift + (parallaxTilt.x * 1.6f).dp, y = shift + (parallaxTilt.y * 1.4f).dp)
                .clip(shape)
                .background(containerColor)
                .border(borderWidth, borderColor, shape)
                .then(
                    if (onClick != null) {
                        Modifier.clickable(
                            interactionSource = interaction,
                            indication = null,
                        ) {
                            captureOrigin()
                            Haptics.click()
                            PlayfulJuice.triggerShake(0.65f)
                            onClick()
                        }
                    } else Modifier,
                ),
            content = content,
        )
    }
}

/** Chunky Neo-Brutalist pill button (e.g., Lime Play, Yellow Shuffle, Black Pill Badge). */
@Composable
fun PlayfulPillButton(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    containerColor: Color = Playful.Lime,
    contentColor: Color = Playful.Ink,
    shadowOffset: Dp = 3.5.dp,
    cornerRadius: Dp = 999.dp,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val parallaxTilt = LocalPlayfulTilt.current
    val (originMod, captureOrigin) = rememberOriginTracker()
    val shift by animateDpAsState(
        targetValue = if (pressed) shadowOffset * 0.85f else 0.dp,
        animationSpec = Playful.snapSpring(),
        label = "pillShift",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = Playful.liquidSpring(),
        label = "pillScale",
    )
    val tilt by animateFloatAsState(
        targetValue = if (pressed) -1.8f else 0f,
        animationSpec = Playful.jellySpring(),
        label = "pillTilt",
    )
    val shape = RoundedCornerShape(cornerRadius)
    val shadowX = shadowOffset - (parallaxTilt.x * 2.4f).dp
    val shadowY = shadowOffset - (parallaxTilt.y * 2.0f).dp

    Box(
        modifier = modifier
            .then(originMod)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                rotationZ = tilt
                rotationY = parallaxTilt.x * 4.5f
                rotationX = -parallaxTilt.y * 3.5f
                cameraDistance = 14f * density
            }
            .padding(end = shadowOffset, bottom = shadowOffset),
        propagateMinConstraints = true,
    ) {
        Box(
            Modifier
                .matchParentSize()
                .offset(x = shadowX, y = shadowY)
                .clip(shape)
                .background(Playful.Ink),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .offset(x = shift + (parallaxTilt.x * 1.4f).dp, y = shift + (parallaxTilt.y * 1.2f).dp)
                .clip(shape)
                .background(containerColor)
                .border(Playful.BorderWidth, Playful.Ink, shape)
                .clickable(interactionSource = interaction, indication = null) {
                    captureOrigin()
                    Haptics.click()
                    PlayfulJuice.triggerShake(1.0f)
                    onClick()
                }
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(18.dp))
                if (text.isNotBlank()) Spacer(Modifier.width(6.dp))
            }
            if (text.isNotBlank()) {
                Text(
                    text = text,
                    color = contentColor,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Square/Circular chunky tactile icon push-button. */
@Composable
fun PlayfulIconButton(
    icon: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
    containerColor: Color = Playful.Card,
    contentColor: Color = Playful.Ink,
    cornerRadius: Dp = 14.dp,
    shadowOffset: Dp = 3.dp,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val parallaxTilt = LocalPlayfulTilt.current
    val (originMod, captureOrigin) = rememberOriginTracker()
    val shift by animateDpAsState(
        targetValue = if (pressed) shadowOffset * 0.9f else 0.dp,
        animationSpec = Playful.snapSpring(),
        label = "iconShift",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = Playful.liquidSpring(),
        label = "iconScale",
    )
    val tilt by animateFloatAsState(
        targetValue = if (pressed) 2.4f else 0f,
        animationSpec = Playful.jellySpring(),
        label = "iconTilt",
    )
    val shape = RoundedCornerShape(cornerRadius)
    val shadowX = shadowOffset - (parallaxTilt.x * 2.2f).dp
    val shadowY = shadowOffset - (parallaxTilt.y * 2.0f).dp

    Box(
        modifier = modifier
            .then(originMod)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                rotationZ = tilt
                rotationY = parallaxTilt.x * 5f
                rotationX = -parallaxTilt.y * 4f
                cameraDistance = 14f * density
            }
            .size(size + shadowOffset),
    ) {
        Box(
            Modifier
                .size(size)
                .offset(x = shadowX, y = shadowY)
                .clip(shape)
                .background(Playful.Ink),
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(size)
                .offset(x = shift + (parallaxTilt.x * 1.4f).dp, y = shift + (parallaxTilt.y * 1.2f).dp)
                .clip(shape)
                .background(containerColor)
                .border(Playful.BorderWidth, Playful.Ink, shape)
                .clickable(interactionSource = interaction, indication = null) {
                    captureOrigin()
                    Haptics.click()
                    PlayfulJuice.triggerShake(0.95f)
                    onClick()
                },
        ) {
            Icon(icon, contentDescription = contentDescription, tint = contentColor, modifier = Modifier.size(iconSize))
        }
    }
}

/** Bold sticker badge (e.g., LOBO, VERIFIED, BPM). */
@Composable
fun PlayfulBadge(
    text: String,
    containerColor: Color = Playful.SunYellow,
    contentColor: Color = Playful.Ink,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(containerColor)
            .border(2.dp, Playful.Ink, RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            color = contentColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 0.5.sp,
            maxLines = 1,
        )
    }
}

/** Comic pop bold title with crisp ink drop-shadow (like the Settings header in reference #2). */
@Composable
fun PlayfulPopTitle(
    text: String,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 30.sp,
    fillColor: Color = Playful.SunYellow,
    shadowColor: Color = Playful.Ink,
) {
    Box(modifier = modifier) {
        Text(
            text = text,
            color = shadowColor,
            fontSize = fontSize,
            fontWeight = FontWeight.Black,
            modifier = Modifier.offset(x = 2.5.dp, y = 2.5.dp),
        )
        Text(
            text = text,
            color = shadowColor,
            fontSize = fontSize,
            fontWeight = FontWeight.Black,
            modifier = Modifier.offset(x = (-1.2).dp, y = (-1.2).dp),
        )
        Text(
            text = text,
            color = fillColor,
            fontSize = fontSize,
            fontWeight = FontWeight.Black,
        )
    }
}

/**
 * Interactive segmented pop-arcade progress/volume slider (inspired by reference #2):
 * chunky segmented pill slots + glossy oversized ink thumb that scales up smoothly on drag.
 */
@Composable
fun PlayfulSegmentedSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit = {},
    modifier: Modifier = Modifier,
    segments: Int = 8,
    activeColor: Color = Color.White,
    inactiveColor: Color = Playful.Ink.copy(alpha = 0.22f),
    thumbColor: Color = Playful.Ink,
) {
    var widthPx by remember { mutableFloatStateOf(1f) }
    var dragging by remember { mutableStateOf(false) }
    val thumbScale by animateFloatAsState(
        targetValue = if (dragging) 1.28f else 1f,
        animationSpec = Playful.jellySpring(),
        label = "thumbScale",
    )
    val clamped = value.coerceIn(0f, 1f)

    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val frac = (offset.x / widthPx).coerceIn(0f, 1f)
                    Haptics.click()
                    onValueChange(frac)
                    onValueChangeFinished()
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        dragging = true
                        onValueChange((offset.x / widthPx).coerceIn(0f, 1f))
                    },
                    onDragEnd = {
                        dragging = false
                        onValueChangeFinished()
                    },
                    onDragCancel = {
                        dragging = false
                        onValueChangeFinished()
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        onValueChange((change.position.x / widthPx).coerceIn(0f, 1f))
                    },
                )
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val cy = size.height / 2f
            val trackH = 10.dp.toPx()
            val gap = 4.dp.toPx()
            val pad = 12.dp.toPx()
            val usableW = (size.width - pad * 2f).coerceAtLeast(24f)
            val segW = (usableW - gap * (segments - 1)) / segments
            val filledX = pad + usableW * clamped

            for (i in 0 until segments) {
                val sx = pad + i * (segW + gap)
                val segEnd = sx + segW
                // Background segment pill
                drawRoundRect(
                    color = inactiveColor,
                    topLeft = Offset(sx, cy - trackH / 2f),
                    size = Size(segW, trackH),
                    cornerRadius = CornerRadius(trackH / 2f, trackH / 2f),
                )
                // Active filled portion
                if (filledX > sx) {
                    val fillW = (filledX - sx).coerceIn(0f, segW)
                    drawRoundRect(
                        color = activeColor,
                        topLeft = Offset(sx, cy - trackH / 2f),
                        size = Size(fillW, trackH),
                        cornerRadius = CornerRadius(trackH / 2f, trackH / 2f),
                    )
                }
                // Crisp outline
                drawRoundRect(
                    color = Playful.Ink,
                    topLeft = Offset(sx, cy - trackH / 2f),
                    size = Size(segW, trackH),
                    cornerRadius = CornerRadius(trackH / 2f, trackH / 2f),
                    style = Stroke(width = 1.6.dp.toPx()),
                )
            }

            // Oversized bouncy ink thumb
            val thumbR = 11.dp.toPx() * thumbScale
            val tx = filledX.coerceIn(pad, size.width - pad)
            drawCircle(
                color = Color.White,
                radius = thumbR + 2.dp.toPx(),
                center = Offset(tx, cy),
            )
            drawCircle(
                color = thumbColor,
                radius = thumbR,
                center = Offset(tx, cy),
            )
        }
    }
}

/** Dancing 4-bar playful equalizer indicator that bounces softly while audio plays. */
@Composable
fun PlayfulEqualizerBars(
    playing: Boolean,
    color: Color = Playful.Ink,
    modifier: Modifier = Modifier,
) {
    val inf = rememberInfiniteTransition(label = "playfulEq")
    val phase by inf.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(950, easing = LinearEasing)),
        label = "eqPhase",
    )
    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
        modifier = modifier.height(16.dp),
    ) {
        val offsets = floatArrayOf(0f, 1.4f, 2.8f, 0.8f)
        for (i in 0..3) {
            val h = if (playing) {
                val wave = (sin(phase + offsets[i]) * 0.5f + 0.5f)
                (4f + wave * 12f).dp
            } else 4.dp
            Box(
                Modifier
                    .width(3.5.dp)
                    .height(h)
                    .clip(RoundedCornerShape(50))
                    .background(color),
            )
        }
    }
}

/**
 * Multi-layer 3D parallax animated background doodles (Far Back + Mid Back Z-layers reacting to
 * both live phone tilt via [LocalPlayfulTilt] and list scroll via [scrollOffsetPx]).
 * Respects Reduce Motion automatically.
 */
@Composable
fun PlayfulBackgroundDoodles(
    modifier: Modifier = Modifier,
    color: Color = Playful.Ink.copy(alpha = 0.08f),
    gearPattern: Boolean = false,
    active: Boolean = true,
    scrollOffsetPx: () -> Float = { 0f },
) {
    val reduce = com.music.spotui.ui.look.rememberReduceMotion()
    val tilt = LocalPlayfulTilt.current
    val inf = rememberInfiniteTransition(label = "doodles")
    val drift by inf.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (active) 3200 else 5400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "doodleDrift",
    )
    val spin by inf.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16000, easing = LinearEasing),
        ),
        label = "doodleSpin",
    )

    Canvas(modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val dy = if (reduce) 0f else drift * 10.dp.toPx()
        val angle = if (reduce) 0f else spin
        val scrollY = scrollOffsetPx()

        // ── Layer 0 (Far Back 3D plane): huge translucent pop blobs / dot grid shifting deeply opposite to tilt ──
        val farShiftX = -tilt.x * 26.dp.toPx()
        val farShiftY = -tilt.y * 22.dp.toPx() - (scrollY * 0.14f)
        val farColor = color.copy(alpha = (color.alpha * 0.65f).coerceIn(0.03f, 0.25f))
        val farOrbs = listOf(
            Triple(0.18f, 0.20f, 54.dp.toPx()),
            Triple(0.84f, 0.44f, 68.dp.toPx()),
            Triple(0.22f, 0.76f, 60.dp.toPx()),
        )
        farOrbs.forEachIndexed { idx, (fx, fy, rad) ->
            val ox = w * fx + farShiftX
            val rawOy = h * fy + farShiftY + (if (idx % 2 == 0) dy * 0.6f else -dy * 0.6f)
            val oy = ((rawOy % (h + rad * 2f)) + (h + rad * 2f)) % (h + rad * 2f) - rad
            drawCircle(color = farColor, radius = rad, center = Offset(ox, oy), style = Stroke(width = 3.5.dp.toPx()))
            drawCircle(color = farColor.copy(alpha = farColor.alpha * 0.55f), radius = rad * 0.52f, center = Offset(ox, oy))
        }

        // ── Layer 1 (Mid Back 3D plane): comic sparkles, rings & spinning arcade gears ──
        val midShiftX = -tilt.x * 14.dp.toPx()
        val midShiftY = -tilt.y * 12.dp.toPx() - (scrollY * 0.34f)

        val points = listOf(
            Triple(0.12f, 0.14f, 1.0f),
            Triple(0.86f, 0.11f, 0.85f),
            Triple(0.24f, 0.36f, 0.7f),
            Triple(0.78f, 0.32f, 1.1f),
            Triple(0.10f, 0.62f, 0.9f),
            Triple(0.88f, 0.58f, 0.8f),
            Triple(0.28f, 0.82f, 1.0f),
            Triple(0.74f, 0.86f, 0.95f),
        )

        points.forEachIndexed { idx, (fx, fy, sc) ->
            val depthMul = if (idx % 2 == 0) 1.0f else 0.72f
            val cx = w * fx + midShiftX * depthMul
            val rawCy = h * fy + midShiftY * depthMul + if (idx % 2 == 0) dy else -dy
            val cy = ((rawCy % (h + 80f)) + (h + 80f)) % (h + 80f) - 40f
            val r = 14.dp.toPx() * sc
            if (gearPattern) {
                rotate(degrees = if (idx % 2 == 0) angle else -angle, pivot = Offset(cx, cy)) {
                    drawCircle(color = color, radius = r * 0.55f, center = Offset(cx, cy), style = Stroke(width = 3.dp.toPx()))
                    for (tooth in 0 until 8) {
                        val a = tooth * (PI / 4.0)
                        val tx = cx + cos(a).toFloat() * r * 0.85f
                        val ty = cy + sin(a).toFloat() * r * 0.85f
                        drawCircle(color = color, radius = 3.dp.toPx() * sc, center = Offset(tx, ty))
                    }
                }
            } else {
                // 4-point comic sparkle star & hollow ring mix (like reference #1 & #3)
                if (idx % 3 == 0) {
                    drawCircle(color = color, radius = r * 0.75f, center = Offset(cx, cy), style = Stroke(width = 2.5.dp.toPx()))
                } else {
                    rotate(degrees = (if (idx % 2 == 0) 15f else -15f) + (if (reduce) 0f else drift * 8f), pivot = Offset(cx, cy)) {
                        val star = Path().apply {
                            moveTo(cx, cy - r)
                            quadraticTo(cx, cy, cx + r, cy)
                            quadraticTo(cx, cy, cx, cy + r)
                            quadraticTo(cx, cy, cx - r, cy)
                            quadraticTo(cx, cy, cx, cy - r)
                            close()
                        }
                        drawPath(star, color = color)
                    }
                }
            }
        }
    }
}

/** Tactile pill switch inspired by Reference #2's crisp black arcade toggles. */
@Composable
fun PlayfulTogglePill(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onLabel: String = "ON",
    offLabel: String = "OFF",
) {
    val bg by animateColorAsState(
        targetValue = if (checked) Playful.Lime else Playful.Ink,
        animationSpec = tween(200),
        label = "toggleBg",
    )
    val fg = if (checked) Playful.Ink else Color.White
    val scale by animateFloatAsState(
        targetValue = if (checked) 1.03f else 0.98f,
        animationSpec = Playful.liquidSpring(),
        label = "toggleScale",
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(2.dp, Playful.Ink, RoundedCornerShape(50))
            .clickable {
                Haptics.toggle(!checked)
                PlayfulJuice.triggerShake(0.95f)
                onCheckedChange(!checked)
            }
            .padding(horizontal = 16.dp, vertical = 7.dp),
    ) {
        Text(
            text = if (checked) onLabel else offLabel,
            color = fg,
            fontSize = 12.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 0.6.sp,
        )
    }
}
