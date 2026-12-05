package com.piene.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.piene.app.model.PieneConfig
import com.piene.app.model.PieCenterMode
import com.piene.app.model.PieThemeId
import com.piene.app.model.SliceKind
import com.piene.app.model.SliderKind
import com.piene.app.overlay.PieCanvasIcons
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

enum class PiePreviewOrientation {
    RIGHT_EDGE,   // Like Slices screen (Screenshot 9)
    BOTTOM_EDGE   // Like Look screen (Screenshot 4)
}

@Composable
fun PienePiePreviewCard(
    config: PieneConfig,
    highlightedIndex: Int,
    orientation: PiePreviewOrientation = PiePreviewOrientation.RIGHT_EDGE,
    themeOverride: PieThemeId? = null,
    height: Dp = 230.dp,
    compact: Boolean = false,
    zoomToHighlighted: Boolean = false,
    onSliceTap: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val accent = MaterialTheme.colorScheme.primary
    val onAccent = MaterialTheme.colorScheme.onPrimary
    val surface = MaterialTheme.colorScheme.surfaceContainerHigh
    val onSurface = MaterialTheme.colorScheme.onSurface
    val cardBg = MaterialTheme.colorScheme.surfaceContainerLowest

    val activeTheme = themeOverride ?: config.look.activeTheme
    val cust = when (activeTheme) {
        PieThemeId.EXPRESSIVE -> config.look.expressive
        PieThemeId.SOLID -> config.look.solid
    }

    val tooltipLabel = if (compact || zoomToHighlighted) null else config.slices.getOrNull(highlightedIndex)?.label

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(if (compact) 16.dp else 24.dp))
            .background(cardBg)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(config.slices, orientation, onSliceTap) {
                    if (onSliceTap == null) return@pointerInput
                    detectTapGestures { offset ->
                        val slices = config.slices
                        if (slices.isEmpty()) return@detectTapGestures
                        val cx = if (orientation == PiePreviewOrientation.RIGHT_EDGE) size.width.toFloat() else size.width / 2f
                        val cy = if (orientation == PiePreviewOrientation.RIGHT_EDGE) size.height / 2f else size.height.toFloat()
                        val dx = offset.x - cx
                        val dy = offset.y - cy
                        val dist = hypot(dx, dy)
                        if (dist < 24f) return@detectTapGestures

                        val relDeg = if (orientation == PiePreviewOrientation.RIGHT_EDGE) {
                            Math.toDegrees(atan2(dy.toDouble(), (-dx).toDouble())).toFloat()
                        } else {
                            Math.toDegrees(atan2(dx.toDouble(), (-dy).toDouble())).toFloat()
                        }
                        val totalSpan = 172f
                        val startRel = -totalSpan / 2f
                        val idx = ((relDeg - startRel) / (totalSpan / slices.size)).toInt()
                        if (idx in slices.indices) onSliceTap(idx)
                    }
                }
        ) {
            val slices = config.slices
            val scaleFactor = if (compact) 1f else (config.look.pieSizeDp / 215f).coerceIn(0.80f, 1.12f)
            val baseOuter = when {
                zoomToHighlighted -> size.height * 0.68f
                compact -> minOf(size.height * 0.37f, size.width * 0.64f)
                orientation == PiePreviewOrientation.RIGHT_EDGE -> size.height * 0.35f * scaleFactor
                else -> size.height * 0.56f * scaleFactor
            }
            val innerR = baseOuter * (cust.holePercent / 100f).coerceIn(0.32f, 0.52f)
            val (cx, cy) = if (zoomToHighlighted && highlightedIndex in slices.indices) {
                val totalSpanZ = 172f
                val startRelZ = -totalSpanZ / 2f
                val stepZ = totalSpanZ / slices.size
                val relCenterZ = startRelZ + (highlightedIndex + 0.5f) * stepZ
                val centerAngleDeg = if (orientation == PiePreviewOrientation.RIGHT_EDGE) 180f - relCenterZ else 270f + relCenterZ
                val radZ = Math.toRadians(centerAngleDeg.toDouble())
                val midRZ = (innerR + baseOuter) * 0.5f
                (size.width * 0.68f - cos(radZ).toFloat() * midRZ) to (size.height * 0.50f - sin(radZ).toFloat() * midRZ)
            } else {
                (if (orientation == PiePreviewOrientation.RIGHT_EDGE) size.width else size.width / 2f) to
                    (if (orientation == PiePreviewOrientation.RIGHT_EDGE) size.height * 0.50f else size.height)
            }

            val sliceIdle = surface
            val isSolidMerged = activeTheme == PieThemeId.SOLID

            fun relToCanvasCenter(relDeg: Float): Float {
                return if (orientation == PiePreviewOrientation.RIGHT_EDGE) {
                    180f - relDeg
                } else {
                    270f + relDeg
                }
            }

            fun relToCanvasStart(relStart: Float, sweep: Float): Float {
                return if (orientation == PiePreviewOrientation.RIGHT_EDGE) {
                    180f - (relStart + sweep)
                } else {
                    270f + relStart
                }
            }

            if (slices.isNotEmpty()) {
                val totalSpan = 172f
                val gapDeg = if (isSolidMerged) 0f else 2.2f
                val sweep = ((totalSpan / slices.size) - gapDeg).coerceAtLeast(8f)
                val startRel = -totalSpan / 2f

                if (isSolidMerged) {
                    val solidPath = buildSectorComposePath(
                        cx = cx,
                        cy = cy,
                        innerR = innerR,
                        outerR = baseOuter,
                        startDeg = relToCanvasStart(startRel, totalSpan),
                        sweepDeg = totalSpan
                    )
                    drawPath(path = solidPath, color = sliceIdle)
                }

                slices.forEachIndexed { idx, slice ->
                    val relStart = startRel + idx * (sweep + gapDeg) + gapDeg / 2f
                    val relCenter = relStart + sweep / 2f
                    val isHighlighted = idx == highlightedIndex
                    val canvasStart = relToCanvasStart(relStart, sweep)
                    if (!isSolidMerged || isHighlighted) {
                        val path = buildSectorComposePath(
                            cx = cx,
                            cy = cy,
                            innerR = innerR,
                            outerR = if (isHighlighted) baseOuter + 3.dp.toPx() else baseOuter,
                            startDeg = canvasStart,
                            sweepDeg = sweep
                        )
                        drawPath(path = path, color = if (isHighlighted) accent else sliceIdle)
                    }

                    val effOuter = if (isHighlighted) baseOuter + 3.dp.toPx() else baseOuter
                    val denom = (effOuter * effOuter - innerR * innerR).coerceAtLeast(1f)
                    val midR = (2f / 3f) * (effOuter * effOuter * effOuter - innerR * innerR * innerR) / denom
                    val rad = Math.toRadians(relToCanvasCenter(relCenter).toDouble())
                    val ix = cx + cos(rad).toFloat() * midR
                    val iy = cy + sin(rad).toFloat() * midR
                    val tint = if (isHighlighted) onAccent.toArgb() else onSurface.toArgb()
                    val iconPx = when {
                        compact -> (baseOuter * 0.14f).coerceIn(7.dp.toPx(), 11.dp.toPx())
                        zoomToHighlighted -> (cust.iconSizeDp * 0.82f).dp.toPx()
                        else -> (cust.iconSizeDp * 0.46f).dp.toPx()
                    }
                    val ringIconKey = if (slice.kind == SliceKind.RING) {
                        config.rings.firstOrNull { it.id == slice.ringId }?.iconKey
                    } else null
                    PieCanvasIcons.drawSliceIcon(
                        context = context,
                        canvas = drawContext.canvas.nativeCanvas,
                        slice = slice,
                        cx = ix,
                        cy = iy,
                        sizePx = iconPx,
                        tintColor = tint,
                        ringIconKey = ringIconKey
                    )

                    if (slice.kind == SliceKind.RING) {
                        val indR = baseOuter - 8.dp.toPx()
                        val indRad = Math.toRadians(relToCanvasCenter(relCenter + sweep * 0.28f).toDouble())
                        val bx = cx + cos(indRad).toFloat() * indR
                        val by = cy + sin(indRad).toFloat() * indR
                        drawCircle(
                            color = (if (isHighlighted) onAccent else onSurface).copy(alpha = 0.7f),
                            radius = 1.8.dp.toPx(),
                            center = Offset(bx, by)
                        )
                    }
                }
            }

            // Optional Outer Ring preview (buttons around the slices, a reach past them!)
            val activeOuterRing = if (config.outerRingEnabled) {
                config.rings.firstOrNull { it.id == config.outerRingId }
                    ?: config.rings.firstOrNull()
            } else null
            val hasOuterRing = activeOuterRing != null && activeOuterRing.items.isNotEmpty()
            var nextBandStartR = baseOuter

            if (hasOuterRing && activeOuterRing != null) {
                val orItems = activeOuterRing.items
                val orInner = baseOuter + (if (compact) 4.dp.toPx() else 7.dp.toPx())
                val orOuter = orInner + (if (compact) 16.dp.toPx() else 28.dp.toPx())
                val orTotalSpan = 172f
                val orGap = 2.0f
                val orSweep = ((orTotalSpan / orItems.size) - orGap).coerceAtLeast(8f)
                val orStartRel = -orTotalSpan / 2f
                val orIconPx = if (compact) 7.dp.toPx() else 11.dp.toPx()
                val orMidR = (orInner + orOuter) * 0.5f

                orItems.forEachIndexed { idx, item ->
                    val relStart = orStartRel + idx * (orSweep + orGap) + orGap / 2f
                    val relCenter = relStart + orSweep / 2f
                    val path = buildSectorComposePath(
                        cx = cx,
                        cy = cy,
                        innerR = orInner,
                        outerR = orOuter,
                        startDeg = relToCanvasStart(relStart, orSweep),
                        sweepDeg = orSweep
                    )
                    drawPath(path = path, color = sliceIdle)

                    val rad = Math.toRadians(relToCanvasCenter(relCenter).toDouble())
                    PieCanvasIcons.drawSliceIcon(
                        context = context,
                        canvas = drawContext.canvas.nativeCanvas,
                        slice = item,
                        cx = cx + cos(rad).toFloat() * orMidR,
                        cy = cy + sin(rad).toFloat() * orMidR,
                        sizePx = orIconPx,
                        tintColor = onSurface.toArgb()
                    )
                }
                nextBandStartR = orOuter
            }

            // Outer curved sliders preview
            val hasSliders = config.topSlider != SliderKind.OFF || config.bottomSlider != SliderKind.OFF
            if (hasSliders) {
                val strokeW = if (compact) 8.dp.toPx() else 13.dp.toPx()
                val sliderR = nextBandStartR + (if (compact) 9.dp.toPx() else 14.dp.toPx())
                val sliderIconPx = if (compact) 5.5.dp.toPx() else 8.dp.toPx()
                val topLeft = Offset(cx - sliderR, cy - sliderR)
                val arcSize = Size(sliderR * 2f, sliderR * 2f)

                if (config.topSlider != SliderKind.OFF) {
                    val fillStart = relToCanvasCenter(-10f)
                    val fillSweep = if (orientation == PiePreviewOrientation.RIGHT_EDGE) 42f else -42f
                    val trackStart = relToCanvasCenter(-62f)
                    val trackSweep = if (orientation == PiePreviewOrientation.RIGHT_EDGE) 16f else -16f
                    drawArc(
                        color = accent,
                        startAngle = fillStart,
                        sweepAngle = fillSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = sliceIdle,
                        startAngle = trackStart,
                        sweepAngle = trackSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )
                    val iconRad = Math.toRadians(relToCanvasCenter(-10f).toDouble())
                    PieCanvasIcons.drawSliderIcon(
                        canvas = drawContext.canvas.nativeCanvas,
                        kind = config.topSlider,
                        cx = cx + cos(iconRad).toFloat() * sliderR,
                        cy = cy + sin(iconRad).toFloat() * sliderR,
                        sizePx = sliderIconPx,
                        tintColor = onAccent.toArgb()
                    )
                }

                if (config.bottomSlider != SliderKind.OFF) {
                    val fillStart = relToCanvasCenter(78f)
                    val fillSweep = if (orientation == PiePreviewOrientation.RIGHT_EDGE) 28f else -28f
                    val trackStart = relToCanvasCenter(38f)
                    val trackSweep = if (orientation == PiePreviewOrientation.RIGHT_EDGE) 28f else -28f
                    drawArc(
                        color = accent,
                        startAngle = fillStart,
                        sweepAngle = fillSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = sliceIdle,
                        startAngle = trackStart,
                        sweepAngle = trackSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )
                    val iconRad = Math.toRadians(relToCanvasCenter(78f).toDouble())
                    PieCanvasIcons.drawSliderIcon(
                        canvas = drawContext.canvas.nativeCanvas,
                        kind = config.bottomSlider,
                        cx = cx + cos(iconRad).toFloat() * sliderR,
                        cy = cy + sin(iconRad).toFloat() * sliderR,
                        sizePx = sliderIconPx,
                        tintColor = onAccent.toArgb()
                    )
                }
            }

            // Center hub
            val hubR = (innerR - (if (compact) 2.5.dp.toPx() else 4.dp.toPx())).coerceAtLeast(12.dp.toPx())
            drawCircle(color = sliceIdle, radius = hubR, center = Offset(cx, cy))
            if (config.look.centerMode != PieCenterMode.EMPTY) {
                val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    color = onSurface.toArgb()
                    textAlign = android.graphics.Paint.Align.CENTER
                    isFakeBoldText = true
                    textSize = if (compact) (hubR * 0.42f).coerceIn(7.dp.toPx(), 10.dp.toPx()) else 11.dp.toPx()
                }
                val tx = if (orientation == PiePreviewOrientation.RIGHT_EDGE) cx - hubR * 0.50f else cx
                val ty = if (orientation == PiePreviewOrientation.RIGHT_EDGE) cy + (paint.textSize * 0.35f) else cy - hubR * 0.34f
                val mainTxt = when (config.look.centerMode) {
                    PieCenterMode.CLOCK -> "12:25"
                    PieCenterMode.DATE_BATTERY -> "87%"
                    PieCenterMode.DATE -> "Tue 2"
                    PieCenterMode.EMPTY -> ""
                }
                drawContext.canvas.nativeCanvas.drawText(mainTxt, tx, ty, paint)
            }
        }

        // Floating pill label at top of preview card (matching Screenshots 4 & 9!)
        if (!tooltipLabel.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .align(
                        if (orientation == PiePreviewOrientation.RIGHT_EDGE) Alignment.TopEnd
                        else Alignment.TopCenter
                    )
                    .padding(
                        top = 14.dp,
                        end = if (orientation == PiePreviewOrientation.RIGHT_EDGE) 44.dp else 0.dp
                    )
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xFFFDF6F3))
                    .padding(horizontal = 14.dp, vertical = 5.dp)
            ) {
                Text(
                    text = tooltipLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1E1310)
                )
            }
        }
    }
}

