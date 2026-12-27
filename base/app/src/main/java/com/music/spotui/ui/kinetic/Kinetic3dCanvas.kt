package com.music.spotui.ui.kinetic

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.spotui.di.Haptics
import com.music.spotui.ui.look.LocalSpatialParallax
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin

/**
 * **Hollow-Box 3D Wireframe Perspective Corridor** (Ref 2 — Over Sight 3D Gallery + Hollow-Phone
 * Eye-Tracking illusion!):
 *
 * - Draws a crisp 1-point perspective wireframe tunnel (walls, ceiling, floor, depth rings).
 * - **Scrolling down** continuously expands the depth rings outward → camera flies **deeper IN**.
 * - **Scrolling up** smoothly pulls the depth rings inward → camera glides **backward OUT**.
 * - **3D Eye/Face Tracking**: the vanishing point shifts strongly opposite your head `(pose.x, pose.y)`
 *   and scales with `pose.z`, making your phone screen genuinely feel like a **hollow 3D box** you
 *   can peek inside!
 */
@Composable
fun KineticCorridorBackground(
    scrollOffsetPx: () -> Float,
    modifier: Modifier = Modifier,
    showWireframe: Boolean = KineticPref.corridorWireframe,
) {
    val pose = LocalSpatialParallax.current
    val bg = Kinetic.Bg
    val vignette = Kinetic.BgVignette
    val lineColor = Kinetic.GridLine
    val accent = Kinetic.Accent
    val isLight = Kinetic.isLight

    Canvas(modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // Studio backdrop gradient (deep void in Dark Obsidian, soft silver studio in Studio Light)
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(bg, bg, vignette),
                startY = 0f,
                endY = h,
            ),
        )

        // Subtle atmospheric vanishing-point glow reacting to eye/face pose
        val vpX = w * 0.5f - pose.x * 96.dp.toPx()
        val vpY = h * 0.42f - pose.y * 84.dp.toPx()
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    accent.copy(alpha = if (isLight) 0.08f else 0.12f),
                    Color.Transparent,
                ),
                center = Offset(vpX, vpY),
                radius = maxOf(w, h) * 0.68f,
            ),
        )

        if (!showWireframe) return@Canvas

        // Perspective tunnel inner back-wall box (grows slightly as viewer leans closer via pose.z!)
        val zExpand = 1f + pose.z * 0.16f
        val innerW = w * 0.22f * zExpand
        val innerH = h * 0.18f * zExpand
        val innerLeft = vpX - innerW * 0.5f
        val innerTop = vpY - innerH * 0.5f

        val strokeW = 1.dp.toPx()
        // 4 corner rays from screen edges into the vanishing box (left/right walls, ceiling, floor)
        val outerCorners = listOf(
            Offset(0f, 0f) to Offset(innerLeft, innerTop),
            Offset(w, 0f) to Offset(innerLeft + innerW, innerTop),
            Offset(w, h) to Offset(innerLeft + innerW, innerTop + innerH),
            Offset(0f, h) to Offset(innerLeft, innerTop + innerH),
        )
        outerCorners.forEach { (o, i) ->
            drawLine(lineColor, o, i, strokeWidth = strokeW)
        }

        // Extra wall/floor/ceiling perspective ribs (3 per face) for unmistakable hollow 3D box depth!
        for (k in 1..2) {
            val f = k / 3f
            // Ceiling & floor rays
            drawLine(lineColor.copy(alpha = lineColor.alpha * 0.65f), Offset(w * f, 0f), Offset(innerLeft + innerW * f, innerTop), strokeWidth = strokeW * 0.85f)
            drawLine(lineColor.copy(alpha = lineColor.alpha * 0.65f), Offset(w * f, h), Offset(innerLeft + innerW * f, innerTop + innerH), strokeWidth = strokeW * 0.85f)
            // Left & right wall rays
            drawLine(lineColor.copy(alpha = lineColor.alpha * 0.65f), Offset(0f, h * f), Offset(innerLeft, innerTop + innerH * f), strokeWidth = strokeW * 0.85f)
            drawLine(lineColor.copy(alpha = lineColor.alpha * 0.65f), Offset(w, h * f), Offset(innerLeft + innerW, innerTop + innerH * f), strokeWidth = strokeW * 0.85f)
        }

        // Continuous Z-axis depth rings moving WITH vertical scroll (scroll down = dive deeper IN!)
        val scrollNorm = (scrollOffsetPx() / 260.dp.toPx())
        val ringCount = 9
        for (i in 0 until ringCount) {
            // Fractional depth in [0, 1): 0 = deepest vanishing wall, 1 = screen glass plane
            val raw = ((i.toFloat() / ringCount) + scrollNorm) % 1f
            val depth = if (raw < 0f) raw + 1f else raw
            // Exponential perspective projection so rings accelerate naturally as they approach the camera
            val t = depth.pow(2.15f)
            val rx = innerLeft * (1f - t)
            val ry = innerTop * (1f - t)
            val rw = innerW + (w - innerW) * t
            val rh = innerH + (h - innerH) * t
            val ringAlpha = (lineColor.alpha * (0.28f + 0.85f * t)).coerceIn(0f, 0.36f)
            drawRect(
                color = lineColor.copy(alpha = ringAlpha),
                topLeft = Offset(rx, ry),
                size = Size(rw, rh),
                style = Stroke(width = strokeW * (0.7f + 0.5f * t)),
            )
        }

        // Tiny center reticle dot inside the vanishing chamber (Ref 2 signature HUD detail)
        drawCircle(
            color = lineColor.copy(alpha = (lineColor.alpha * 1.9f).coerceAtMost(0.55f)),
            radius = 2.dp.toPx(),
            center = Offset(vpX, vpY),
        )
    }
}

