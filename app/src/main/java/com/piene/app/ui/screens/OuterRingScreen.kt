package com.piene.app.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.dp
import com.piene.app.model.CustomRing
import com.piene.app.model.PieneConfig
import com.piene.app.ui.components.PiePreviewOrientation
import com.piene.app.ui.components.PieneActionCardRow
import com.piene.app.ui.components.PieneIconBadge
import com.piene.app.ui.components.PieneIcons
import com.piene.app.ui.components.PienePiePreviewCard
import com.piene.app.ui.components.PieneSectionLabel
import com.piene.app.ui.components.PieneSwitchCardRow
import com.piene.app.ui.components.ringIcon

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OuterRingScreen(
    config: PieneConfig,
    sheveryReady: Boolean,
    onBack: () -> Unit,
    onUpdateOuterRing: (enabled: Boolean, ringId: String?) -> Unit,
    onUpsertRing: (CustomRing) -> Unit,
    onDeleteRing: (String) -> Unit,
    onRequestShevery: () -> Unit
) {
    var showRingPicker by remember { mutableStateOf(false) }
    var editingRing by remember { mutableStateOf<CustomRing?>(null) }

    val activeRing = config.rings.firstOrNull { it.id == config.outerRingId }
        ?: config.rings.firstOrNull()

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
                    text = "Outer ring",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Buttons around the slices, a reach past them",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            PienePiePreviewCard(
                config = config,
                highlightedIndex = -1,
                orientation = PiePreviewOrientation.BOTTOM_EDGE,
                height = 212.dp
            )
        }

        item {
            PieneSectionLabel(text = "The ring")
        }

        item {
            PieneSwitchCardRow(
                icon = PieneIcons.Donut,
                title = "Show the outer ring",
                subtitle = if (config.outerRingEnabled) "Visible around your pie slices" else "Off",
                checked = config.outerRingEnabled,
                onCheckedChange = { enabled ->
                    val chosenId = activeRing?.id ?: config.rings.firstOrNull()?.id
                    onUpdateOuterRing(enabled, if (enabled) chosenId else activeRing?.id)
                }
            )
        }

        item {
            PieneActionCardRow(
                icon = PieneIcons.Rings,
                title = "Ring",
                subtitle = activeRing?.let { "${it.name} · ${it.items.size} buttons" } ?: "Choose a ring",
                onClick = { showRingPicker = true }
            )
        }

        item {
            PieneActionCardRow(
                icon = PieneIcons.Edit,
                title = "Buttons",
                subtitle = "Add, remove and reorder",
                onClick = {
                    if (activeRing != null) editingRing = activeRing
                }
            )
        }
    }

    if (showRingPicker) {
        ModalBottomSheet(
            onDismissRequest = { showRingPicker = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Choose outer ring", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(4.dp))
                config.rings.forEach { ring ->
                    val selected = ring.id == activeRing?.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                if (selected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceContainer
                            )
                            .clickable {
                                onUpdateOuterRing(true, ring.id)
                                showRingPicker = false
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PieneIconBadge(icon = ringIcon(ring.iconKey), highlighted = selected, size = 38.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(ring.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${ring.items.size} buttons",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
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

    editingRing?.let { ringToEdit ->
        RingEditorBottomSheet(
            ring = ringToEdit,
            config = config,
            sheveryReady = sheveryReady,
            isNewRing = false,
            onDismiss = { editingRing = null },
            onSave = { updated, _ ->
                onUpsertRing(updated)
                editingRing = null
            },
            onDelete = {
                onDeleteRing(ringToEdit.id)
                editingRing = null
            },
            onRequestShevery = onRequestShevery
        )
    }
}
