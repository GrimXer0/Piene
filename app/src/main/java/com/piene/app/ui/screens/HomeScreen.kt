package com.piene.app.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.piene.app.model.PieneConfig
import com.piene.app.model.SliceKind
import com.piene.app.overlay.PieCanvasIcons
import com.piene.app.ui.components.MainTab
import com.piene.app.ui.components.PieneIconBadge
import com.piene.app.ui.components.PieneIcons
import com.piene.app.ui.components.PieneScreenHeader
import com.piene.app.ui.components.PieneSwitch
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun HomeScreen(
    config: PieneConfig,
    hasOverlayPermission: Boolean,
    hasAccessibilityPermission: Boolean,
    sheveryReady: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onOpenReliability: () -> Unit,
    onOpenPractice: () -> Unit,
    onNavigateTab: (MainTab) -> Unit,
    onOpenSliders: () -> Unit,
    onOpenRings: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            PieneScreenHeader(
                title = "Piene",
                subtitle = "Your controls, under your thumb"
            )
        }

        // Master On/Off Hero Card (powered directly by Accessibility overlay — no Display over other apps needed!)
        item {
            val isOn = config.enabled && !config.paused && hasAccessibilityPermission
            val edgeText = when {
                config.handle.leftEdgeEnabled && config.handle.rightEdgeEnabled -> "Swipe in from the left or right edge"
                config.handle.leftEdgeEnabled -> "Swipe in from the left edge"
                config.handle.rightEdgeEnabled -> "Swipe in from the right edge"
                else -> "Enable an edge in Handle"
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        if (isOn) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                    .clickable {
                        if (!hasAccessibilityPermission) {
                            onRequestOverlayPermission()
                        } else {
                            onToggleEnabled(!isOn)
                        }
                    }
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            !hasAccessibilityPermission -> "Enable Accessibility service"
                            config.paused -> "Piene is paused"
                            config.enabled -> "Piene is on"
                            else -> "Piene is off"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        color = if (isOn) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = when {
                            !hasAccessibilityPermission -> "Tap to turn on Piene in Accessibility settings"
                            config.paused -> "The handles are hidden"
                            else -> edgeText
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isOn) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f)
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(12.dp))
                PieneSwitch(
                    checked = isOn,
                    onCheckedChange = { checked ->
                        if (!hasAccessibilityPermission) onRequestOverlayPermission()
                        else onToggleEnabled(checked)
                    }
                )
            }
        }

        // Expressive Animated Pie + Sub-Ring Practice Hero Card (matching Sensu's exact look!)
        item {
            PracticeShowcaseCard(
                config = config,
                onOpenPractice = onOpenPractice
            )
        }

        // 2x2 Quick Cards Grid (Slices, Rings, Sliders, Handle)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HomeGridCard(
                        icon = PieneIcons.Donut,
                        title = "Slices",
                        subtitle = "${config.slices.size} in the pie",
                        onClick = { onNavigateTab(MainTab.SLICES) },
                        modifier = Modifier.weight(1f)
                    )
                    HomeGridCard(
                        icon = PieneIcons.Rings,
                        title = "Rings",
                        subtitle = "${config.ringCountInPie()} in the pie",
                        onClick = onOpenRings,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HomeGridCard(
                        icon = PieneIcons.Sliders,
                        title = "Sliders",
                        subtitle = config.sliderSummary(),
                        onClick = onOpenSliders,
                        modifier = Modifier.weight(1f)
                    )
                    HomeGridCard(
                        icon = PieneIcons.Swipe,
                        title = "Handle",
                        subtitle = config.handleEdgeSummary(),
                        onClick = { onNavigateTab(MainTab.HANDLE) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun PracticeShowcaseCard(
    config: PieneConfig,
    onOpenPractice: () -> Unit
) {
    val context = LocalContext.current
    val accent = MaterialTheme.colorScheme.primary
    val onAccent = MaterialTheme.colorScheme.onPrimary
    val surface = Color(0xFF3A2C26)
    val onSurface = Color(0xFFDCCAC3)

    // Pick a ring slice (or fallback to first ring) to showcase a live expanding fan just like Sensu!
    val ringSlice = config.slices.firstOrNull { it.kind == SliceKind.RING }
    val ring = config.rings.firstOrNull { it.id == ringSlice?.ringId } ?: config.rings.firstOrNull()
    val fanItems = ring?.items?.take(5).orEmpty().ifEmpty { config.slices.take(5) }

    val infinite = rememberInfiniteTransition(label = "practiceShowcase")
    val animStep by infinite.animateFloat(
        initialValue = 0f,
        targetValue = fanItems.size.coerceAtLeast(1).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "activeFanIdx"
    )
    val activeFanIdx = animStep.toInt().coerceIn(0, (fanItems.size - 1).coerceAtLeast(0))
    val activeLabel = fanItems.getOrNull(activeFanIdx)?.label ?: "Practice"

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(295.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .clickable(onClick = onOpenPractice)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val anchorX = size.width - 14.dp.toPx()
            val anchorY = size.height * 0.43f

            // 1. Highlighted inner Apps wedge (peach, angled outward just like Sensu!)
            val wedgeInnerR = 14.dp.toPx()
            val wedgeOuterR = 72.dp.toPx()
            val wedgePath = buildRoundedShowcaseSector(
                cx = anchorX,
                cy = anchorY,
                innerR = wedgeInnerR,
                outerR = wedgeOuterR,
                startDeg = 148f,
                sweepDeg = 46f
            )
            drawPath(wedgePath, color = accent)

            val wDenom = (wedgeOuterR * wedgeOuterR - wedgeInnerR * wedgeInnerR).coerceAtLeast(1f)
            val wMidR = (2f / 3f) * (wedgeOuterR * wedgeOuterR * wedgeOuterR - wedgeInnerR * wedgeInnerR * wedgeInnerR) / wDenom
            val wRad = Math.toRadians(171.0)
            val wIx = anchorX + cos(wRad).toFloat() * wMidR
            val wIy = anchorY + sin(wRad).toFloat() * wMidR
            if (ringSlice != null) {
                PieCanvasIcons.drawSliceIcon(
                    context = context,
                    canvas = drawContext.canvas.nativeCanvas,
                    slice = ringSlice,
                    cx = wIx,
                    cy = wIy,
                    sizePx = 19.dp.toPx(),
                    tintColor = onAccent.toArgb()
                )
            }

            // 2. Curved outer fan of 5 rounded tiles around the wedge (selected tile expands on top!)
            if (fanItems.isNotEmpty()) {
                val fanInnerR = 79.dp.toPx()
                val fanOuterR = 122.dp.toPx()
                val totalSpan = 106f
                val gapDeg = 2.4f
                val stepSweep = ((totalSpan / fanItems.size) - gapDeg).coerceAtLeast(12f)
                val startCanvas = 126f

                // Draw non-active tiles first, then active tile expanded on top!
                val drawOrder = fanItems.indices.sortedBy { if (it == activeFanIdx) 1 else 0 }
                drawOrder.forEach { idx ->
                    val item = fanItems[idx]
                    val isActive = idx == activeFanIdx
                    val baseStart = startCanvas + idx * (stepSweep + gapDeg)
                    val sDeg = if (isActive) baseStart - 2.2f else baseStart
                    val sw = if (isActive) stepSweep + 4.4f else stepSweep
                    val cDeg = baseStart + stepSweep / 2f
                    val effInner = if (isActive) fanInnerR - 3.dp.toPx() else fanInnerR
                    val effOuter = if (isActive) fanOuterR + 8.dp.toPx() else fanOuterR
                    val path = buildRoundedShowcaseSector(
                        cx = anchorX,
                        cy = anchorY,
                        innerR = effInner,
                        outerR = effOuter,
                        startDeg = sDeg,
                        sweepDeg = sw
                    )
                    drawPath(path, color = if (isActive) accent else surface)

                    val denom = (effOuter * effOuter - effInner * effInner).coerceAtLeast(1f)
                    val midR = (2f / 3f) * (effOuter * effOuter * effOuter - effInner * effInner * effInner) / denom
                    val rad = Math.toRadians(cDeg.toDouble())
                    val ix = anchorX + cos(rad).toFloat() * midR
                    val iy = anchorY + sin(rad).toFloat() * midR
                    PieCanvasIcons.drawSliceIcon(
                        context = context,
                        canvas = drawContext.canvas.nativeCanvas,
                        slice = item,
                        cx = ix,
                        cy = iy,
                        sizePx = (if (isActive) 28.dp else 23.dp).toPx(),
                        tintColor = if (isActive) onAccent.toArgb() else onSurface.toArgb()
                    )
                }
            }
        }

        // Crisp white floating label pill above the fan (matching Sensu's "Maps" pill!)
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 34.dp, end = 34.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(Color(0xFFFDF6F3))
                .padding(horizontal = 14.dp, vertical = 5.dp)
        ) {
            Text(
                text = activeLabel,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1E1310)
            )
        }

        Button(
            onClick = onOpenPractice,
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(16.dp)
                .height(54.dp)
        ) {
            Icon(
                imageVector = PieneIcons.Play,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Practice",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

private fun buildRoundedShowcaseSector(
    cx: Float,
    cy: Float,
    innerR: Float,
    outerR: Float,
    startDeg: Float,
    sweepDeg: Float,
    cornerRadius: Float = 16f
): Path {
    val path = Path()
    val radialThickness = (outerR - innerR).coerceAtLeast(4f)
    val innerArcLen = (innerR * Math.toRadians(sweepDeg.toDouble())).toFloat().coerceAtLeast(4f)
    val cr = cornerRadius.coerceIn(2f, minOf(radialThickness * 0.34f, innerArcLen * 0.32f).coerceAtLeast(2f))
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

@Composable
private fun HomeGridCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .height(132.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        PieneIconBadge(icon = icon, size = 40.dp)
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2
            )
        }
    }
}