/**
 * Applies smooth **Z-axis Corridor Depth Physics** to each row/shelf inside a `LazyColumn`:
 * - Scrolling down zooms upcoming items **forward out of the tunnel** toward the viewer, and sweeps
 *   passing items gently past the top glass plane.
 * - Scrolling up pulls everything cleanly **back into the tunnel**.
 * - Fuses live 3D Eye/Face tracking tilt (`LocalSpatialParallax`) with zero recomposition cost!
 */
@Composable
fun Modifier.kineticCorridorRow(
    listState: LazyListState,
    itemIndex: Int,
    tiltFactor: Float = 1f,
): Modifier {
    val pose = LocalSpatialParallax.current
    val parallaxOn = KineticPref.parallax3d
    return this.graphicsLayer {
        val info = listState.layoutInfo
        val itemInfo = info.visibleItemsInfo.firstOrNull { it.index == itemIndex }
        val vpH = info.viewportSize.height.toFloat().coerceAtLeast(1f)
        // Normalized viewport position: -1 (top edge), 0 (focal sweet spot ~42%), +1 (bottom edge deep in tunnel)
        val normY = if (itemInfo != null) {
            val center = itemInfo.offset + itemInfo.size * 0.5f
            ((center - vpH * 0.42f) / (vpH * 0.62f)).coerceIn(-1.2f, 1.2f)
        } else 0f

        // Z-axis flythrough feel: bottom items start deeper/smaller (0.88x) & rise forward to 1.0x at focal zone;
        // top items expand subtly (1.03x) and tilt gently past the viewer as you dive deeper!
        val zScale = when {
            normY > 0f -> (1f - normY * 0.11f).coerceIn(0.84f, 1f)
            else -> (1f + abs(normY) * 0.035f).coerceIn(1f, 1.05f)
        }
        val eyeScale = if (parallaxOn && pose.active) 1f + pose.z * 0.045f else 1f
        val sc = zScale * eyeScale
        scaleX = sc
        scaleY = sc

        // Subtle perspective pitch as items emerge from deep tunnel -> pass overhead
        val baseRotX = -normY * 6.5f
        val eyeRotX = if (parallaxOn && pose.active) -pose.y * 5.0f * tiltFactor else 0f
        val eyeRotY = if (parallaxOn && pose.active) pose.x * 6.0f * tiltFactor else 0f
        rotationX = baseRotX + eyeRotX
        rotationY = eyeRotY
        cameraDistance = 12.5f * this.density

        if (parallaxOn && pose.active) {
            // Mid-depth shift inside the hollow phone box
            translationX = pose.x * 9.dp.toPx() * tiltFactor
            translationY = pose.y * 6.dp.toPx() * tiltFactor
        }

        // Depth atmospheric fade at far bottom / top clip edge
        val edgeFade = when {
            normY > 0.72f -> (1f - (normY - 0.72f) * 0.55f).coerceIn(0.65f, 1f)
            normY < -0.82f -> (1f - (-normY - 0.82f) * 0.65f).coerceIn(0.55f, 1f)
            else -> 1f
        }
        alpha = edgeFade
    }
}

