package com.piene.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.piene.app.ui.components.pieneBounceClickable
import com.piene.app.model.LookConfig
import com.piene.app.model.PieneConfig
import com.piene.app.model.PieCenterMode
import com.piene.app.model.PieColorStyle
import com.piene.app.model.PieMotionStyle
import com.piene.app.model.PieSoundMode
import com.piene.app.model.PieThemeId
import com.piene.app.ui.components.PiePreviewOrientation
import com.piene.app.ui.components.PieneExpressiveSlider
import com.piene.app.ui.components.PieneIconBadge
import com.piene.app.ui.components.PieneIcons
import com.piene.app.ui.components.PienePiePreviewCard
import com.piene.app.ui.components.PieneScreenHeader
import com.piene.app.ui.components.PieneSectionLabel
import com.piene.app.ui.components.PieneSegmentedPills
import com.piene.app.ui.components.PieneOption
import com.piene.app.ui.components.PieneSwitch
import com.piene.app.ui.components.PieneSwitchCardRow
import kotlin.math.roundToInt

@Composable
fun LookScreen(
    config: PieneConfig,
    onUpdateLook: ((LookConfig) -> LookConfig) -> Unit
) {
    val look = config.look
    val cust = look.currentCustomization()
    var previewHighlight by remember { mutableIntStateOf(1.coerceAtMost((config.slices.size - 1).coerceAtLeast(0))) }
    var expandedSection by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Sticky header + pinned live half-pie preview (stays visible while scrolling controls!)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
        ) {
            PieneScreenHeader(
                title = "Look",
                subtitle = "Pick a theme, then fine-tune it"
            )
            PienePiePreviewCard(
                config = config,
                highlightedIndex = if (config.slices.isNotEmpty()) previewHighlight.coerceIn(0, config.slices.lastIndex) else -1,
                orientation = PiePreviewOrientation.BOTTOM_EDGE,
                height = 206.dp,
                replayMotionKey = look.activeTheme,
                onSliceTap = { previewHighlight = it }
            )
            Spacer(Modifier.height(10.dp))
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 108.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {

        // Theme Picker (Expressive, Solid, Neural Expressive)
        item {
            PieneSectionLabel(text = "Theme")
            val neuralBrush = remember {
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF4285F4),
                        Color(0xFF6B72FF),
                        Color(0xFF9B72CB),
                        Color(0xFFD96570)
                    )
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PieThemeId.entries.forEach { themeId ->
                    val selected = look.activeTheme == themeId
                    val isNeural = themeId == PieThemeId.NEURAL_EXPRESSIVE
                    val borderModifier = if (selected && isNeural) {
                        Modifier.border(
                            width = 2.dp,
                            brush = neuralBrush,
                            shape = RoundedCornerShape(22.dp)
                        )
                    } else {
                        Modifier.border(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                            shape = RoundedCornerShape(22.dp)
                        )
                    }
                    Column(
                        modifier = Modifier
                            .width(164.dp)
                            .testTag("theme_option_${themeId.name.lowercase()}")
                            .pieneBounceClickable(pressedScale = 0.96f) {
                                onUpdateLook { it.copy(activeTheme = themeId) }
                            }
                            .clip(RoundedCornerShape(22.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .then(borderModifier)
                            .padding(10.dp)
                    ) {
                        PienePiePreviewCard(
                            config = config,
                            highlightedIndex = 2.coerceAtMost((config.slices.size - 1).coerceAtLeast(0)),
                            orientation = PiePreviewOrientation.RIGHT_EDGE,
                            themeOverride = themeId,
                            height = 136.dp,
                            compact = true
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(horizontal = 4.dp)
                        ) {
                            if (isNeural) {
                                Icon(
                                    imageVector = PieneIcons.Sparkles,
                                    contentDescription = null,
                                    tint = if (selected) Color(0xFF6B72FF) else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            Text(
                                text = themeId.label,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected && isNeural) Color(0xFF7B8BFF)
                                else if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Customize [Theme] expandable rows (matching Screenshot 4!)
        item {
            PieneSectionLabel(text = "Customize ${look.activeTheme.label}")
        }

        item {
            ExpandableLookRow(
                icon = PieneIcons.Palette,
                title = "Color",
                subtitle = cust.colorStyle.label,
                expanded = expandedSection == "color",
                onToggle = { expandedSection = if (expandedSection == "color") null else "color" }
            ) {
                PieneSegmentedPills(
                    options = listOf(
                        PieneOption(PieColorStyle.TONAL, PieneIcons.Palette, "Tonal", "App theme tints"),
                        PieneOption(PieColorStyle.VIBRANT, PieneIcons.Sparkles, "Vibrant", "Bold, saturated"),
                        PieneOption(PieColorStyle.MONOCHROME, PieneIcons.Donut, "Mono", "Shades of one hue")
                    ),
                    selected = cust.colorStyle,
                    onSelect = { style ->
                        onUpdateLook { it.withCurrentCustomization(cust.copy(colorStyle = style)) }
                    }
                )
            }
        }

        item {
            ExpandableLookRow(
                icon = PieneIcons.Donut,
                title = "Shape",
                subtitle = "${cust.holePercent}% hole · ${cust.cornerRadiusDp} dp corners",
                expanded = expandedSection == "shape",
                onToggle = { expandedSection = if (expandedSection == "shape") null else "shape" }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PieneExpressiveSlider(
                        title = "Center hole",
                        valueLabel = "${cust.holePercent}%",
                        value = cust.holePercent.toFloat(),
                        valueRange = 28f..56f,
                        onValueChange = { v ->
                            onUpdateLook { it.withCurrentCustomization(cust.copy(holePercent = v.roundToInt())) }
                        }
                    )
                    PieneExpressiveSlider(
                        title = "Slice gap",
                        valueLabel = "${cust.sliceGapDp} dp",
                        value = cust.sliceGapDp.toFloat(),
                        valueRange = 0f..12f,
                        onValueChange = { v ->
                            onUpdateLook { it.withCurrentCustomization(cust.copy(sliceGapDp = v.roundToInt())) }
                        }
                    )
                    PieneExpressiveSlider(
                        title = "Corner roundness",
                        valueLabel = "${cust.cornerRadiusDp} dp",
                        value = cust.cornerRadiusDp.toFloat(),
                        valueRange = 4f..26f,
                        onValueChange = { v ->
                            onUpdateLook { it.withCurrentCustomization(cust.copy(cornerRadiusDp = v.roundToInt())) }
                        }
                    )
                    PieneExpressiveSlider(
                        title = "Slider band thickness",
                        valueLabel = "${cust.sliderBandThicknessDp} dp",
                        value = cust.sliderBandThicknessDp.toFloat(),
                        valueRange = 24f..56f,
                        onValueChange = { v ->
                            onUpdateLook { it.withCurrentCustomization(cust.copy(sliderBandThicknessDp = v.roundToInt())) }
                        }
                    )
                }
            }
        }

        item {
            ExpandableLookRow(
                icon = PieneIcons.Layers,
                title = "Surface",
                subtitle = "Shadow ${cust.shadowPercent}% · dim ${cust.dimPercent}%",
                expanded = expandedSection == "surface",
                onToggle = { expandedSection = if (expandedSection == "surface") null else "surface" }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PieneExpressiveSlider(
                        title = "Shadow strength",
                        valueLabel = "${cust.shadowPercent}%",
                        value = cust.shadowPercent.toFloat(),
                        valueRange = 0f..100f,
                        onValueChange = { v ->
                            onUpdateLook { it.withCurrentCustomization(cust.copy(shadowPercent = v.roundToInt())) }
                        }
                    )
                    PieneExpressiveSlider(
                        title = "Shadow softness",
                        valueLabel = "${cust.shadowSoftnessPercent}%",
                        value = cust.shadowSoftnessPercent.toFloat(),
                        valueRange = 0f..100f,
                        onValueChange = { v ->
                            onUpdateLook { it.withCurrentCustomization(cust.copy(shadowSoftnessPercent = v.roundToInt())) }
                        }
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .pieneBounceClickable(pressedScale = 0.985f) {
                                onUpdateLook { it.withCurrentCustomization(cust.copy(bevelEnabled = !cust.bevelEnabled)) }
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Bevel", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Light along each slice's top edge",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        PieneSwitch(
                            checked = cust.bevelEnabled,
                            onCheckedChange = { on ->
                                onUpdateLook { it.withCurrentCustomization(cust.copy(bevelEnabled = on)) }
                            }
                        )
                    }
                    PieneExpressiveSlider(
                        title = "Dim behind the pie",
                        valueLabel = "${cust.dimPercent}%",
                        value = cust.dimPercent.toFloat(),
                        valueRange = 0f..80f,
                        onValueChange = { v ->
                            onUpdateLook { it.withCurrentCustomization(cust.copy(dimPercent = v.roundToInt())) }
                        }
                    )
                }
            }
        }

        item {
            ExpandableLookRow(
                icon = PieneIcons.GridView,
                title = "Icons",
                subtitle = "${cust.iconSizeDp} dp",
                expanded = expandedSection == "icons",
                onToggle = { expandedSection = if (expandedSection == "icons") null else "icons" }
            ) {
                PieneExpressiveSlider(
                    title = "Icon size",
                    valueLabel = "${cust.iconSizeDp} dp",
                    value = cust.iconSizeDp.toFloat(),
                    valueRange = 16f..34f,
                    onValueChange = { v ->
                        onUpdateLook { it.withCurrentCustomization(cust.copy(iconSizeDp = v.roundToInt())) }
                    }
                )
            }
        }

        item {
            ExpandableLookRow(
                icon = PieneIcons.Sparkles,
                title = "Motion",
                subtitle = "${cust.motionSpeedPercent}% · ${cust.motionStyle.label}",
                expanded = expandedSection == "motion",
                onToggle = { expandedSection = if (expandedSection == "motion") null else "motion" }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PieneExpressiveSlider(
                        title = "Speed",
                        valueLabel = "${cust.motionSpeedPercent}%",
                        value = cust.motionSpeedPercent.toFloat(),
                        valueRange = 50f..180f,
                        onValueChange = { v ->
                            onUpdateLook { it.withCurrentCustomization(cust.copy(motionSpeedPercent = v.roundToInt())) }
                        }
                    )
                    Text(
                        text = "Style",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    PieneSegmentedPills(
                        options = listOf(
                            PieneOption(PieMotionStyle.FAN,      PieneIcons.Sparkles, PieMotionStyle.FAN.label,      PieMotionStyle.FAN.subtitle),
                            PieneOption(PieMotionStyle.RIPPLE,  PieneIcons.Disc,     PieMotionStyle.RIPPLE.label,  PieMotionStyle.RIPPLE.subtitle),
                            PieneOption(PieMotionStyle.CASCADE, PieneIcons.Apps,     PieMotionStyle.CASCADE.label, PieMotionStyle.CASCADE.subtitle),
                            PieneOption(PieMotionStyle.FLIP,    PieneIcons.Layers,   PieMotionStyle.FLIP.label,    PieMotionStyle.FLIP.subtitle),
                            PieneOption(PieMotionStyle.GATHER,  PieneIcons.Donut,    PieMotionStyle.GATHER.label,  PieMotionStyle.GATHER.subtitle),
                            PieneOption(PieMotionStyle.SWEEP,   PieneIcons.Refresh,  PieMotionStyle.SWEEP.label,   PieMotionStyle.SWEEP.subtitle)
                        ),
                        selected = cust.motionStyle,
                        onSelect = { style ->
                            onUpdateLook { it.withCurrentCustomization(cust.copy(motionStyle = style)) }
                        }
                    )
                }
            }
        }

        // Reset Theme Row
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PieneIconBadge(icon = PieneIcons.Refresh)
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Reset ${look.activeTheme.label}", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Undo every change to this theme",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        .clickable { onUpdateLook { it.resetActiveTheme() } }
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "Reset",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // In every theme section (matching Screenshot 4!)
        item {
            PieneSectionLabel(text = "In every theme")
        }

        item {
            PieneExpressiveSlider(
                title = "Pie size",
                valueLabel = "${look.pieSizeDp} dp",
                value = look.pieSizeDp.toFloat(),
                valueRange = 150f..300f,
                onValueChange = { v ->
                    onUpdateLook { it.copy(pieSizeDp = v.roundToInt()) }
                }
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .clickable { onUpdateLook { it.copy(fillTheEdge = !it.fillTheEdge) } }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Fill the edge", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "Slices spread along the whole edge, however many. The outer ring follows them.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(12.dp))
                PieneSwitch(
                    checked = look.fillTheEdge,
                    onCheckedChange = { checked -> onUpdateLook { it.copy(fillTheEdge = checked) } }
                )
            }
        }

        item {
            ExpandableLookRow(
                icon = PieneIcons.Disc,
                title = "Center of the pie",
                subtitle = look.centerMode.label,
                expanded = expandedSection == "center",
                onToggle = { expandedSection = if (expandedSection == "center") null else "center" }
            ) {
                PieneSegmentedPills(
                    options = listOf(
                        PieneOption(PieCenterMode.EMPTY, PieneIcons.Dnd, "Off", "Nothing in the center"),
                        PieneOption(PieCenterMode.CLOCK, PieneIcons.History, "Clock", "Current time"),
                        PieneOption(PieCenterMode.DATE_BATTERY, PieneIcons.Battery, "Battery", "Level and charging"),
                        PieneOption(PieCenterMode.DATE, PieneIcons.Calendar, "Date", "Day and month")
                    ),
                    selected = look.centerMode,
                    onSelect = { mode -> onUpdateLook { it.copy(centerMode = mode) } }
                )
            }
        }

        item {
            PieneSwitchCardRow(
                icon = PieneIcons.Info,
                title = "Show label in center",
                subtitle = "Show the selected option in the center of the pie instead of above it",
                checked = look.showLabelInCenter,
                onCheckedChange = { checked -> onUpdateLook { it.copy(showLabelInCenter = checked) } }
            )
        }

        item {
            ExpandableLookRow(
                icon = PieneIcons.VolumeUp,
                title = "Sound",
                subtitle = look.soundMode.label,
                expanded = expandedSection == "sound",
                onToggle = { expandedSection = if (expandedSection == "sound") null else "sound" }
            ) {
                val soundsEnabled = look.soundMode != PieSoundMode.OFF
                val soundPacks: List<Pair<PieSoundMode, ImageVector>> = listOf(
                    PieSoundMode.TILE to PieneIcons.GridView,
                    PieSoundMode.PEBBLE to PieneIcons.Apps,
                    PieSoundMode.GLASS to PieneIcons.Disc,
                    PieSoundMode.KEYS to PieneIcons.Keyboard,
                    PieSoundMode.NOIR to PieneIcons.History,
                    PieSoundMode.WOOD to PieneIcons.Bolt,
                    PieSoundMode.CLAY to PieneIcons.Donut,
                    PieSoundMode.MATERIAL to PieneIcons.DragHandle
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onUpdateLook {
                                    it.copy(soundMode = if (soundsEnabled) PieSoundMode.OFF else PieSoundMode.TILE)
                                }
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Sounds", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "A soft sound as you open, cross, hold and pick",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        PieneSwitch(
                            checked = soundsEnabled,
                            onCheckedChange = { enabled ->
                                onUpdateLook {
                                    it.copy(soundMode = if (enabled) PieSoundMode.TILE else PieSoundMode.OFF)
                                }
                            }
                        )
                    }
                    PieneSegmentedPills(
                        options = soundPacks.map { (mode, icon) ->
                            PieneOption(
                                value = mode,
                                icon = icon,
                                label = mode.label,
                                subtitle = when (mode) {
                                    PieSoundMode.TILE -> "Tiled tile click"
                                    PieSoundMode.PEBBLE -> "Stones in a bag"
                                    PieSoundMode.GLASS -> "Glass chime"
                                    PieSoundMode.KEYS -> "Loose keys"
                                    PieSoundMode.NOIR -> "Ink on paper"
                                    PieSoundMode.WOOD -> "Wooden drum"
                                    PieSoundMode.CLAY -> "Soft clay"
                                    PieSoundMode.MATERIAL -> "Material waveform"
                                    else -> null
                                }
                            )
                        },
                        selected = look.soundMode.takeIf { !it.equals(PieSoundMode.OFF) },
                        onSelect = { mode -> onUpdateLook { it.copy(soundMode = mode) } }
                    )
                }
            }
        }
    }
    }
}

@Composable
private fun ExpandableLookRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit
) {
    val chevronRot by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "expandChevron"
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pieneBounceClickable(pressedScale = 0.985f, onClick = onToggle)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PieneIconBadge(icon = icon, highlighted = expanded)
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = PieneIcons.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.rotate(chevronRot)
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ) + fadeIn(tween(180)),
            exit = shrinkVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            ) + fadeOut(tween(120))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
            ) {
                content()
            }
        }
    }
}
