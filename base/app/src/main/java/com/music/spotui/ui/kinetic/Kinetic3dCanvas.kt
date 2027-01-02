package com.music.spotui.ui.kinetic

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.myspoti.engine.R
import com.bumptech.glide.integration.compose.ExperimentalGlideComposeApi
import com.bumptech.glide.integration.compose.GlideImage
import com.bumptech.glide.integration.compose.placeholder
import com.music.spotui.di.Haptics
import com.music.spotui.ui.look.LocalSpatialParallax
import com.music.spotui.ui.look.ParallaxTuning
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

// ──────────────────────────────────────────────────────────────────────────
// 1. REF 2 ("NULL SIGNAL / OVER SIGHT") TRUE 3D WIREFRAME CORRIDOR GALLERY
// ──────────────────────────────────────────────────────────────────────────

/**
 * Full-screen architectural **1-Point Perspective Wireframe Corridor** (Ref 2):
 * - Dense crisp grid (`7×7` cells along left wall, right wall, ceiling, floor) converging into a
 *   deep central vanishing chamber.
 * - Depth rings move continuously with [cameraZ]: scrolling down expands rings outward (flying IN),
 *   scrolling up draws rings inward (backing OUT).
 * - Live **3D Eye/Face Tracking** shifts the vanishing chamber strongly opposite `(pose.x, pose.y)`
 *   and zooms subtly with `pose.z` so the phone screen genuinely feels like a hollow 3D tunnel!
 */
@Composable
fun KineticCorridorBackground(
    scrollOffsetPx: () -> Float,
    modifier: Modifier = Modifier,
    showWireframe: Boolean = KineticPref.corridorWireframe,
    cameraZ: (() -> Float)? = null,
) {
    val pose = LocalSpatialParallax.current
    val parallaxOn = KineticPref.parallax3d
    val bg = Kinetic.Bg
    val vignette = Kinetic.BgVignette
    val lineColor = Kinetic.GridLine
    val isLight = Kinetic.isLight

    Canvas(
        modifier
            .fillMaxSize()
            .graphicsLayer {
                if (parallaxOn && pose.active) {
                    // Counter-horizon roll + slight overscan so edges stay 100% covered during head roll
                    val roll = (-pose.headRollDeg * 0.22f).coerceIn(-5.5f, 5.5f)
                    rotationZ = roll
                    val overscan = 1.06f + (abs(roll) * 0.012f)
                    scaleX = overscan
                    scaleY = overscan
                }
            },
    ) {
        val w = size.width
        val h = size.height
        if (w <= 2f || h <= 2f) return@Canvas

        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(bg, bg, vignette),
                startY = 0f,
                endY = h,
            ),
        )

        if (!showWireframe) return@Canvas

        // 6-DOF Eye-tracked vanishing chamber offset + real head-distance (IPD) window expansion!
        val px = if (parallaxOn) pose.x else 0f
        val py = if (parallaxOn) pose.y else 0f
        val pz = if (parallaxOn) pose.z else 0f
        val closeness = if (parallaxOn) (1f / pose.eyeDistanceNorm.coerceIn(0.65f, 1.40f)) else 1f
        val effYaw = if (parallaxOn) (pose.headX + pose.headYaw * ParallaxTuning.YAW_TILT_BLEND) else 0f
        val effPitch = if (parallaxOn) (pose.headY + pose.headPitch * ParallaxTuning.PITCH_TILT_BLEND) else 0f

        val vpX = w * 0.5f + effYaw * 108.dp.toPx() * closeness
        val vpY = h * 0.44f + effPitch * 92.dp.toPx() * closeness

        // Leaning closer visibly widens the 3D tunnel opening (true window-box FOV expansion!)
        val zExpand = (1f + pz * 0.36f).coerceIn(0.76f, 1.38f)
        val innerW = w * 0.24f * zExpand
        val innerH = h * 0.18f * zExpand
        val innerL = vpX - innerW * 0.5f
        val innerT = vpY - innerH * 0.5f
        val innerR = innerL + innerW
        val innerB = innerT + innerH

        val strokeW = 0.9.dp.toPx()
        val subdivisions = 7

        // Radial wall, floor, and ceiling perspective lines (exact Ref 2 dense architectural mesh)
        for (i in 0..subdivisions) {
            val f = i.toFloat() / subdivisions
            val isCorner = i == 0 || i == subdivisions
            val rayAlpha = if (isCorner) lineColor.alpha * 1.15f else lineColor.alpha * 0.72f
            val rayW = if (isCorner) strokeW * 1.1f else strokeW * 0.85f
            val c = lineColor.copy(alpha = rayAlpha.coerceAtMost(0.45f))

            // Ceiling rays
            drawLine(c, Offset(w * f, 0f), Offset(innerL + innerW * f, innerT), strokeWidth = rayW)
            // Floor rays
            drawLine(c, Offset(w * f, h), Offset(innerL + innerW * f, innerB), strokeWidth = rayW)
            // Left & right wall rays (skip top/bottom corners already drawn)
            if (!isCorner) {
                drawLine(c, Offset(0f, h * f), Offset(innerL, innerT + innerH * f), strokeWidth = rayW)
                drawLine(c, Offset(w, h * f), Offset(innerR, innerT + innerH * f), strokeWidth = rayW)
            }
        }

        // Back vanishing chamber rectangle + soft inner void mask so center reads deep & infinite
        drawRect(
            color = bg,
            topLeft = Offset(innerL, innerT),
            size = Size(innerW, innerH),
        )
        drawRect(
            color = lineColor.copy(alpha = (lineColor.alpha * 1.25f).coerceAtMost(0.45f)),
            topLeft = Offset(innerL, innerT),
            size = Size(innerW, innerH),
            style = Stroke(width = strokeW),
        )

        // Continuous Z-axis depth rings driven smoothly by cameraZ (or scrollOffsetPx fallback)
        val zPhase = cameraZ?.invoke() ?: (scrollOffsetPx() / 240.dp.toPx())
        val ringCount = 10
        for (i in 0 until ringCount) {
            val raw = ((i.toFloat() / ringCount) + zPhase * 0.28f) % 1f
            val depth = if (raw < 0f) raw + 1f else raw
            // Exponential perspective foreshortening: rings crowd near vanishing box & accelerate forward
            val t = depth.pow(2.35f)
            val rx = innerL * (1f - t)
            val ry = innerT * (1f - t)
            val rw = innerW + (w - innerW) * t
            val rh = innerH + (h - innerH) * t
            val ringAlpha = (lineColor.alpha * (0.24f + 0.92f * t)).coerceIn(0f, if (isLight) 0.34f else 0.38f)
            drawRect(
                color = lineColor.copy(alpha = ringAlpha),
                topLeft = Offset(rx, ry),
                size = Size(rw, rh),
                style = Stroke(width = strokeW * (0.65f + 0.5f * t)),
            )
        }
    }
}