/**
 * Right-edge **Vertical Depth Tick-Ruler HUD** (Ref 2): gives real-time visual feedback of your
 * Z-depth position inside the 3D corridor as you scroll up/down.
 */
@Composable
fun KineticDepthRuler(
    listState: LazyListState,
    totalCount: Int,
    modifier: Modifier = Modifier,
) {
    if (totalCount <= 1) return
    val lineCol = Kinetic.Hairline
    val activeCol = Kinetic.Ink
    val accent = Kinetic.Accent
    val frac = (listState.firstVisibleItemIndex.toFloat() / (totalCount - 1).coerceAtLeast(1)).coerceIn(0f, 1f)

    Canvas(modifier.width(16.dp).height(136.dp)) {
        val ticks = 15
        val step = size.height / (ticks - 1).coerceAtLeast(1)
        val activeTick = (frac * (ticks - 1)).toInt().coerceIn(0, ticks - 1)
        for (i in 0 until ticks) {
            val y = i * step
            val isActive = i == activeTick
            val isMajor = i % 5 == 0
            val len = when {
                isActive -> 13.dp.toPx()
                isMajor -> 9.dp.toPx()
                else -> 5.dp.toPx()
            }
            val c = when {
                isActive -> accent
                isMajor -> activeCol.copy(alpha = 0.5f)
                else -> lineCol
            }
            drawLine(
                color = c,
                start = Offset(size.width - len, y),
                end = Offset(size.width, y),
                strokeWidth = if (isActive) 2.dp.toPx() else 1.dp.toPx(),
            )
        }
    }
}

/**
 * **DISC™ Lightweight 3D Horizontal Carousel** (Ref 3):
 * - **`WAVE` mode**: Floating diagonal S-wave of angled 3D CD jewel cases / vinyl sleeves with live
 *   `rotationY`, subtle `rotationZ`, depth scale, and plastic specular light glint!
 * - **`SHELF` mode**: Clean studio shelf row with crisp 3D edge perspective.
 * - Pure GPU `graphicsLayer` (zero WebGL), stays 120fps on every Android phone.
 */
