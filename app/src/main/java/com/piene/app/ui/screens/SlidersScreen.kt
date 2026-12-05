package com.piene.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.piene.app.model.PieneConfig
import com.piene.app.model.SliderKind
import com.piene.app.ui.components.PiePreviewOrientation
import com.piene.app.ui.components.PieneActionCardRow
import com.piene.app.ui.components.PieneIconBadge
import com.piene.app.ui.components.PieneIcons
import com.piene.app.ui.components.PienePermissionBanner
import com.piene.app.ui.components.PienePiePreviewCard
import com.piene.app.ui.components.PieneSectionLabel
import com.piene.app.ui.components.PieneSwitchCardRow

private enum class BandSlot(val title: String) {
    UPPER("Upper band"),
    MIDDLE("Middle band"),
    LOWER("Lower band")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SlidersScreen(
    config: PieneConfig,
    onBack: () -> Unit,
    onUpdateSliders: (top: SliderKind, middle: SliderKind, bottom: SliderKind) -> Unit,
    onToggleTapToSet: (Boolean) -> Unit,
    needsBrightnessPermission: Boolean = false,
    onRequestBrightnessPermission: () -> Unit = {}
) {
    var editingBand by remember { mutableStateOf<BandSlot?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Column(modifier = Modifier.padding(top = 8.dp, bottom = 12.dp)) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = PieneIcons.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Sliders",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Bands around the outside of the pie",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Live preview card matching screenshot
        item {
            PienePiePreviewCard(
                config = config,
                highlightedIndex = -1,
                orientation = PiePreviewOrientation.BOTTOM_EDGE,
                height = 214.dp
            )
        }

        // Inline Brightness permission reminder when Brightness is configured without permission
        item {
            AnimatedVisibility(
                visible = needsBrightnessPermission,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                PienePermissionBanner(
                    icon = PieneIcons.Brightness,
                    title = "Brightness needs permission",
                    subtitle = "Allow Modify system settings so the brightness band can adjust your screen.",
                    actionLabel = "Allow",
                    onAction = onRequestBrightnessPermission
                )
            }
        }

        item {
            PieneSectionLabel(text = "Bands around the pie")
        }

        item {
            PieneActionCardRow(
                icon = sliderBandIcon(config.topSlider),
                title = "Upper band",
                subtitle = config.topSlider.label,
                onClick = { editingBand = BandSlot.UPPER }
            )
        }

        item {
            PieneActionCardRow(
                icon = sliderBandIcon(config.middleSlider),
                title = "Middle band",
                subtitle = config.middleSlider.label,
                onClick = { editingBand = BandSlot.MIDDLE }
            )
        }

        item {
            PieneActionCardRow(
                icon = sliderBandIcon(config.bottomSlider),
                title = "Lower band",
                subtitle = config.bottomSlider.label,
                onClick = { editingBand = BandSlot.LOWER }
            )
        }

        item {
            PieneSectionLabel(text = "Sliding")
        }

        item {
            PieneSwitchCardRow(
                icon = PieneIcons.Swipe,
                title = "Tap to set",
                subtitle = "The level jumps to where you touch the band",
                checked = config.sliderTapToSet,
                onCheckedChange = onToggleTapToSet
            )
        }
    }

    editingBand?.let { slot ->
        val current = when (slot) {
            BandSlot.UPPER -> config.topSlider
            BandSlot.MIDDLE -> config.middleSlider
            BandSlot.LOWER -> config.bottomSlider
        }
        ModalBottomSheet(
            onDismissRequest = { editingBand = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = slot.title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Slide along it without lifting your thumb",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                SliderKind.entries.forEach { kind ->
                    val selected = kind == current
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                if (selected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceContainer
                            )
                            .clickable {
                                when (slot) {
                                    BandSlot.UPPER -> onUpdateSliders(kind, config.middleSlider, config.bottomSlider)
                                    BandSlot.MIDDLE -> onUpdateSliders(config.topSlider, kind, config.bottomSlider)
                                    BandSlot.LOWER -> onUpdateSliders(config.topSlider, config.middleSlider, kind)
                                }
                                editingBand = null
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PieneIconBadge(
                            icon = sliderBandIcon(kind),
                            highlighted = selected,
                            size = 38.dp
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = kind.label,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurface
                            )
                            if (kind == SliderKind.MEDIA_SEEK) {
                                Text(
                                    text = "Needs notification access",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (selected) {
                            Icon(
                                imageVector = PieneIcons.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(22.dp))
            }
        }
    }
}

private fun sliderBandIcon(kind: SliderKind): ImageVector = when (kind) {
    SliderKind.OFF -> PieneIcons.Dnd
    SliderKind.BRIGHTNESS -> PieneIcons.Brightness
    SliderKind.MEDIA_VOLUME -> PieneIcons.VolumeUp
    SliderKind.RING_VOLUME -> PieneIcons.Notifications
    SliderKind.ALARM_VOLUME -> PieneIcons.Alarm
    SliderKind.FLASHLIGHT -> PieneIcons.Flashlight
    SliderKind.MEDIA_SEEK -> PieneIcons.Play
}