/**
 * **TRUE Ref 2 (`Over Sight / NULL SIGNAL`) Interactive 3D Corridor Gallery**:
 *
 * Instead of a flat list floating above a background, every artwork card is placed in **actual 3D
 * tunnel coordinates `(surfaceSlot, zPos)`** mounted directly along the **Right Wall (`rotY -50°`),
 * Left Wall (`rotY +50°`), Floor (`rotX +44°`), Ceiling (`rotX -44°`), and Center Foreground Hero**!
 *
 * - **Scroll DOWN (swipe finger up)** → `cameraZ` increases → items emerge from the deep vanishing
 *   point, glide smoothly forward along the walls/ceiling/floor into the luminous foreground, and
 *   sweep past the viewer.
 * - **Scroll UP (swipe finger down)** → `cameraZ` decreases → smoothly pulls backward out of the tunnel!
 * - **Right-Edge Minimal Vertical Tick Ruler + Active Label (`— TITLE`)** matches Ref 2 1:1.
 * - **Bottom-Left Giant Crisp Editorial Title** + single quiet index line (`04 / 24 · ARTIST`).
 */
@OptIn(ExperimentalGlideComposeApi::class)
@Composable
fun <T> Kinetic3dCorridorGallery(
    items: List<T>,
    titleOf: (T) -> String,
    subtitleOf: (T) -> String,
    imageOf: (T) -> String,
    isCircleOf: (T) -> Boolean = { false },
    onItemClick: (T) -> Unit,
    modifier: Modifier = Modifier,
    bottomInset: Dp = 154.dp,
    topInset: Dp = 64.dp,
    externalJumpIndex: Int? = null,
    onJumpConsumed: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val pose = LocalSpatialParallax.current
    val parallaxOn = KineticPref.parallax3d
    val maxIdx = (items.size - 1).coerceAtLeast(0).toFloat()
    var savedCamZ by rememberSaveable { mutableFloatStateOf(0f) }
    val cameraZ = remember { Animatable(savedCamZ.coerceIn(0f, maxIdx)) }

    androidx.compose.runtime.LaunchedEffect(cameraZ.value) {
        savedCamZ = cameraZ.value
    }

    androidx.compose.runtime.LaunchedEffect(externalJumpIndex, items.size) {
        if (externalJumpIndex != null && items.isNotEmpty()) {
            val target = externalJumpIndex.coerceIn(0, items.lastIndex).toFloat()
            cameraZ.animateTo(target, Kinetic.morphSpring())
            onJumpConsumed()
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(items.size) {
                if (items.isEmpty()) return@pointerInput
                val tracker = VelocityTracker()
                detectDragGestures(
                    onDragStart = { tracker.resetTracking() },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        tracker.addPosition(change.uptimeMillis, change.position)
                        scope.launch {
                            // Supports BOTH vertical dive (swipe up = dive deeper IN) AND horizontal swipe left/right!
                            val delta = if (abs(dragAmount.x) > abs(dragAmount.y) * 1.15f) {
                                -dragAmount.x / 210f
                            } else {
                                -dragAmount.y / 230f
                            }
                            val next = (cameraZ.value + delta).coerceIn(0f, maxIdx)
                            cameraZ.snapTo(next)
                        }
                    },
                    onDragEnd = {
                        val v = tracker.calculateVelocity()
                        scope.launch {
                            val dominant = if (abs(v.x) > abs(v.y) * 1.15f) -v.x / 1450f else -v.y / 1650f
                            val projected = (cameraZ.value + dominant).roundToInt().coerceIn(0, items.lastIndex).toFloat()
                            cameraZ.animateTo(projected, Kinetic.morphSpring())
                        }
                    },
                )
            },
    ) {
        val wPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val hPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val cam = cameraZ.value
        val activeIdx = cam.roundToInt().coerceIn(0, (items.size - 1).coerceAtLeast(0))

        // 1) True 3D perspective wireframe corridor synced 1:1 with cameraZ + Eye Tracker
        KineticCorridorBackground(
            scrollOffsetPx = { 0f },
            cameraZ = { cam },
        )

        // 2) Render visible tunnel items sorted BACK-TO-FRONT so nearer artworks cleanly overlap deeper ones
        val px = if (parallaxOn) pose.x else 0f
        val py = if (parallaxOn) pose.y else 0f
        val pz = if (parallaxOn) pose.z else 0f

        val visibleIndices = remember(items.size, (cam * 4f).roundToInt()) {
            val minI = (cam - 0.85f).toInt().coerceAtLeast(0)
            val maxI = (cam + 5.2f).toInt().coerceAtMost(items.lastIndex)
            if (items.isEmpty() || minI > maxI) emptyList()
            else (minI..maxI).sortedByDescending { it - cam }
        }

        val vpX = -px * 52f
        val vpY = -hPx * 0.06f - py * 44f

        visibleIndices.forEach { idx ->
            androidx.compose.runtime.key(idx) {
                val item = items[idx]
                val dz = (idx - cam) // 0 = foreground focal plane, >0 = deeper inside tunnel, <0 = passing viewer
                if (dz >= -0.78f && dz <= 5.3f) {

                    // Perspective projection factor: 1.0 at focal plane (dz=0), shrinks smoothly down to 0.20 at dz=5
                    val persp = 1.25f / (dz + 1.25f).coerceAtLeast(0.32f)
                    // Focus peaks at 1.0 when dz == 0, drops to 0.0 when far in tunnel or passing
                    val focus = (1f - (abs(dz) / 0.92f)).coerceIn(0f, 1f)
                    val wallBlend = (1f - focus * 0.82f).coerceIn(0f, 1f)

                    // Architectural wall slot placement (cycles cleanly: Center Hero -> Right Wall -> Left Wall -> Floor -> Ceiling)
                    val slot = idx % 5
                    val baseX: Float
                    val baseY: Float
                    val wallRotY: Float
                    val wallRotX: Float

                    when (slot) {
                        0 -> { // Center hero floating inside the corridor axis
                            baseX = 0f
                            baseY = -hPx * 0.04f
                            wallRotY = 0f
                            wallRotX = 0f
                        }
                        1 -> { // Mounted on Right Wall (tilted inward along right wireframe!)
                            baseX = wPx * 0.34f * wallBlend
                            baseY = -hPx * 0.03f
                            wallRotY = -52f * wallBlend
                            wallRotX = 0f
                        }
                        2 -> { // Mounted on Left Wall (tilted inward along left wireframe!)
                            baseX = -wPx * 0.34f * wallBlend
                            baseY = -hPx * 0.05f
                            wallRotY = 52f * wallBlend
                            wallRotX = 0f
                        }
                        3 -> { // Mounted on Floor (angled up from floor grid!)
                            baseX = wPx * 0.06f * wallBlend
                            baseY = hPx * 0.20f * wallBlend - hPx * 0.03f
                            wallRotY = -8f * wallBlend
                            wallRotX = 44f * wallBlend
                        }
                        else -> { // Mounted on Ceiling (angled down from ceiling grid!)
                            baseX = -wPx * 0.06f * wallBlend
                            baseY = -hPx * 0.24f * wallBlend - hPx * 0.03f
                            wallRotY = 8f * wallBlend
                            wallRotX = -42f * wallBlend
                        }
                    }

                    // Project toward vanishing point as item goes deeper into the corridor
                    val projX = vpX * (1f - persp) + baseX * persp + px * 26f * persp
                    val projY = vpY * (1f - persp) + baseY * persp + py * 20f * persp
                    val scale = (persp * (0.94f + 0.12f * focus) * (1f + pz * 0.18f)).coerceIn(0.16f, 1.95f)

                    // Atmospheric depth fade: deep items emerge softly from pitch black, passing items dissolve overhead
                    val depthAlpha = when {
                        dz < -0.15f -> (1f - ((-dz - 0.15f) / 0.58f)).coerceIn(0f, 1f)
                        dz > 2.8f -> (1f - ((dz - 2.8f) / 2.4f)).coerceIn(0.08f, 1f)
                        else -> (0.48f + 0.52f * persp).coerceIn(0.38f, 1f)
                    }

                    val isCircle = isCircleOf(item)
                    val cardShape = if (isCircle) CircleShape else RoundedCornerShape(8.dp)
                    val cardSize = 228.dp

                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(cardSize)
                            .offset { IntOffset(projX.roundToInt(), projY.roundToInt()) }
                            .graphicsLayer {
                                val closeness = if (parallaxOn) (1f / pose.eyeDistanceNorm.coerceIn(0.65f, 1.40f)) else 1f
                                val effYaw = if (parallaxOn) (pose.headX + pose.headYaw * ParallaxTuning.YAW_TILT_BLEND) else 0f
                                val effPitch = if (parallaxOn) (pose.headY + pose.headPitch * ParallaxTuning.PITCH_TILT_BLEND) else 0f
                                scaleX = scale
                                scaleY = scale
                                rotationY = wallRotY - effYaw * 12f * closeness
                                rotationX = wallRotX + effPitch * 9.5f * closeness
                                rotationZ = if (parallaxOn) (-pose.headRollDeg * 0.28f * focus).coerceIn(-7f, 7f) else 0f
                                alpha = depthAlpha
                                cameraDistance = (10.5f * pose.eyeDistanceNorm.coerceIn(0.65f, 1.40f)) * this.density
                                shadowElevation = (24f * focus).dp.toPx()
                                shape = cardShape
                                clip = true
                            }
                            .background(Kinetic.Surface)
                            .border(
                                width = if (focus > 0.65f) 1.dp else 0.7.dp,
                                color = if (Kinetic.isLight) Color.Black.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.16f + 0.18f * focus),
                                shape = cardShape,
                            )
                            .clickable(enabled = dz > -0.45f && dz < 2.2f) {
                                Haptics.click()
                                if (abs(dz) > 0.38f) {
                                    scope.launch { cameraZ.animateTo(idx.toFloat(), Kinetic.morphSpring()) }
                                } else {
                                    onItemClick(item)
                                }
                            },
                    ) {
                        GlideImage(
                            model = imageOf(item),
                            contentDescription = titleOf(item),
                            contentScale = ContentScale.Crop,
                            loading = placeholder(R.drawable.placeholder),
                            failure = placeholder(R.drawable.placeholder),
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }

        // 3) Subtle bottom gradient vignette strictly behind text for guaranteed crisp legibility
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(bottomInset + 130.dp)
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.55f to Kinetic.Bg.copy(alpha = 0.76f),
                        1f to Kinetic.Bg.copy(alpha = 0.96f),
                    ),
                ),
        )

        // 4) Ref 2 Right-Edge Vertical Architectural Tick Ruler + Active Label ("— TITLE")
        if (items.size > 1) {
            val activeTitle = titleOf(items[activeIdx])
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 10.dp, top = topInset, bottom = bottomInset),
            ) {
                Text(
                    text = "— ${activeTitle.uppercase()}",
                    color = Kinetic.Ink.copy(alpha = 0.72f),
                    fontFamily = Kinetic.Mono,
                    fontSize = 9.sp,
                    letterSpacing = 0.9.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(96.dp),
                )
                val lineCol = Kinetic.Hairline
                val inkCol = Kinetic.Ink
                val frac = (cam / maxIdx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                Canvas(
                    modifier = Modifier
                        .width(16.dp)
                        .height(170.dp)
                        .pointerInput(items.size) {
                            detectVerticalDragGestures { change, _ ->
                                change.consume()
                                val f = (change.position.y / size.height.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                                scope.launch { cameraZ.snapTo(f * maxIdx) }
                            }
                        }
                        .pointerInput(items.size) {
                            detectTapGestures { pos ->
                                val f = (pos.y / size.height.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                                scope.launch { cameraZ.animateTo((f * maxIdx).roundToInt().toFloat(), Kinetic.morphSpring()) }
                            }
                        },
                ) {
                    val ticks = 21
                    val step = size.height / (ticks - 1)
                    val activeTick = (frac * (ticks - 1)).roundToInt().coerceIn(0, ticks - 1)
                    for (t in 0 until ticks) {
                        val y = t * step
                        val isAct = t == activeTick
                        val isMaj = t % 5 == 0
                        val len = when {
                            isAct -> 14.dp.toPx()
                            isMaj -> 8.dp.toPx()
                            else -> 4.dp.toPx()
                        }
                        drawLine(
                            color = if (isAct) inkCol else if (isMaj) inkCol.copy(alpha = 0.45f) else lineCol,
                            start = Offset(size.width - len, y),
                            end = Offset(size.width, y),
                            strokeWidth = if (isAct) 1.8.dp.toPx() else 0.9.dp.toPx(),
                        )
                    }
                }
            }
        }

        // 5) Ref 2 Bottom-Left Giant Clean Editorial Title + Single Quiet Metadata Line
        if (items.isNotEmpty()) {
            val activeItem = items[activeIdx]
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(start = 22.dp, end = 22.dp, bottom = bottomInset + 10.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        Haptics.click()
                        onItemClick(activeItem)
                    },
            ) {
                Text(
                    text = "${String.format("%02d", activeIdx + 1)} / ${String.format("%02d", items.size)} · ${subtitleOf(activeItem).uppercase()}",
                    color = Kinetic.Muted,
                    fontFamily = Kinetic.Mono,
                    fontSize = 10.sp,
                    letterSpacing = 1.1.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = titleOf(activeItem),
                    color = Kinetic.Ink,
                    fontSize = 32.sp,
                    lineHeight = 35.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = (-1.0).sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

// ──────────────────────────────────────────────────────────────────────────
// 2. REF 3 ("DISC™ ARCHIVE") REALISTIC 3D POLYCARBONATE CD JEWEL CASE & WAVE
// ──────────────────────────────────────────────────────────────────────────

/**
 * **Authentic Clear Polycarbonate 3D CD Jewel Case** (Ref 3 — `DISC™ Archive`):
 * - Sharp architectural plastic case proportions (`5dp` corners).
 * - Ribbed clear-plastic left spine/hinge (`11%` width) with molded horizontal serrations + top/bottom hinge pins.
 * - Subtle translucent circular CD disc halo + inner metallic/plastic spindle rosette + 4 tray clasp tabs.
 * - Moving diagonal plastic specular reflection & fine hairline micro-scratches reacting to [lightShift] + Eye Tracker!
 */
@OptIn(ExperimentalGlideComposeApi::class)
@Composable
fun DiscJewelCase3d(
    imageUrl: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    lightShift: Float = 0f,
    showDiscSpindle: Boolean = true,
) {
    val pose = LocalSpatialParallax.current
    val parallaxOn = KineticPref.parallax3d
    val isLight = Kinetic.isLight
    val caseShape = RoundedCornerShape(5.dp)

    Box(
        modifier = modifier
            .clip(caseShape)
            .background(Color(0xFF0A0A0D))
            .drawWithContent {
                drawContent()
                val w = size.width
                val h = size.height
                if (w <= 8f || h <= 8f) return@drawWithContent

                val px = if (parallaxOn) pose.x else 0f
                val spineW = (w * 0.112f).coerceIn(10.dp.toPx(), 28.dp.toPx())
                val artLeft = spineW
                val artW = w - spineW

                // 1) Ribbed clear-plastic left hinge/spine tray (signature CD jewel case look!)
                drawRect(
                    brush = Brush.horizontalGradient(
                        0f to Color.Black.copy(alpha = 0.62f),
                        0.45f to Color.White.copy(alpha = 0.12f),
                        0.85f to Color.Black.copy(alpha = 0.55f),
                        1f to Color.White.copy(alpha = 0.22f),
                        startX = 0f,
                        endX = spineW,
                    ),
                    topLeft = Offset.Zero,
                    size = Size(spineW, h),
                )
                // Fine horizontal ribbed serrations molded into the left plastic spine
                val ribStep = 3.2.dp.toPx().coerceAtLeast(3f)
                var ry = ribStep
                while (ry < h - ribStep) {
                    drawLine(
                        color = Color.White.copy(alpha = 0.12f),
                        start = Offset(1.5.dp.toPx(), ry),
                        end = Offset(spineW - 2.dp.toPx(), ry),
                        strokeWidth = 0.7.dp.toPx(),
                    )
                    ry += ribStep
                }
                // Spine vertical hinge seam
                drawLine(
                    color = Color.White.copy(alpha = 0.30f),
                    start = Offset(spineW, 0f),
                    end = Offset(spineW, h),
                    strokeWidth = 1.dp.toPx(),
                )
                drawLine(
                    color = Color.Black.copy(alpha = 0.50f),
                    start = Offset(spineW + 1.dp.toPx(), 0f),
                    end = Offset(spineW + 1.dp.toPx(), h),
                    strokeWidth = 1.dp.toPx(),
                )

                // 2) Translucent CD disc contour + center plastic rosette hub inside the jewel case
                if (showDiscSpindle) {
                    val cx = artLeft + artW * 0.5f
                    val cy = h * 0.5f
                    val outerR = minOf(artW, h) * 0.455f
                    val innerHubR = outerR * 0.26f
                    val holeR = outerR * 0.115f

                    // Subtle polycarbonate disc edge glint
                    drawCircle(
                        color = Color.White.copy(alpha = 0.14f),
                        radius = outerR,
                        center = Offset(cx, cy),
                        style = Stroke(width = 0.9.dp.toPx()),
                    )
                    // Translucent inner polycarbonate hub ring
                    drawCircle(
                        color = Color.Black.copy(alpha = 0.30f),
                        radius = innerHubR,
                        center = Offset(cx, cy),
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.22f),
                        radius = innerHubR,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.dp.toPx()),
                    )
                    // 8 rosette tray teeth around center spindle
                    for (tooth in 0 until 8) {
                        val a = tooth * (PI / 4.0)
                        val r0 = holeR * 1.15f
                        val r1 = innerHubR * 0.88f
                        drawLine(
                            color = Color.White.copy(alpha = 0.28f),
                            start = Offset(cx + (cos(a) * r0).toFloat(), cy + (sin(a) * r0).toFloat()),
                            end = Offset(cx + (cos(a) * r1).toFloat(), cy + (sin(a) * r1).toFloat()),
                            strokeWidth = 1.1.dp.toPx(),
                        )
                    }
                    // Center spindle hole
                    drawCircle(
                        color = Color.Black.copy(alpha = 0.62f),
                        radius = holeR,
                        center = Offset(cx, cy),
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.30f),
                        radius = holeR,
                        center = Offset(cx, cy),
                        style = Stroke(width = 0.85.dp.toPx()),
                    )
                }

                // 3) 4 clear-plastic booklet clasp tabs (top & bottom edges of jewel cover)
                val tabW = (artW * 0.08f).coerceIn(6.dp.toPx(), 16.dp.toPx())
                val tabH = 3.dp.toPx()
                val tabCol = Color.White.copy(alpha = 0.24f)
                drawRect(tabCol, Offset(artLeft + artW * 0.18f, 2.dp.toPx()), Size(tabW, tabH))
                drawRect(tabCol, Offset(artLeft + artW * 0.74f, 2.dp.toPx()), Size(tabW, tabH))
                drawRect(tabCol, Offset(artLeft + artW * 0.18f, h - tabH - 2.dp.toPx()), Size(tabW, tabH))
                drawRect(tabCol, Offset(artLeft + artW * 0.74f, h - tabH - 2.dp.toPx()), Size(tabW, tabH))

                // 4) Diagonal moving polycarbonate glass reflection + delicate optical micro-glint
                val shift = (0.34f - px * 0.42f + lightShift * 0.35f) * w
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.18f),
                            Color.White.copy(alpha = 0.05f),
                            Color.Transparent,
                        ),
                        start = Offset(shift - w * 0.42f, 0f),
                        end = Offset(shift + w * 0.40f, h),
                    ),
                )
                // Crisp specular highlight diagonal streak (authentic polycarbonate scratch/glint)
                drawLine(
                    color = Color.White.copy(alpha = 0.11f),
                    start = Offset(artLeft + artW * 0.12f, h * 0.08f),
                    end = Offset(artLeft + artW * 0.88f, h * 0.42f),
                    strokeWidth = 0.65.dp.toPx(),
                )

                // 5) Crisp outer plastic casing bevel rim
                drawRoundRect(
                    color = if (isLight) Color.Black.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.28f),
                    cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                    style = Stroke(width = 1.2.dp.toPx()),
                )
            },
    ) {
        GlideImage(
            model = imageUrl,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            loading = placeholder(R.drawable.placeholder),
            failure = placeholder(R.drawable.placeholder),
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/**
 * **TRUE Ref 3 (`DISC™ Archive`) Full-Screen 3D CD Jewel Case Gallery (`Wave` & `Shelf`)**:
 * - **`Wave` mode**: Dramatic diagonal cascading 3D fan (`top-left → bottom-right`) of sharply
 *   angled clear-plastic CD jewel cases (`rotY ~ -42°`, `rotX ~ +14°`, `rotZ ~ -12°`) with smooth
 *   horizontal swipe + momentum fling!
 * - **`Shelf` mode**: Crisp upright 3D horizontal row of CD jewel cases.
 * - Includes Ref 3's curved bottom ruler arc, giant bottom-left clean white title, quiet monospace
 *   metadata (`10 / 16 · ARTIST`), and minimal circular monochrome `←` `→` arrows bottom-right!
 */
@Composable
fun <T> DiscArchiveStage(
    items: List<T>,
    titleOf: (T) -> String,
    subtitleOf: (T) -> String,
    imageOf: (T) -> String,
    mode: KineticCarouselMode,
    onItemClick: (T) -> Unit,
    modifier: Modifier = Modifier,
    bottomInset: Dp = 154.dp,
) {
    val scope = rememberCoroutineScope()
    val pose = LocalSpatialParallax.current
    val parallaxOn = KineticPref.parallax3d
    val maxIdx = (items.size - 1).coerceAtLeast(0).toFloat()
    var savedPos by rememberSaveable { mutableFloatStateOf(0f) }
    val pos = remember { Animatable(savedPos.coerceIn(0f, maxIdx)) }

    androidx.compose.runtime.LaunchedEffect(pos.value) {
        savedPos = pos.value
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Kinetic.Bg)
            .pointerInput(items.size) {
                if (items.isEmpty()) return@pointerInput
                val tracker = VelocityTracker()
                detectHorizontalDragGestures(
                    onDragStart = { tracker.resetTracking() },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        tracker.addPosition(change.uptimeMillis, change.position)
                        scope.launch {
                            val next = (pos.value - dragAmount / 170f).coerceIn(0f, maxIdx)
                            pos.snapTo(next)
                        }
                    },
                    onDragEnd = {
                        val vx = tracker.calculateVelocity().x
                        scope.launch {
                            val target = (pos.value - vx / 1400f).roundToInt().coerceIn(0, items.lastIndex).toFloat()
                            pos.animateTo(target, Kinetic.morphSpring())
                        }
                    },
                )
            },
    ) {
        val wPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val hPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val cur = pos.value
        val activeIdx = cur.roundToInt().coerceIn(0, (items.size - 1).coerceAtLeast(0))
        val px = if (parallaxOn) pose.x else 0f
        val py = if (parallaxOn) pose.y else 0f

        // Render visible CD jewel cases back-to-front so active front case pops cleanly on top
        val visible = remember(items.size, (cur * 4f).roundToInt()) {
            val minI = (cur - 5.2f).toInt().coerceAtLeast(0)
            val maxI = (cur + 5.2f).toInt().coerceAtMost(items.lastIndex)
            if (items.isEmpty() || minI > maxI) emptyList()
            else (minI..maxI).sortedByDescending { abs(it - cur) }
        }

        visible.forEach { idx ->
            androidx.compose.runtime.key(idx) {
                val item = items[idx]
                val rel = idx - cur // 0 = active center CD
                val focus = (1f - (abs(rel) / 1.35f)).coerceIn(0f, 1f)
                val isWave = mode == KineticCarouselMode.WAVE

                // Wave = exact Ref 3 diagonal cascading stack (top-left -> bottom-right); Shelf = clean upright row
                val dx = if (isWave) {
                    rel * (wPx * 0.21f) + px * 18f
                } else {
                    rel * (wPx * 0.56f) + px * 16f
                }
                val dy = if (isWave) {
                    rel * (hPx * 0.088f) - hPx * 0.07f - focus * 18f + py * 14f
                } else {
                    -hPx * 0.06f + abs(rel) * 14f + py * 14f
                }
                val rotY = if (isWave) {
                    -42f + focus * 14f + px * 12f
                } else {
                    (-rel * 22f).coerceIn(-46f, 46f) + px * 12f
                }
                val rotX = if (isWave) {
                    13f - focus * 5f - py * 10f
                } else {
                    -py * 10f
                }
                val rotZ = if (isWave) {
                    -11f + focus * 4f
                } else 0f

                val sc = if (isWave) {
                    (0.76f + 0.26f * focus - abs(rel) * 0.035f).coerceIn(0.46f, 1.04f)
                } else {
                    (0.84f + 0.18f * focus).coerceIn(0.62f, 1.02f)
                }
                val cardAlpha = (1f - (abs(rel) / 5.2f)).coerceIn(0.18f, 1f)

                DiscJewelCase3d(
                    imageUrl = imageOf(item),
                    contentDescription = titleOf(item),
                    lightShift = rel * 0.25f,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(width = 236.dp, height = 214.dp)
                        .offset { IntOffset(dx.roundToInt(), dy.roundToInt()) }
                        .graphicsLayer {
                            val closeness = if (parallaxOn) (1f / pose.eyeDistanceNorm.coerceIn(0.65f, 1.40f)) else 1f
                            val zZoom = if (parallaxOn) (1f + pose.z * 0.16f * focus).coerceIn(0.90f, 1.18f) else 1f
                            rotationY = rotY - (if (parallaxOn) pose.headYaw * 6f * closeness else 0f)
                            rotationX = rotX + (if (parallaxOn) pose.headPitch * 5f * closeness else 0f)
                            rotationZ = rotZ + if (parallaxOn) (-pose.headRollDeg * 0.28f * focus).coerceIn(-7f, 7f) else 0f
                            scaleX = sc * zZoom
                            scaleY = sc * zZoom
                            alpha = cardAlpha
                            cameraDistance = (10f * pose.eyeDistanceNorm.coerceIn(0.65f, 1.40f)) * this.density
                            shadowElevation = (16f * focus).dp.toPx()
                        }
                        .clickable {
                            Haptics.click()
                            if (abs(rel) > 0.35f) {
                                scope.launch { pos.animateTo(idx.toFloat(), Kinetic.morphSpring()) }
                            } else {
                                onItemClick(item)
                            }
                        },
                )
            }
        }

        // Curved thin bottom index ruler arc (Ref 3 signature minimalist scrubber!)
        if (items.size > 1) {
            val lineCol = Kinetic.Hairline
            val inkCol = Kinetic.Ink
            val frac = (cur / maxIdx.coerceAtLeast(1f)).coerceIn(0f, 1f)
            Canvas(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = bottomInset + 96.dp)
                    .height(28.dp),
            ) {
                val ticks = 29
                val activeTick = (frac * (ticks - 1)).roundToInt().coerceIn(0, ticks - 1)
                for (t in 0 until ticks) {
                    val u = t.toFloat() / (ticks - 1) // 0..1
                    val x = u * size.width
                    val curve = sin(u * PI).toFloat()
                    val baseY = size.height * (1f - curve * 0.55f)
                    val isAct = t == activeTick
                    val tickH = if (isAct) 12.dp.toPx() else if (t % 4 == 0) 7.dp.toPx() else 4.dp.toPx()
                    drawLine(
                        color = if (isAct) inkCol else lineCol,
                        start = Offset(x, baseY),
                        end = Offset(x, baseY - tickH),
                        strokeWidth = if (isAct) 1.6.dp.toPx() else 0.9.dp.toPx(),
                    )
                }
            }
        }

        // Bottom-left giant clean white title + Bottom-right circular ← → arrows (EXACT Ref 3!)
        if (items.isNotEmpty()) {
            val activeItem = items[activeIdx]
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = 22.dp, end = 22.dp, bottom = bottomInset + 12.dp),
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            Haptics.click()
                            onItemClick(activeItem)
                        },
                ) {
                    Text(
                        text = "${String.format("%02d", activeIdx + 1)} / ${String.format("%02d", items.size)} · ${subtitleOf(activeItem).uppercase()}",
                        color = Kinetic.Muted,
                        fontFamily = Kinetic.Mono,
                        fontSize = 10.sp,
                        letterSpacing = 1.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = titleOf(activeItem),
                        color = Kinetic.Ink,
                        fontSize = 27.sp,
                        lineHeight = 30.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = (-0.8).sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KineticIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Previous",
                        size = 40.dp,
                        onClick = {
                            val prev = (activeIdx - 1).coerceAtLeast(0).toFloat()
                            scope.launch { pos.animateTo(prev, Kinetic.morphSpring()) }
                        },
                    )
                    KineticIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = "Next",
                        size = 40.dp,
                        onClick = {
                            val next = (activeIdx + 1).coerceAtMost(items.lastIndex).toFloat()
                            scope.launch { pos.animateTo(next, Kinetic.morphSpring()) }
                        },
                    )
                }
            }
        }
    }
}