private fun buildSectorComposePath(
    cx: Float,
    cy: Float,
    innerR: Float,
    outerR: Float,
    startDeg: Float,
    sweepDeg: Float
): Path {
    val path = Path()
    val radialThickness = (outerR - innerR).coerceAtLeast(4f)
    val innerArcLen = (innerR * Math.toRadians(sweepDeg.toDouble())).toFloat().coerceAtLeast(4f)
    val cr = 18f.coerceIn(2f, minOf(radialThickness * 0.34f, innerArcLen * 0.32f).coerceAtLeast(2f))
    val outerAngOff = Math.toDegrees((cr / outerR.coerceAtLeast(1f)).toDouble()).toFloat().coerceAtMost(sweepDeg * 0.30f)
    val innerAngOff = Math.toDegrees((cr / innerR.coerceAtLeast(1f)).toDouble()).toFloat().coerceAtMost(sweepDeg * 0.30f)
    val a0 = startDeg
    val a1 = startDeg + sweepDeg
    val outerRect = Rect(cx - outerR, cy - outerR, cx + outerR, cy + outerR)
    val innerRect = Rect(cx - innerR, cy - innerR, cx + innerR, cy + innerR)

    fun pt(r: Float, deg: Float): Pair<Float, Float> {
        val rad = Math.toRadians(deg.toDouble())
        return (cx + cos(rad).toFloat() * r) to (cy + sin(rad).toFloat() * r)
    }

    val (sx, sy) = pt(innerR + cr, a0)
    val (o0Bx, o0By) = pt(outerR - cr, a0)
    val (o0Cx, o0Cy) = pt(outerR, a0)
    val (o0Ax, o0Ay) = pt(outerR, a0 + outerAngOff)
    val (o1Cx, o1Cy) = pt(outerR, a1)
    val (o1Ax, o1Ay) = pt(outerR - cr, a1)
    val (i1Bx, i1By) = pt(innerR + cr, a1)
    val (i1Cx, i1Cy) = pt(innerR, a1)
    val (i1Ax, i1Ay) = pt(innerR, a1 - innerAngOff)
    val (i0Cx, i0Cy) = pt(innerR, a0)

    path.moveTo(sx, sy)
    path.lineTo(o0Bx, o0By)
    path.quadraticTo(o0Cx, o0Cy, o0Ax, o0Ay)
    path.arcTo(outerRect, a0 + outerAngOff, (sweepDeg - 2f * outerAngOff).coerceAtLeast(0.5f), false)
    path.quadraticTo(o1Cx, o1Cy, o1Ax, o1Ay)
    path.lineTo(i1Bx, i1By)
    path.quadraticTo(i1Cx, i1Cy, i1Ax, i1Ay)
    path.arcTo(innerRect, a1 - innerAngOff, -(sweepDeg - 2f * innerAngOff).coerceAtLeast(0.5f), false)
    path.quadraticTo(i0Cx, i0Cy, sx, sy)
    path.close()
    return path
}