@Composable
fun <T> Kinetic3dCarousel(
    items: List<T>,
    key: (Int, T) -> Any,
    modifier: Modifier = Modifier,
    mode: KineticCarouselMode = KineticPref.carouselMode,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp),
    itemSpacing: Dp = 14.dp,
    itemContent: @Composable BoxScope.(index: Int, item: T, centerFocus: Float) -> Unit,
) {
    val rowState = rememberLazyListState()
    val pose = LocalSpatialParallax.current
    val parallaxOn = KineticPref.parallax3d

    LazyRow(
        state = rowState,
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(itemSpacing),
        modifier = modifier.fillMaxWidth(),
    ) {
        itemsIndexed(items, key = key) { idx, item ->
            val info = rowState.layoutInfo
            val itemInfo = info.visibleItemsInfo.firstOrNull { it.index == idx }
            val vpW = info.viewportSize.width.toFloat().coerceAtLeast(1f)
            // Signed normalized horizontal offset from viewport center (-1 = left edge, 0 = center, +1 = right edge)
            val normX = if (itemInfo != null) {
                val center = itemInfo.offset + itemInfo.size * 0.5f
                ((center - vpW * 0.5f) / (vpW * 0.55f)).coerceIn(-1.25f, 1.25f)
            } else 0f
            val centerFocus = (1f - abs(normX).coerceIn(0f, 1f))

            Box(
                modifier = Modifier
                    .padding(vertical = if (mode == KineticCarouselMode.WAVE) 14.dp else 4.dp)
                    .graphicsLayer {
                        val isWave = mode == KineticCarouselMode.WAVE
                        val yWave = if (isWave) sin(normX * (PI * 0.55)).toFloat() * 14.dp.toPx() else 0f
                        val rotY = if (isWave) -normX * 22f else -normX * 14f
                        val rotZ = if (isWave) normX * 3.5f else 0f
                        val sc = if (isWave) 0.90f + 0.12f * centerFocus else 0.94f + 0.06f * centerFocus

                        translationY = yWave + if (parallaxOn && pose.active) pose.y * 5.dp.toPx() else 0f
                        translationX = if (parallaxOn && pose.active) pose.x * 7.dp.toPx() else 0f
                        rotationY = rotY + if (parallaxOn && pose.active) pose.x * 8.5f else 0f
                        rotationX = if (parallaxOn && pose.active) -pose.y * 7.5f else 0f
                        rotationZ = rotZ
                        scaleX = sc
                        scaleY = sc
                        cameraDistance = 11.5f * this.density
                    },
            ) {
                itemContent(idx, item, centerFocus)
            }
        }
    }
}

/**
 * Adds a subtle translucent **polycarbonate CD Jewel Case spine & diagonal specular sheen** (Ref 3)
 * onto album artwork, catching light dynamically as you swipe or move your head!
 */
@Composable
fun Modifier.kineticJewelSheen(
    cornerRadius: Dp = 14.dp,
    focus: Float = 1f,
): Modifier {
    val pose = LocalSpatialParallax.current
    val isLight = Kinetic.isLight
    return this.drawWithContent {
        drawContent()
        val w = size.width
        val h = size.height
        val cr = CornerRadius(cornerRadius.toPx(), cornerRadius.toPx())

        // Left jewel-case spine groove
        val spineX = 9.dp.toPx().coerceAtMost(w * 0.1f)
        drawLine(
            color = Color.White.copy(alpha = if (isLight) 0.35f else 0.16f),
            start = Offset(spineX, 0f),
            end = Offset(spineX, h),
            strokeWidth = 1.dp.toPx(),
        )
        drawLine(
            color = Color.Black.copy(alpha = 0.28f),
            start = Offset(spineX + 1.2.dp.toPx(), 0f),
            end = Offset(spineX + 1.2.dp.toPx(), h),
            strokeWidth = 1.dp.toPx(),
        )

        // Diagonal moving plastic specular reflection
        val shift = (0.35f - pose.x * 0.45f) * w
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.Transparent,
                    Color.White.copy(alpha = (0.14f + 0.10f * focus).coerceAtMost(0.26f)),
                    Color.Transparent,
                ),
                start = Offset(shift - w * 0.35f, 0f),
                end = Offset(shift + w * 0.45f, h),
            ),
            cornerRadius = cr,
        )

        // Crisp 1px optical rim
        drawRoundRect(
            color = if (isLight) Color.Black.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.16f),
            cornerRadius = cr,
            style = Stroke(width = 1.dp.toPx()),
        )
    }
}