/**
 * Lightweight 3D Horizontal Carousel (used on Search results & Artist detail shelves).
 * Renders smooth GPU `rotationY` + depth scaling + live Eye Tracker without any heavy overhead.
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
            // ZERO-RECOMPOSITION 120FPS 3D CAROUSEL: layoutInfo & spatial pose are read strictly inside
            // graphicsLayer { ... } so horizontal scrolling triggers 0 item recompositions!
            Box(
                modifier = Modifier
                    .padding(vertical = if (mode == KineticCarouselMode.WAVE) 10.dp else 4.dp)
                    .graphicsLayer {
                        val info = rowState.layoutInfo
                        val itemInfo = info.visibleItemsInfo.firstOrNull { it.index == idx }
                        val vpW = info.viewportSize.width.toFloat().coerceAtLeast(1f)
                        val normX = if (itemInfo != null) {
                            val center = itemInfo.offset + itemInfo.size * 0.5f
                            ((center - vpW * 0.5f) / (vpW * 0.56f)).coerceIn(-1.25f, 1.25f)
                        } else 0f
                        val centerFocus = (1f - abs(normX).coerceIn(0f, 1f))

                        val isWave = mode == KineticCarouselMode.WAVE
                        val yWave = if (isWave) sin(normX * (PI * 0.5)).toFloat() * 9.dp.toPx() else 0f
                        val rotY = if (isWave) -normX * 24f else -normX * 13f
                        val rotZ = if (isWave) -normX * 3.2f else 0f
                        val baseSc = if (isWave) 0.91f + 0.10f * centerFocus else 0.95f + 0.05f * centerFocus

                        val active6 = parallaxOn && pose.active
                        val closeness = if (active6) (1f / pose.eyeDistanceNorm.coerceIn(0.65f, 1.40f)) else 1f
                        val effYaw = if (active6) (pose.headX + pose.headYaw * ParallaxTuning.YAW_TILT_BLEND) else 0f
                        val effPitch = if (active6) (pose.headY + pose.headPitch * ParallaxTuning.PITCH_TILT_BLEND) else 0f
                        val zZoom = if (active6) (1f + pose.z * 0.11f * centerFocus).coerceIn(0.92f, 1.14f) else 1f

                        translationY = yWave + if (active6) pose.y * 4.5.dp.toPx() * closeness else 0f
                        translationX = if (active6) pose.x * 6.5.dp.toPx() * closeness else 0f
                        rotationY = rotY - if (active6) effYaw * 9.5f * closeness else 0f
                        rotationX = if (active6) effPitch * 7.5f * closeness else 0f
                        rotationZ = rotZ + if (active6) (-pose.headRollDeg * 0.24f * centerFocus).coerceIn(-6f, 6f) else 0f
                        scaleX = baseSc * zZoom
                        scaleY = baseSc * zZoom
                        cameraDistance = (11.5f * pose.eyeDistanceNorm.coerceIn(0.65f, 1.40f)) * this.density
                    },
            ) {
                itemContent(idx, item, 1f)
            }
        }
    }
}

/**
 * Adds a subtle translucent polycarbonate sheen & crisp 1px rim for non-CD square artworks.
 */
