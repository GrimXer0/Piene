package com.piene.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.piene.app.engine.ReleaseInfo
import com.piene.app.model.PieneConfig
import com.piene.app.ui.components.MainTab
import com.piene.app.ui.components.PiePreviewOrientation
import com.piene.app.ui.components.PieneIconBadge
import com.piene.app.ui.components.PieneIcons
import com.piene.app.ui.components.PienePermissionBanner
import com.piene.app.ui.components.PienePermissionPrompt
import com.piene.app.ui.components.PienePiePreviewCard
import com.piene.app.ui.components.PieneScreenHeader
import com.piene.app.ui.components.PieneSwitch
import com.piene.app.ui.components.PieneUpdateBanner
import kotlinx.coroutines.delay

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
    onOpenRings: () -> Unit,
    missingPermissionPrompt: PienePermissionPrompt? = null,
    onPromptPermission: (PienePermissionPrompt) -> Unit = {},
    onDismissPermissionBanner: () -> Unit = {},
    availableUpdate: ReleaseInfo? = null,
    onOpenUpdater: () -> Unit = {},
    onDismissUpdateBanner: () -> Unit = {}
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

        // Non-intrusive GitHub Release update banner when a newer version is available
        item {
            AnimatedVisibility(
                visible = availableUpdate != null,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                availableUpdate?.let { rel ->
                    PieneUpdateBanner(
                        release = rel,
                        onOpenUpdater = onOpenUpdater,
                        onDismiss = onDismissUpdateBanner
                    )
                }
            }
        }

        // Contextual non-intrusive setup banner when an active pie feature needs a permission
        item {
            AnimatedVisibility(
                visible = missingPermissionPrompt != null,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                missingPermissionPrompt?.let { prompt ->
                    PienePermissionBanner(
                        icon = prompt.icon,
                        title = prompt.bannerTitle,
                        subtitle = prompt.bannerSubtitle,
                        actionLabel = "Allow",
                        onAction = { onPromptPermission(prompt) },
                        onDismiss = onDismissPermissionBanner
                    )
                }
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
    val visibleSlices = remember(config.slices) { config.visibleSlices() }
    val sliceCount = visibleSlices.size
    val lifecycleOwner = LocalLifecycleOwner.current
    var highlightedIdx by remember { mutableIntStateOf(0) }
    var expandedSubOverride by remember { mutableStateOf<Int?>(null) }
    var interactionNonce by remember { mutableIntStateOf(0) }

    LaunchedEffect(lifecycleOwner, visibleSlices, config.rings, interactionNonce) {
        if (sliceCount <= 0) {
            highlightedIdx = -1
            expandedSubOverride = null
            return@LaunchedEffect
        }
        highlightedIdx = highlightedIdx.coerceIn(0, sliceCount - 1)
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (interactionNonce > 0) {
                // Give the user space to explore after tapping a slice
                expandedSubOverride = null
                delay(3600L)
            }
            while (true) {
                val current = visibleSlices.getOrNull(highlightedIdx)
                val expandedItemCount = when (current?.kind) {
                    com.piene.app.model.SliceKind.RING ->
                        config.rings.firstOrNull { it.id == current.ringId }?.items?.size ?: 0
                    com.piene.app.model.SliceKind.MODULE -> 3
                    else -> 0
                }
                if (expandedItemCount > 0) {
                    val steps = expandedItemCount.coerceAtMost(3)
                    for (sub in 0 until steps) {
                        expandedSubOverride = sub
                        delay(1050L)
                    }
                    expandedSubOverride = null
                } else {
                    expandedSubOverride = null
                    delay(1650L)
                }
                highlightedIdx = (highlightedIdx + 1) % sliceCount
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .padding(bottom = 14.dp)
    ) {
        PienePiePreviewCard(
            config = config,
            highlightedIndex = if (sliceCount > 0) highlightedIdx.coerceIn(0, sliceCount - 1) else -1,
            orientation = PiePreviewOrientation.BOTTOM_EDGE,
            height = 216.dp,
            expandedSubIndexOverride = expandedSubOverride,
            onSliceTap = { idx ->
                highlightedIdx = idx
                expandedSubOverride = null
                interactionNonce++
            }
        )

        Spacer(Modifier.height(10.dp))

        Button(
            onClick = onOpenPractice,
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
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