/** Architectural matte/glass card with crisp 1px hairline border and spring press physics. */
@Composable
fun KineticCard(
    modifier: Modifier = Modifier,
    containerColor: Color = Kinetic.Surface,
    cornerRadius: Dp = 16.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && onClick != null) 0.965f else 1f,
        animationSpec = Kinetic.pressSpring(),
        label = "kineticCardPress",
    )
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(containerColor)
            .border(Kinetic.BorderWidth, Kinetic.Hairline, shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(interactionSource = src, indication = null) {
                        Haptics.click()
                        onClick()
                    }
                } else Modifier,
            ),
        content = content,
    )
}

/** Minimal AWSMD / DISC™ style capsule pill button (Ref 3 & Ref 6). */
@Composable
fun KineticPill(
    text: String,
    selected: Boolean = false,
    icon: ImageVector? = null,
    accentDot: Color? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val bg by animateColorAsState(
        targetValue = if (selected) Kinetic.PillActiveBg else Kinetic.SurfaceGlass,
        animationSpec = tween(200),
        label = "kineticPillBg",
    )
    val fg by animateColorAsState(
        targetValue = if (selected) Kinetic.PillActiveFg else Kinetic.Ink,
        animationSpec = tween(200),
        label = "kineticPillFg",
    )
    val shape = RoundedCornerShape(50)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .clip(shape)
            .background(bg)
            .border(Kinetic.BorderWidth, if (selected) Color.Transparent else Kinetic.StrongBorder, shape)
            .clickable {
                Haptics.click()
                onClick()
            }
            .padding(horizontal = 14.dp, vertical = 7.dp),
    ) {
        if (accentDot != null) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(accentDot))
        }
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(15.dp))
        }
        Text(
            text = text,
            color = fg,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            letterSpacing = 0.3.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Circular minimal icon button with 1px architectural rim. */
@Composable
fun KineticIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    containerColor: Color = Kinetic.SurfaceGlass,
    tint: Color = Kinetic.Ink,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(containerColor)
            .border(Kinetic.BorderWidth, Kinetic.StrongBorder, CircleShape)
            .clickable {
                Haptics.click()
                onClick()
            },
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(size * 0.48f))
    }
}

/** Clean studio section header with numbered monospace index (`01 / ...`, Ref 2). */
@Composable
fun KineticSectionHeader(
    index: Int,
    title: String,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = String.format("%02d", index),
                color = Kinetic.Accent,
                fontFamily = Kinetic.Mono,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
            )
            Text(
                text = title,
                color = Kinetic.Ink,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.3).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (trailing != null) trailing()
    }
}

/** Consistent top navigation bar with Back button + uppercase monospace category tag for detail pages. */
@Composable
fun KineticTopBar(
    title: String,
    subtitle: String = "",
    onBack: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        KineticIconButton(
            icon = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "Back",
            onClick = onBack,
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
        ) {
            Text(
                text = title,
                color = Kinetic.Ink,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle.uppercase(),
                    color = Kinetic.Muted,
                    fontFamily = Kinetic.Mono,
                    fontSize = 10.sp,
                    letterSpacing = 1.2.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) trailing() else Spacer(Modifier.size(40.dp))
    }
}

/** Minimal architectural toggle switch matching Kinetic Dark Obsidian & Studio Light. */
@Composable
fun KineticToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onLabel: String = "ON",
    offLabel: String = "OFF",
) {
    val bg by animateColorAsState(
        targetValue = if (checked) Kinetic.Accent else Kinetic.SurfaceRaised,
        animationSpec = tween(200),
        label = "kineticToggleBg",
    )
    val fg = if (checked) Color(0xFF060608) else Kinetic.Muted
    val shape = RoundedCornerShape(50)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .clip(shape)
            .background(bg)
            .border(Kinetic.BorderWidth, if (checked) Color.Transparent else Kinetic.StrongBorder, shape)
            .clickable {
                Haptics.toggle(!checked)
                onCheckedChange(!checked)
            }
            .padding(horizontal = 14.dp, vertical = 6.dp),
    ) {
        Text(
            text = if (checked) onLabel else offLabel,
            color = fg,
            fontFamily = Kinetic.Mono,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
        )
    }
}