@Composable
fun Modifier.kineticJewelSheen(
    cornerRadius: Dp = 8.dp,
    focus: Float = 1f,
): Modifier {
    val pose = LocalSpatialParallax.current
    val isLight = Kinetic.isLight
    return this.drawWithContent {
        drawContent()
        val w = size.width
        val h = size.height
        val cr = CornerRadius(cornerRadius.toPx(), cornerRadius.toPx())
        val shift = (0.35f - pose.x * 0.45f) * w
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.Transparent,
                    Color.White.copy(alpha = (0.10f + 0.08f * focus).coerceAtMost(0.20f)),
                    Color.Transparent,
                ),
                start = Offset(shift - w * 0.35f, 0f),
                end = Offset(shift + w * 0.45f, h),
            ),
            cornerRadius = cr,
        )
        drawRoundRect(
            color = if (isLight) Color.Black.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.16f),
            cornerRadius = cr,
            style = Stroke(width = 0.9.dp.toPx()),
        )
    }
}

/** Subtle Z-depth perspective modifier for secondary scrollable lists (Artist, Album, Settings). */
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
        val normY = if (itemInfo != null) {
            val center = itemInfo.offset + itemInfo.size * 0.5f
            ((center - vpH * 0.44f) / (vpH * 0.65f)).coerceIn(-1.15f, 1.15f)
        } else 0f

        val sc = (1f - abs(normY) * 0.042f).coerceIn(0.92f, 1f)
        val active6 = parallaxOn && pose.active
        val effYaw = if (active6) (pose.headX + pose.headYaw * ParallaxTuning.YAW_TILT_BLEND) else 0f
        val effPitch = if (active6) (pose.headY + pose.headPitch * ParallaxTuning.PITCH_TILT_BLEND) else 0f
        scaleX = sc
        scaleY = sc
        rotationX = -normY * 3.8f + if (active6) effPitch * 4.2f * tiltFactor else 0f
        rotationY = if (active6) -effYaw * 5.2f * tiltFactor else 0f
        rotationZ = if (active6) (-pose.headRollDeg * 0.12f * tiltFactor).coerceIn(-3.5f, 3.5f) else 0f
        cameraDistance = (12f * pose.eyeDistanceNorm.coerceIn(0.68f, 1.40f)) * this.density
    }
}

