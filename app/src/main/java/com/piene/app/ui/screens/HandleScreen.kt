package com.piene.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.piene.app.model.HandleColorMode
import com.piene.app.model.HandleConfig
import com.piene.app.model.HandleShape
import com.piene.app.model.PieneConfig
import com.piene.app.ui.components.PieneColorPickerDialog
import com.piene.app.ui.components.PieneExpressiveSlider
import com.piene.app.ui.components.PieneIconBadge
import com.piene.app.ui.components.PieneIcons
import com.piene.app.ui.components.PieneScreenHeader
import com.piene.app.ui.components.PieneSectionLabel
import com.piene.app.ui.components.PieneSegmentedPills
import com.piene.app.ui.components.PieneOption
import com.piene.app.ui.components.PienePillLayout
import com.piene.app.ui.components.PieneSwitch
import com.piene.app.ui.components.PieneSwitchCardRow
import com.piene.app.ui.components.pieneBounceClickable
import kotlin.math.roundToInt

@Composable
fun HandleScreen(
    config: PieneConfig,
    onUpdateHandle: ((HandleConfig) -> HandleConfig) -> Unit
) {
    val h = config.handle
    var editingRightSide by remember { mutableStateOf(false) }
    var showColorPicker by remember { mutableStateOf(false) }

    val activeLen = if (!h.sameOnBothSides && editingRightSide) h.rightLengthDp else h.lengthDp
    val activeThick = if (!h.sameOnBothSides && editingRightSide) h.rightThicknessDp else h.thicknessDp
    val activeHeight = if (!h.sameOnBothSides && editingRightSide) h.rightHeightPercent else h.heightPercent

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            PieneScreenHeader(
                title = "Handle",
                subtitle = "Changes show up on this phone's edge right away"
            )
        }

        // Where to swipe from (matching Screenshot 3)
        item {
            PieneSectionLabel(text = "Where to swipe from")
        }

        item {
            PieneSwitchCardRow(
                icon = PieneIcons.Smartphone,
                title = "Left edge",
                subtitle = "Swipe in from the left side",
                checked = h.leftEdgeEnabled,
                onCheckedChange = { checked -> onUpdateHandle { it.copy(leftEdgeEnabled = checked) } }
            )
        }

        item {
            PieneSwitchCardRow(
                icon = PieneIcons.Smartphone,
                title = "Right edge",
                subtitle = "Swipe in from the right side",
                checked = h.rightEdgeEnabled,
                onCheckedChange = { checked -> onUpdateHandle { it.copy(rightEdgeEnabled = checked) } }
            )
        }

        // Size and position (matching Screenshot 3)
        item {
            PieneSectionLabel(text = "Size and position")
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PieneIconBadge(icon = PieneIcons.Smartphone)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("Side handles", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "$activeLen dp long · $activeThick dp thick",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (!h.sameOnBothSides) {
            item {
                PieneSegmentedPills(
                    options = listOf(
                        PieneOption(false, PieneIcons.ArrowBack, "Left side", "Left handle control"),
                        PieneOption(true, PieneIcons.ArrowForward, "Right side", "Right handle control")
                    ),
                    selected = editingRightSide,
                    onSelect = { editingRightSide = it }
                )
            }
        }

        item {
            PieneExpressiveSlider(
                title = "Length",
                valueLabel = "$activeLen dp",
                value = activeLen.coerceAtMost(184).toFloat(),
                valueRange = 40f..184f,
                onValueChange = { v ->
                    val iv = v.roundToInt()
                    onUpdateHandle {
                        if (it.sameOnBothSides) it.copy(lengthDp = iv, rightLengthDp = iv)
                        else if (editingRightSide) it.copy(rightLengthDp = iv)
                        else it.copy(lengthDp = iv)
                    }
                }
            )
        }

        item {
            PieneExpressiveSlider(
                title = "Thickness",
                valueLabel = "$activeThick dp",
                value = activeThick.toFloat(),
                valueRange = 3f..18f,
                onValueChange = { v ->
                    val iv = v.roundToInt()
                    onUpdateHandle {
                        if (it.sameOnBothSides) it.copy(thicknessDp = iv, rightThicknessDp = iv)
                        else if (editingRightSide) it.copy(rightThicknessDp = iv)
                        else it.copy(thicknessDp = iv)
                    }
                }
            )
        }

        item {
            PieneExpressiveSlider(
                title = "Height on screen",
                valueLabel = "$activeHeight%",
                value = activeHeight.toFloat(),
                valueRange = 12f..88f,
                onValueChange = { v ->
                    val iv = v.roundToInt()
                    onUpdateHandle {
                        if (it.sameOnBothSides) it.copy(heightPercent = iv, rightHeightPercent = iv)
                        else if (editingRightSide) it.copy(rightHeightPercent = iv)
                        else it.copy(heightPercent = iv)
                    }
                }
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .clickable {
                        onUpdateHandle {
                            val nextSame = !it.sameOnBothSides
                            if (nextSame) it.copy(
                                sameOnBothSides = true,
                                rightLengthDp = it.lengthDp,
                                rightThicknessDp = it.thicknessDp,
                                rightHeightPercent = it.heightPercent
                            ) else it.copy(sameOnBothSides = false)
                        }
                    }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Same on both sides", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Left and right always match",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                PieneSwitch(
                    checked = h.sameOnBothSides,
                    onCheckedChange = { checked ->
                        onUpdateHandle {
                            if (checked) it.copy(
                                sameOnBothSides = true,
                                rightLengthDp = it.lengthDp,
                                rightThicknessDp = it.thicknessDp,
                                rightHeightPercent = it.heightPercent
                            ) else it.copy(sameOnBothSides = false)
                        }
                    }
                )
            }
        }

        // Look: 8 Handle Shapes Grid (Pill, Thread, Glow, Beads, Drop, Moon, Tab, Aurora — all unlocked!)
        item {
            PieneSectionLabel(text = "Look")
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Shape", style = MaterialTheme.typography.titleMedium)
                    Text(
                        h.shape.label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                val rows = HandleShape.entries.chunked(4)
                rows.forEach { rowShapes ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowShapes.forEach { shape ->
                            val selected = h.shape == shape
                            HandleShapeTile(
                                shape = shape,
                                selected = selected,
                                onClick = { onUpdateHandle { it.copy(shape = shape) } },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // Color selector (Theme / Accent / Contrast + icon-only '+' custom color picker trigger)
        item {
            val isCustomColor = h.colorMode == HandleColorMode.CUSTOM
            val customColor = Color(h.customColorArgb)
            val wellColor = lerp(MaterialTheme.colorScheme.surfaceContainer, Color.Black, 0.10f)
            val plusBg by animateColorAsState(
                targetValue = if (isCustomColor) customColor else wellColor,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "customColorPlusBg"
            )
            val plusTint = if (isCustomColor) {
                if (customColor.luminance() > 0.45f) Color(0xFF1A1412) else Color.White
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Color", style = MaterialTheme.typography.titleMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PieneSegmentedPills(
                        options = listOf(
                            PieneOption(HandleColorMode.THEME, PieneIcons.Palette, "Theme", "Follows the app theme"),
                            PieneOption(HandleColorMode.ACCENT, PieneIcons.Sparkles, "Accent", "A standard accent color"),
                            PieneOption(HandleColorMode.CONTRAST, PieneIcons.Layers, "Contrast", "Always reads well")
                        ),
                        selected = h.colorMode.takeIf { it != HandleColorMode.CUSTOM },
                        onSelect = { mode -> onUpdateHandle { it.copy(colorMode = mode) } },
                        layout = PienePillLayout.HORIZONTAL,
                        modifier = Modifier.weight(1f)
                    )

                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .pieneBounceClickable(pressedScale = 0.94f) { showColorPicker = true }
                            .testTag("handle_custom_color_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(plusBg)
                                .border(
                                    width = if (isCustomColor) 2.dp else 0.dp,
                                    color = if (isCustomColor) MaterialTheme.colorScheme.primary else Color.Transparent,
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = PieneIcons.Add,
                                contentDescription = "Pick custom color",
                                tint = plusTint,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        // Visibility slider
        item {
            PieneExpressiveSlider(
                title = "Visibility",
                valueLabel = "${h.visibilityPercent}%",
                value = h.visibilityPercent.toFloat(),
                valueRange = 0f..100f,
                onValueChange = { v -> onUpdateHandle { it.copy(visibilityPercent = v.roundToInt()) } }
            )
        }

        // Keyboard section
        item {
            PieneSectionLabel(text = "Keyboard")
        }

        item {
            PieneSwitchCardRow(
                icon = PieneIcons.Keyboard,
                title = "Stay above the keyboard",
                subtitle = "Moves up while you type",
                checked = h.stayAboveKeyboard,
                onCheckedChange = { checked -> onUpdateHandle { it.copy(stayAboveKeyboard = checked) } }
            )
        }
    }

    if (showColorPicker) {
        PieneColorPickerDialog(
            initialColorArgb = h.customColorArgb,
            title = "Handle color",
            onDismiss = { showColorPicker = false },
            onConfirm = { pickedArgb ->
                onUpdateHandle {
                    it.copy(
                        colorMode = HandleColorMode.CUSTOM,
                        customColorArgb = pickedArgb
                    )
                }
                showColorPicker = false
            }
        )
    }
}

@Composable
private fun HandleShapeTile(
    shape: HandleShape,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Recessed panel: a step darker than the card (surfaceContainer) by lerping
    // its color toward black, so unselected tiles sit in a darker inset.
    val wellColor = lerp(MaterialTheme.colorScheme.surfaceContainer, Color.Black, 0.10f)
    val bg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer
        else wellColor,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "shapeTileBg"
    )
    val strokeColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "shapeTileStroke"
    )
    val cornerR by animateDpAsState(
        targetValue = if (selected) 20.dp else 14.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "shapeTileCorner"
    )
    val glyphColor = Color(0xFFFCEEE9)

    Box(
        modifier = modifier
            .height(82.dp)
            .pieneBounceClickable(pressedScale = 0.94f, onClick = onClick)
            .clip(RoundedCornerShape(cornerR))
            .background(bg)
            .border(1.8.dp, strokeColor, RoundedCornerShape(cornerR))
            .padding(8.dp)
    ) {
        // Mini visual preview of the handle shape along the right edge of the tile!
        Canvas(modifier = Modifier.fillMaxSize()) {
            val right = size.width
            val cy = size.height * 0.44f
            val h = size.height * 0.56f
            val top = cy - h / 2f

            when (shape) {
                HandleShape.PILL -> {
                    val w = 4.dp.toPx()
                    drawRoundRect(
                        color = glyphColor,
                        topLeft = Offset(right - w, top),
                        size = Size(w, h),
                        cornerRadius = CornerRadius(w / 2f, w / 2f)
                    )
                }
                HandleShape.THREAD -> {
                    val w = 2.dp.toPx()
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.Transparent, glyphColor, Color.Transparent),
                            startY = top,
                            endY = top + h
                        ),
                        topLeft = Offset(right - w, top),
                        size = Size(w, h),
                        cornerRadius = CornerRadius(w / 2f, w / 2f)
                    )
                }
                HandleShape.GLOW -> {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(glyphColor.copy(alpha = 0.85f), Color.Transparent),
                            center = Offset(right, cy),
                            radius = h * 0.6f
                        ),
                        radius = h * 0.6f,
                        center = Offset(right, cy)
                    )
                }
                HandleShape.BEADS -> {
                    val r = 2.dp.toPx()
                    val step = h / 4f
                    for (i in 0..4) {
                        drawCircle(glyphColor, radius = r, center = Offset(right - r, top + i * step))
                    }
                }
                HandleShape.DROP -> {
                    val path = Path().apply {
                        moveTo(right, top)
                        cubicTo(right, top + h * 0.25f, right - 10.dp.toPx(), top + h * 0.28f, right - 10.dp.toPx(), cy)
                        cubicTo(right - 10.dp.toPx(), top + h * 0.72f, right, top + h * 0.75f, right, top + h)
                        close()
                    }
                    drawPath(path, glyphColor.copy(alpha = 0.85f))
                }
                HandleShape.MOON -> {
                    val arcR = h * 0.52f
                    drawArc(
                        color = glyphColor,
                        startAngle = 125f,
                        sweepAngle = 110f,
                        useCenter = false,
                        topLeft = Offset(right - 10.dp.toPx(), cy - arcR),
                        size = Size(arcR * 1.4f, arcR * 2f),
                        style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
                HandleShape.TAB -> {
                    val w = 9.dp.toPx()
                    drawRoundRect(
                        color = glyphColor.copy(alpha = 0.85f),
                        topLeft = Offset(right - w, top + 3.dp.toPx()),
                        size = Size(w + 4.dp.toPx(), h - 6.dp.toPx()),
                        cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                    )
                    for (i in -1..1) {
                        val y = cy + i * 4.dp.toPx()
                        drawLine(
                            color = Color(0xFF281C18),
                            start = Offset(right - w + 2.5.dp.toPx(), y),
                            end = Offset(right - 2.dp.toPx(), y),
                            strokeWidth = 1.3.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }
                HandleShape.AURORA -> {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(glyphColor.copy(alpha = 0.65f), Color.Transparent),
                            center = Offset(right, cy),
                            radius = h * 0.62f
                        ),
                        radius = h * 0.62f,
                        center = Offset(right, cy)
                    )
                    val w = 3.5.dp.toPx()
                    drawRoundRect(
                        color = glyphColor,
                        topLeft = Offset(right - w, top),
                        size = Size(w, h),
                        cornerRadius = CornerRadius(w / 2f, w / 2f)
                    )
                }
            }
        }

        Text(
            text = shape.label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.BottomStart)
        )
    }
}
