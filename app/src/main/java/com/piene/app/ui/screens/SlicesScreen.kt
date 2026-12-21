package com.piene.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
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
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import com.piene.app.engine.ModuleDataProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.piene.app.engine.AppAndShortcutRepository
import com.piene.app.model.CustomRing
import com.piene.app.model.HoldSliceAction
import com.piene.app.model.ModuleType
import com.piene.app.model.NowPlayingCoverMode
import com.piene.app.model.NowPlayingModuleConfig
import com.piene.app.model.NowPlayingSeekStyle
import com.piene.app.model.NowPlayingSliceMode
import com.piene.app.model.PieneConfig
import com.piene.app.model.PieSliceItem
import com.piene.app.model.SliceKind
import com.piene.app.model.SliderKind
import com.piene.app.ui.components.AppDrawableIcon
import com.piene.app.ui.components.PiePreviewOrientation
import com.piene.app.ui.components.PieneActionCardRow
import com.piene.app.ui.components.PieneIconBadge
import com.piene.app.ui.components.PieneIcons
import com.piene.app.ui.components.PienePiePreviewCard
import com.piene.app.ui.components.PieneScreenHeader
import com.piene.app.ui.components.PieneSectionLabel
import com.piene.app.ui.components.PieneSegmentedPills
import com.piene.app.ui.components.PieneOption
import com.piene.app.ui.components.PieneSwitchCardRow
import com.piene.app.ui.components.pieneBounceClickable
import com.piene.app.ui.components.pieneGroupedItemShape
import com.piene.app.ui.components.sliceIcon

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SlicesScreen(
    config: PieneConfig,
    sheveryReady: Boolean,
    initialSheet: SliceSheetRequest? = null,
    onConsumeInitialSheet: () -> Unit = {},
    onAddSlice: (PieSliceItem) -> Unit,
    onRemoveSlice: (String) -> Unit,
    onReplaceSlice: (String, PieSliceItem) -> Unit = { _, _ -> },
    onSetSliceHold: (String, HoldSliceAction?) -> Unit = { _, _ -> },
    onMoveSlice: (Int, Int) -> Unit,
    onUpsertRing: (CustomRing) -> Unit,
    onDeleteRing: (String) -> Unit,
    onUpdateNowPlaying: ((NowPlayingModuleConfig) -> NowPlayingModuleConfig) -> Unit = {},
    onUpdateHiddenModes: (Set<String>) -> Unit = {},
    onOpenRingEditor: (CustomRing) -> Unit = {},
    onOpenSlidersScreen: () -> Unit,
    onOpenOuterRingScreen: () -> Unit,
    onRequestShevery: () -> Unit
) {
    var selectedIdx by remember { mutableIntStateOf(2.coerceAtMost((config.slices.size - 1).coerceAtLeast(0))) }
    var allowPreviewExpand by remember { mutableStateOf(false) }
    var showAddSheet by remember { mutableStateOf(false) }
    var addSheetInitialTab by remember { mutableStateOf(AddSliceTab.ACTIONS) }
    var addSheetMode by remember { mutableStateOf("add") } // "add", "replace", "hold"
    var addSheetTargetSliceId by remember { mutableStateOf<String?>(null) }
    var editingSliceId by remember { mutableStateOf<String?>(null) }
    var showNowPlayingConfigSheet by remember { mutableStateOf(false) }
    var showModesConfigSheet by remember { mutableStateOf(false) }

    // Handle external sheet triggers from Home screen cards inside LaunchedEffect (no composition side-effects)
    LaunchedEffect(initialSheet) {
        if (initialSheet != null) {
            when (initialSheet) {
                SliceSheetRequest.SLIDERS -> onOpenSlidersScreen()
                SliceSheetRequest.RINGS -> {
                    addSheetInitialTab = AddSliceTab.RINGS
                    showAddSheet = true
                }
            }
            onConsumeInitialSheet()
        }
    }

    val safeSelected = selectedIdx.coerceIn(0, (config.slices.size - 1).coerceAtLeast(0))
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val itemSpacingPx = with(density) { 2.5.dp.toPx() }
    var draggingSliceId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var measuredRowHeightPx by remember { mutableFloatStateOf(with(density) { 64.dp.toPx() }) }
    val latestSlices by rememberUpdatedState(config.slices)
    val latestOnMoveSlice by rememberUpdatedState(onMoveSlice)

    val handleDragDelta: (String, Float) -> Unit = { sliceId, deltaY ->
        dragOffsetY += deltaY
        val stepPx = (measuredRowHeightPx + itemSpacingPx).coerceAtLeast(1f)
        val curIdx = latestSlices.indexOfFirst { it.id == sliceId }
        if (curIdx >= 0) {
            if (dragOffsetY > stepPx * 0.5f && curIdx < latestSlices.lastIndex) {
                latestOnMoveSlice(curIdx, curIdx + 1)
                selectedIdx = curIdx + 1
                dragOffsetY -= stepPx
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            } else if (dragOffsetY < -stepPx * 0.5f && curIdx > 0) {
                latestOnMoveSlice(curIdx, curIdx - 1)
                selectedIdx = curIdx - 1
                dragOffsetY += stepPx
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
    }

    val totalPieGroupCount = config.slices.size + 1

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(2.5.dp),
        userScrollEnabled = draggingSliceId == null
    ) {
        item {
            PieneScreenHeader(
                title = "Slices",
                subtitle = "Up to ${PieneConfig.MAX_SLICES}, top to bottom"
            )
        }

        // Live Interactive Pie Preview (matching Screenshot 2)
        item {
            val visibleSlices = remember(config.slices) { config.visibleSlices() }
            val selectedSliceId = config.slices.getOrNull(safeSelected)?.id
            val previewHighlightedIdx = if (selectedSliceId != null) {
                visibleSlices.indexOfFirst { it.id == selectedSliceId }
            } else -1
            PienePiePreviewCard(
                config = config,
                highlightedIndex = previewHighlightedIdx,
                orientation = PiePreviewOrientation.BOTTOM_EDGE,
                height = 212.dp,
                autoExpandHighlighted = allowPreviewExpand && draggingSliceId == null,
                onSliceTap = { visIdx ->
                    val tappedId = visibleSlices.getOrNull(visIdx)?.id
                    val fullIdx = if (tappedId != null) config.slices.indexOfFirst { it.id == tappedId } else -1
                    if (fullIdx >= 0) {
                        selectedIdx = fullIdx
                        allowPreviewExpand = true
                    }
                }
            )
        }

        item {
            PieneSectionLabel(
                text = "In the pie, top to bottom",
                trailing = "${config.slices.size} of ${PieneConfig.MAX_SLICES}"
            )
        }

        itemsIndexed(config.slices, key = { _, item -> item.id }) { index, slice ->
            val isHighlighted = index == safeSelected
            val isDragging = draggingSliceId == slice.id
            val rowShape = if (isDragging) RoundedCornerShape(18.dp)
            else pieneGroupedItemShape(index, totalPieGroupCount)
            val ringIconKey = if (slice.kind == SliceKind.RING) {
                config.rings.firstOrNull { it.id == slice.ringId }?.iconKey
            } else null
            SliceRowCard(
                slice = slice,
                ringIconKey = ringIconKey,
                highlighted = isHighlighted,
                isDragging = isDragging,
                dragOffsetY = if (isDragging) dragOffsetY else 0f,
                shape = rowShape,
                modifier = (if (isDragging) Modifier else Modifier.animateItem())
                    .zIndex(if (isDragging) 10f else 0f)
                    .onGloballyPositioned { coords ->
                        if (coords.size.height > 0) {
                            measuredRowHeightPx = coords.size.height.toFloat()
                        }
                    },
                onSelect = {
                    if (draggingSliceId == null) {
                        allowPreviewExpand = false
                        selectedIdx = index
                        editingSliceId = slice.id
                    }
                },
                onDragStart = {
                    allowPreviewExpand = false
                    draggingSliceId = slice.id
                    dragOffsetY = 0f
                    selectedIdx = latestSlices.indexOfFirst { it.id == slice.id }.coerceAtLeast(0)
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                },
                onDragDelta = { deltaY -> handleDragDelta(slice.id, deltaY) },
                onDragEnd = {
                    draggingSliceId = null
                    dragOffsetY = 0f
                },
                onEditRing = when {
                    slice.kind == SliceKind.RING -> {
                        {
                            val ring = config.rings.firstOrNull { it.id == slice.ringId }
                            if (ring != null) onOpenRingEditor(ring)
                        }
                    }
                    slice.kind == SliceKind.MODULE && slice.module == ModuleType.NOW_PLAYING -> {
                        { showNowPlayingConfigSheet = true }
                    }
                    else -> null
                }
            )
        }

        // + Add slice button (bottom cap of grouped card list, matching Screenshot 2)
        item {
            val spotsLeft = (PieneConfig.MAX_SLICES - config.slices.size).coerceAtLeast(0)
            val addShape = pieneGroupedItemShape(config.slices.size, totalPieGroupCount)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pieneBounceClickable(enabled = spotsLeft > 0, pressedScale = 0.985f) {
                        addSheetMode = "add"
                        addSheetTargetSliceId = null
                        addSheetInitialTab = AddSliceTab.ACTIONS
                        showAddSheet = true
                    }
                    .clip(addShape)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(vertical = 17.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = PieneIcons.Add,
                    contentDescription = null,
                    tint = if (spotsLeft > 0) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Add slice",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (spotsLeft > 0) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                )
            }
        }

        // Around the pie section (grouped card pair)
        item {
            PieneSectionLabel(text = "Around the pie")
        }

        item {
            val activeOuterRingName = config.rings.firstOrNull { it.id == config.outerRingId }?.name
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pieneBounceClickable(pressedScale = 0.985f, onClick = onOpenOuterRingScreen)
                    .clip(pieneGroupedItemShape(0, 2))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PieneIconBadge(icon = PieneIcons.Donut)
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Outer ring", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (config.outerRingEnabled && activeOuterRingName != null) activeOuterRingName else "Off",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(PieneIcons.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pieneBounceClickable(pressedScale = 0.985f, onClick = onOpenSlidersScreen)
                    .clip(pieneGroupedItemShape(1, 2))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PieneIconBadge(icon = PieneIcons.Sliders)
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Sliders", style = MaterialTheme.typography.titleMedium)
                    Text(
                        config.sliderSummary(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(PieneIcons.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    if (showAddSheet) {
        val isHoldPicker = addSheetMode == "hold"
        val isReplacePicker = addSheetMode == "replace"
        AddSliceBottomSheet(
            config = config,
            initialTab = addSheetInitialTab,
            sheveryReady = sheveryReady,
            allowRingsAndModules = !isHoldPicker,
            spotsLeftOverride = if (isHoldPicker || isReplacePicker) 1 else null,
            onDismiss = { showAddSheet = false },
            onPickSlice = { picked ->
                val targetId = addSheetTargetSliceId
                when {
                    isReplacePicker && targetId != null -> onReplaceSlice(targetId, picked)
                    isHoldPicker && targetId != null -> onSetSliceHold(
                        targetId,
                        HoldSliceAction(
                            kind = picked.kind,
                            label = picked.label,
                            subtitle = picked.subtitle,
                            action = picked.action,
                            appPackage = picked.appPackage,
                            shortcutId = picked.shortcutId,
                            shortcutIntentUri = picked.shortcutIntentUri
                        )
                    )
                    else -> onAddSlice(picked)
                }
                showAddSheet = false
            },
            onEditRing = { ring ->
                showAddSheet = false
                onOpenRingEditor(ring)
            },
            onCreateNewRing = {
                showAddSheet = false
                onOpenRingEditor(CustomRing(name = "Custom ring", iconKey = "apps", items = emptyList()))
            },
            onRequestShevery = onRequestShevery
        )
    }

    val editingTargetIdx = editingSliceId?.let { id -> config.slices.indexOfFirst { it.id == id } } ?: -1
    val editingTarget = config.slices.getOrNull(editingTargetIdx)
    if (editingTarget != null) {
        val isContainerSlice = editingTarget.kind == SliceKind.MODULE || editingTarget.kind == SliceKind.RING
        ModalBottomSheet(
            onDismissRequest = { editingSliceId = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header: Title + Subtitle
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = editingTarget.label,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (editingTarget.subtitle.isNotBlank()) {
                        Text(
                            text = editingTarget.subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Expanded live preview for rings & modules, or zoomed preview for single slices
                PienePiePreviewCard(
                    config = config,
                    highlightedIndex = editingTargetIdx,
                    orientation = PiePreviewOrientation.BOTTOM_EDGE,
                    height = if (isContainerSlice) 206.dp else 178.dp,
                    zoomToHighlighted = !isContainerSlice,
                    autoExpandHighlighted = isContainerSlice,
                    interactive = isContainerSlice
                )

                if (isContainerSlice) {
                    val hasExtraOption = editingTarget.kind == SliceKind.RING ||
                        (editingTarget.kind == SliceKind.MODULE && (editingTarget.module == ModuleType.NOW_PLAYING || editingTarget.module == ModuleType.MODES))
                    val groupCount = if (hasExtraOption) 2 else 1

                    Column(verticalArrangement = Arrangement.spacedBy(2.5.dp)) {
                        if (editingTarget.kind == SliceKind.RING) {
                            val ring = config.rings.firstOrNull { it.id == editingTarget.ringId }
                            if (ring != null) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .pieneBounceClickable(pressedScale = 0.985f) {
                                            editingSliceId = null
                                            onOpenRingEditor(ring)
                                        }
                                        .clip(pieneGroupedItemShape(0, groupCount))
                                        .background(MaterialTheme.colorScheme.surfaceContainer)
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    PieneIconBadge(icon = PieneIcons.Edit, size = 40.dp)
                                    Spacer(Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Edit ring", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "Change name, icon and buttons",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(PieneIcons.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        } else if (editingTarget.kind == SliceKind.MODULE && editingTarget.module == ModuleType.NOW_PLAYING) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .pieneBounceClickable(pressedScale = 0.985f) {
                                        editingSliceId = null
                                        showNowPlayingConfigSheet = true
                                    }
                                    .clip(pieneGroupedItemShape(0, groupCount))
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PieneIconBadge(icon = PieneIcons.Tune, size = 40.dp)
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Now playing options", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "Seek bar, cover and slice display",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(PieneIcons.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        } else if (editingTarget.kind == SliceKind.MODULE && editingTarget.module == ModuleType.MODES) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .pieneBounceClickable(pressedScale = 0.985f) {
                                        editingSliceId = null
                                        showModesConfigSheet = true
                                    }
                                    .clip(pieneGroupedItemShape(0, groupCount))
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PieneIconBadge(icon = PieneIcons.Tune, size = 40.dp)
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Edit modes", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "Choose which modes appear in the pie",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(PieneIcons.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        // Replace row (matching Screenshot 1: Replace / Pick what this slice does instead)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .pieneBounceClickable(pressedScale = 0.985f) {
                                    addSheetMode = "replace"
                                    addSheetTargetSliceId = editingTarget.id
                                    addSheetInitialTab = if (editingTarget.kind == SliceKind.MODULE) AddSliceTab.MODULES else AddSliceTab.RINGS
                                    showAddSheet = true
                                }
                                .clip(pieneGroupedItemShape(if (hasExtraOption) 1 else 0, groupCount))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PieneIconBadge(icon = PieneIcons.SwapHoriz, size = 40.dp)
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Replace", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Pick what this slice does instead",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(PieneIcons.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                } else {
                    // Action / App / Shortcut: Tap + Hold grouped pair (matching Screenshot 2, Hold unlocked!)
                    Column(verticalArrangement = Arrangement.spacedBy(2.5.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .pieneBounceClickable(pressedScale = 0.985f) {
                                    addSheetMode = "replace"
                                    addSheetTargetSliceId = editingTarget.id
                                    addSheetInitialTab = when (editingTarget.kind) {
                                        SliceKind.APP -> AddSliceTab.APPS
                                        SliceKind.SHORTCUT -> AddSliceTab.SHORTCUTS
                                        SliceKind.SMART_TRIGGER -> AddSliceTab.SMART
                                        else -> AddSliceTab.ACTIONS
                                    }
                                    showAddSheet = true
                                }
                                .clip(pieneGroupedItemShape(0, 2))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PieneIconBadge(icon = PieneIcons.TouchApp, size = 40.dp)
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Tap", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    editingTarget.label,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(PieneIcons.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .pieneBounceClickable(pressedScale = 0.985f) {
                                    addSheetMode = "hold"
                                    addSheetTargetSliceId = editingTarget.id
                                    addSheetInitialTab = AddSliceTab.ACTIONS
                                    showAddSheet = true
                                }
                                .clip(pieneGroupedItemShape(1, 2))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PieneIconBadge(icon = PieneIcons.BackHand, size = 40.dp)
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Hold", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    editingTarget.hold?.label ?: "Off",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (editingTarget.hold != null) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .pieneBounceClickable(pressedScale = 0.9f) {
                                            onSetSliceHold(editingTarget.id, null)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        PieneIcons.Close,
                                        contentDescription = "Clear hold action",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            } else {
                                Icon(PieneIcons.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }

                    Text(
                        text = "Rest your finger on the slice for 500 ms to switch to the hold action.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }

                PieneSwitchCardRow(
                    icon = PieneIcons.Layers,
                    title = "Visible in pie",
                    subtitle = if (editingTarget.hidden) "Hidden from the live pie menu" else "Shown in the live pie menu",
                    checked = !editingTarget.hidden,
                    onCheckedChange = { visible ->
                        onReplaceSlice(editingTarget.id, editingTarget.copy(hidden = !visible))
                    }
                )

                // Bottom bar: Remove slice (left) + Done pill (right)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .pieneBounceClickable(pressedScale = 0.94f) {
                                onRemoveSlice(editingTarget.id)
                                if (selectedIdx >= config.slices.size - 1) {
                                    selectedIdx = (config.slices.size - 2).coerceAtLeast(0)
                                }
                                editingSliceId = null
                            }
                            .padding(horizontal = 6.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = PieneIcons.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Remove slice",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Box(
                        modifier = Modifier
                            .pieneBounceClickable(pressedScale = 0.94f) { editingSliceId = null }
                            .clip(RoundedCornerShape(999.dp))
                            .background(MaterialTheme.colorScheme.primary)
                            .padding(horizontal = 24.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Done",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }
        }
    }

    if (showModesConfigSheet) {
        val ctx = LocalContext.current
        val availableModes by produceState<List<ModuleDataProvider.ModeInfo>>(
            initialValue = emptyList(),
            key1 = showModesConfigSheet,
            key2 = sheveryReady
        ) {
            value = withContext(Dispatchers.IO) {
                ModuleDataProvider.getAllAvailableModes(ctx)
            }
        }
        ModalBottomSheet(
            onDismissRequest = { showModesConfigSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Modes",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Toggle which Android modes appear in the Modes module.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (availableModes.isEmpty()) {
                    Text(
                        text = "Connect Shevery first to load your system modes.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        availableModes.forEach { mode ->
                            val isVisible = mode.id !in config.hiddenModeIds
                            PieneSwitchCardRow(
                                icon = if (mode.id == "modes_settings") PieneIcons.Tune else PieneIcons.Dnd,
                                title = mode.name,
                                subtitle = if (mode.isActive) "Currently active" else if (isVisible) "Shown in pie" else "Hidden",
                                checked = isVisible,
                                onCheckedChange = { show ->
                                    val updated = if (show) {
                                        config.hiddenModeIds - mode.id
                                    } else {
                                        config.hiddenModeIds + mode.id
                                    }
                                    onUpdateHiddenModes(updated)
                                }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showNowPlayingConfigSheet) {
        val np = config.nowPlaying
        ModalBottomSheet(
            onDismissRequest = { showNowPlayingConfigSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Now playing",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Push out through its slice for media controls, and past them to the seek bar.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                val existingNpIdx = config.slices.indexOfFirst {
                    it.kind == SliceKind.MODULE && it.module == ModuleType.NOW_PLAYING
                }
                val previewNpConfig = if (existingNpIdx >= 0) {
                    config
                } else {
                    config.copy(
                        slices = listOf(
                            PieSliceItem(
                                id = "preview_np",
                                kind = SliceKind.MODULE,
                                label = "Now playing",
                                module = ModuleType.NOW_PLAYING
                            )
                        )
                    )
                }
                PienePiePreviewCard(
                    config = previewNpConfig,
                    highlightedIndex = if (existingNpIdx >= 0) existingNpIdx else 0,
                    orientation = PiePreviewOrientation.BOTTOM_EDGE,
                    height = 206.dp,
                    autoExpandHighlighted = true
                )

                Text("Seek bar", style = MaterialTheme.typography.titleMedium)
                PieneSegmentedPills(
                    options = listOf(
                        PieneOption(NowPlayingSeekStyle.WAVY, PieneIcons.DragHandle, "Wavy", "A flexible line"),
                        PieneOption(NowPlayingSeekStyle.STRAIGHT, PieneIcons.ArrowForward, "Straight", "A clean line"),
                        PieneOption(NowPlayingSeekStyle.OFF, PieneIcons.Dnd, "Off", "Hide the seek bar")
                    ),
                    selected = np.seekStyle,
                    onSelect = { style -> onUpdateNowPlaying { it.copy(seekStyle = style) } }
                )

                Text("The cover", style = MaterialTheme.typography.titleMedium)
                PieneSegmentedPills(
                    options = listOf(
                        PieneOption(NowPlayingCoverMode.IN_CENTER, PieneIcons.Disc, "In the center", "Cover fills the slice"),
                        PieneOption(NowPlayingCoverMode.OFF, PieneIcons.Dnd, "Off", "No cover shown")
                    ),
                    selected = np.coverMode,
                    onSelect = { mode -> onUpdateNowPlaying { it.copy(coverMode = mode) } }
                )

                Text("The slice", style = MaterialTheme.typography.titleMedium)
                PieneSegmentedPills(
                    options = listOf(
                        PieneOption(NowPlayingSliceMode.COVER, PieneIcons.Disc, "The cover", "Show the track cover"),
                        PieneOption(NowPlayingSliceMode.ICON, PieneIcons.MusicNote, "Icon", "Show a media icon")
                    ),
                    selected = np.sliceMode,
                    onSelect = { mode -> onUpdateNowPlaying { it.copy(sliceMode = mode) } }
                )

                Spacer(Modifier.height(18.dp))
            }
        }
    }
}

enum class SliceSheetRequest { SLIDERS, RINGS }

@Composable
private fun SliceRowCard(
    slice: PieSliceItem,
    ringIconKey: String? = null,
    highlighted: Boolean,
    isDragging: Boolean,
    dragOffsetY: Float,
    shape: RoundedCornerShape,
    modifier: Modifier = Modifier,
    onSelect: () -> Unit,
    onDragStart: () -> Unit,
    onDragDelta: (Float) -> Unit,
    onDragEnd: () -> Unit,
    onEditRing: (() -> Unit)?
) {
    val context = LocalContext.current
    val active = highlighted || isDragging
    val bg by animateColorAsState(
        targetValue = if (active) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainer,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "sliceRowBg"
    )
    val titleColor by animateColorAsState(
        targetValue = if (active) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSurface,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "sliceTitle"
    )
    val subtitleColor by animateColorAsState(
        targetValue = if (active) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
        else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "sliceSub"
    )
    val handleColor by animateColorAsState(
        targetValue = if (active) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "sliceHandle"
    )

    val latestOnDragStart by rememberUpdatedState(onDragStart)
    val latestOnDragDelta by rememberUpdatedState(onDragDelta)
    val latestOnDragEnd by rememberUpdatedState(onDragEnd)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                translationY = dragOffsetY
                alpha = if (slice.hidden && !isDragging) 0.56f else 1f
                if (isDragging) {
                    scaleX = 1.02f
                    scaleY = 1.02f
                    shadowElevation = 14f
                }
            }
            .clip(shape)
            .background(bg)
            .clickable(enabled = !isDragging, onClick = onSelect)
            .pointerInput(slice.id) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { latestOnDragStart() },
                    onDragEnd = { latestOnDragEnd() },
                    onDragCancel = { latestOnDragEnd() },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        latestOnDragDelta(dragAmount.y)
                    }
                )
            }
            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if ((slice.kind == SliceKind.APP || slice.kind == SliceKind.SHORTCUT) && !slice.appPackage.isNullOrBlank()) {
            val drawable = remember(slice.appPackage) {
                AppAndShortcutRepository.loadAppIcon(context, slice.appPackage)
            }
            AppDrawableIcon(
                drawable = drawable,
                contentDescription = slice.label,
                modifier = Modifier.size(40.dp)
            )
        } else {
            PieneIconBadge(
                icon = sliceIcon(slice, ringIconKey),
                highlighted = active,
                size = 40.dp,
                roundedSquare = slice.kind == SliceKind.RING
            )
        }

        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = slice.label,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                color = titleColor
            )
            val displaySubtitle = when {
                slice.hidden && slice.subtitle.isNotBlank() -> "${slice.subtitle} · Hidden"
                slice.hidden -> "Hidden"
                else -> slice.subtitle
            }
            if (displaySubtitle.isNotBlank()) {
                Text(
                    text = displaySubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = subtitleColor
                )
            }
        }

        if (onEditRing != null) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .pieneBounceClickable(pressedScale = 0.9f, onClick = onEditRing),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = PieneIcons.Edit,
                    contentDescription = "Edit slice",
                    tint = handleColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Interactive drag-to-reorder handle (=)
        Box(
            modifier = Modifier
                .size(48.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .pointerInput(slice.id) {
                    detectDragGestures(
                        onDragStart = { latestOnDragStart() },
                        onDragEnd = { latestOnDragEnd() },
                        onDragCancel = { latestOnDragEnd() },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            latestOnDragDelta(dragAmount.y)
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = PieneIcons.DragHandle,
                contentDescription = "Reorder slice",
                tint = handleColor,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}