// ──────────────────────────────────────────────────────────────────────────
// 3. STRICT MONOCHROME EDITORIAL PRIMITIVES (ZERO NEON / ZERO AI SLOP)
// ──────────────────────────────────────────────────────────────────────────

@Composable
fun KineticCard(
    modifier: Modifier = Modifier,
    containerColor: Color = Kinetic.Surface,
    cornerRadius: Dp = 14.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && onClick != null) 0.97f else 1f,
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

/** Razor-thin AWSMD / DISC™ monochrome capsule pill (solid active, 1px hairline inactive). */
@Composable
fun KineticPill(
    text: String,
    selected: Boolean = false,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val bg by animateColorAsState(
        targetValue = if (selected) Kinetic.PillActiveBg else Color.Transparent,
        animationSpec = tween(180),
        label = "kineticPillBg",
    )
    val fg by animateColorAsState(
        targetValue = if (selected) Kinetic.PillActiveFg else Kinetic.Ink,
        animationSpec = tween(180),
        label = "kineticPillFg",
    )
    val shape = RoundedCornerShape(50)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = modifier
            .clip(shape)
            .background(bg)
            .border(Kinetic.BorderWidth, if (selected) Color.Transparent else Kinetic.StrongBorder, shape)
            .clickable {
                Haptics.click()
                onClick()
            }
            .padding(horizontal = 13.dp, vertical = 6.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(14.dp))
        }
        Text(
            text = text,
            color = fg,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            letterSpacing = 0.2.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Minimal dark/light monochrome circular icon button (Ref 3 style). */
@Composable
fun KineticIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 38.dp,
    containerColor: Color = Kinetic.SurfaceRaised,
    tint: Color = Kinetic.Ink,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(containerColor)
            .border(Kinetic.BorderWidth, Kinetic.Hairline, CircleShape)
            .clickable {
                Haptics.click()
                onClick()
            },
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(size * 0.46f))
    }
}

/** Clean editorial section title (NO sci-fi `"01 / ..."` clutter). */
@Composable
fun KineticSectionHeader(
    title: String,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp),
    ) {
        Text(
            text = title,
            color = Kinetic.Ink,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.3).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) trailing()
    }
}

/** Clean monochrome top bar for detail pages. */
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
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle.uppercase(),
                    color = Kinetic.Muted,
                    fontFamily = Kinetic.Mono,
                    fontSize = 9.sp,
                    letterSpacing = 1.1.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) trailing() else Spacer(Modifier.size(38.dp))
    }
}

/** Crisp monochrome pill toggle (zero neon green!). */
@Composable
fun KineticToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onLabel: String = "ON",
    offLabel: String = "OFF",
) {
    val bg by animateColorAsState(
        targetValue = if (checked) Kinetic.PillActiveBg else Color.Transparent,
        animationSpec = tween(180),
        label = "kineticToggleBg",
    )
    val fg by animateColorAsState(
        targetValue = if (checked) Kinetic.PillActiveFg else Kinetic.Muted,
        animationSpec = tween(180),
        label = "kineticToggleFg",
    )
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
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp,
        )
    }
}
