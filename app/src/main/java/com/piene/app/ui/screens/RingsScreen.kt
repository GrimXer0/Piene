package com.piene.app.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.unit.dp
import com.piene.app.model.CustomRing
import com.piene.app.model.PieneConfig
import com.piene.app.model.PieSliceItem
import com.piene.app.model.SliceKind
import com.piene.app.ui.components.PieneIcons
import com.piene.app.ui.components.PieneSectionLabel
import com.piene.app.ui.components.ringIcon

@Composable
fun RingsScreen(
    config: PieneConfig,
    sheveryReady: Boolean,
    onBack: () -> Unit,
    onUpsertRing: (CustomRing) -> Unit,
    onDeleteRing: (String) -> Unit,
    onAddRingToPie: (CustomRing) -> Unit,
    onRequestShevery: () -> Unit
) {
    var editingRing by remember { mutableStateOf<CustomRing?>(null) }

    val inPieIds = remember(config.slices) {
        config.slices.mapNotNull { it.ringId }.toSet()
    }
    val inPieRings = remember(config.rings, inPieIds) {
        config.rings.filter { it.id in inPieIds }
    }
    val notInPieRings = remember(config.rings, inPieIds) {
        config.rings.filter { it.id !in inPieIds }
    }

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
                    text = "Rings",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Tap one to edit or add it to your pie",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // In your pie section (matching screenshot!)
        item {
            PieneSectionLabel(text = "In your pie")
        }

        if (inPieRings.isEmpty()) {
            item {
                Text(
                    text = "No rings in your pie yet — create one or tap one below.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
        } else {
            items(inPieRings, key = { it.id }) { ring ->
                RingListCard(
                    ring = ring,
                    onClick = { editingRing = ring }
                )
            }
        }

        // + New ring button (unlocked!)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .clickable {
                        editingRing = CustomRing(
                            name = "New ring",
                            iconKey = "apps",
                            items = emptyList()
                        )
                    }
                    .padding(vertical = 16.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = PieneIcons.Add,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "New ring",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        // Not in your pie section (matching screenshot!)
        if (notInPieRings.isNotEmpty()) {
            item {
                PieneSectionLabel(text = "Not in your pie")
            }

            items(notInPieRings, key = { it.id }) { ring ->
                RingListCard(
                    ring = ring,
                    onClick = { editingRing = ring }
                )
            }
        }
    }

    editingRing?.let { ringToEdit ->
        val isBrandNew = config.rings.none { it.id == ringToEdit.id }
        val notInPie = ringToEdit.id !in inPieIds
        RingEditorBottomSheet(
            ring = ringToEdit,
            config = config,
            sheveryReady = sheveryReady,
            isNewRing = isBrandNew || notInPie,
            onDismiss = { editingRing = null },
            onSave = { updated, addToPie ->
                onUpsertRing(updated)
                if (addToPie && updated.id !in inPieIds) {
                    onAddRingToPie(updated)
                }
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

@Composable
private fun RingListCard(
    ring: CustomRing,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = ringIcon(ring.iconKey),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = ring.name,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "${ring.items.size} ${if (ring.items.size == 1) "button" else "buttons"}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            imageVector = PieneIcons.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
