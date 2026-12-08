package com.piene.app.ui.screens

import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.RectF
import android.graphics.drawable.Drawable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.piene.app.engine.AppAndShortcutRepository
import com.piene.app.model.CustomRing
import com.piene.app.model.PieneConfig
import com.piene.app.model.PieSliceItem
import com.piene.app.model.SliceKind
import com.piene.app.overlay.PieCanvasIcons
import com.piene.app.ui.components.AppDrawableIcon
import com.piene.app.ui.components.PieneIconBadge
import com.piene.app.ui.components.PieneIcons
import com.piene.app.ui.components.PieneSectionLabel
import com.piene.app.ui.components.pieneBounceClickable
import com.piene.app.ui.components.pieneGroupedItemShape
import com.piene.app.ui.components.sliceIcon
import androidx.compose.ui.graphics.vector.ImageVector
import kotlin.math.cos
import kotlin.math.sin

private const val MAX_RING_BUTTONS = 8

private fun ringIconByKey(key: String): ImageVector = when (key) {
    "apps" -> PieneIcons.Apps
    "bolt" -> PieneIcons.Bolt
    "compass" -> PieneIcons.Compass
    "music" -> PieneIcons.MusicNote
    "layers" -> PieneIcons.Layers
    "sparkles" -> PieneIcons.Sparkles
    "settings" -> PieneIcons.Settings
    else -> PieneIcons.Apps
}

private val RING_ICON_OPTIONS = listOf(
    "apps" to "Apps",
    "bolt" to "Actions",
    "compass" to "Explore",
    "music" to "Media",
    "layers" to "Tools",
    "sparkles" to "Favorites",
    "settings" to "System"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RingEditorScreen(
    ring: CustomRing,
    config: PieneConfig,
    sheveryReady: Boolean,
    isNewRing: Boolean = false,
    onBack: () -> Unit,
    onSave: (CustomRing) -> Unit,
    onDelete: () -> Unit,
    onRequestShevery: () -> Unit
) {
    var name by remember(ring.id) { mutableStateOf(ring.name) }
    var iconKey by remember(ring.id) { mutableStateOf(ring.iconKey) }
    var items by remember(ring.id) { mutableStateOf(ring.items) }
    var showIconMenu by remember { mutableStateOf(false) }
    var showAddButtonSheet by remember { mutableStateOf(false) }
    var selectedItemIdx by remember { mutableIntStateOf(-1) }
    var removeCandidate by remember { mutableStateOf<PieSliceItem?>(null) }

    fun persist(newName: String = name, newIcon: String = iconKey, newItems: List<PieSliceItem> = items) {
        onSave(
            ring.copy(
                name = newName.trim().ifBlank { "Ring" },
                iconKey = newIcon,
                items = newItems
            )
        )
    }

    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val itemSpacingPx = with(density) { 2.5.dp.toPx() }
    var draggingItemId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var measuredRowHeightPx by remember { mutableFloatStateOf(with(density) { 64.dp.toPx() }) }
    val latestItems by rememberUpdatedState(items)

    val handleDragDelta: (String, Float) -> Unit = { itemId, deltaY ->
        dragOffsetY += deltaY
        val stepPx = (measuredRowHeightPx + itemSpacingPx).coerceAtLeast(1f)
        val curIdx = latestItems.indexOfFirst { it.id == itemId }
        if (curIdx >= 0) {
            if (dragOffsetY > stepPx * 0.5f && curIdx < latestItems.lastIndex) {
                val mutable = latestItems.toMutableList()
                val moved = mutable.removeAt(curIdx)
                mutable.add(curIdx + 1, moved)
                items = mutable
                selectedItemIdx = curIdx + 1
                dragOffsetY -= stepPx
                persist(newItems = mutable)
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            } else if (dragOffsetY < -stepPx * 0.5f && curIdx > 0) {
                val mutable = latestItems.toMutableList()
                val moved = mutable.removeAt(curIdx)
                mutable.add(curIdx - 1, moved)
                items = mutable
                selectedItemIdx = curIdx - 1
                dragOffsetY += stepPx
                persist(newItems = mutable)
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
    }

    val totalGroupCount = items.size + 1

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(2.5.dp),
        userScrollEnabled = draggingItemId == null
    ) {
        // Top navigation row (Back arrow + optional Delete)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .pieneBounceClickable(pressedScale = 0.9f) {
                            persist()
                            onBack()
                        },
                    contentAlignment = Alignment.CenterStart
                ) {
                    Icon(
                        imageVector = PieneIcons.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(24.dp)
                    )
                }

                if (!isNewRing && config.rings.size > 1) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .pieneBounceClickable(pressedScale = 0.9f, onClick = onDelete),
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        Icon(
                            imageVector = PieneIcons.Delete,
                            contentDescription = "Delete ring",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        // Outlined Name + Icon Picker Pill (matching Screenshot 1!)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .border(
                        width = 1.2.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(18.dp)
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    val chevronRotation by animateFloatAsState(
                        targetValue = if (showIconMenu) 180f else 0f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        ),
                        label = "iconChevronRotation"
                    )
                    val triggerBg by animateColorAsState(
                        targetValue = if (showIconMenu) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                        label = "iconTriggerBg"
                    )
                    val triggerTint by animateColorAsState(
                        targetValue = if (showIconMenu) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurface,
                        label = "iconTriggerTint"
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(triggerBg)
                            .pieneBounceClickable(pressedScale = 0.94f) { showIconMenu = !showIconMenu }
                            .padding(start = 10.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = ringIconByKey(iconKey),
                            contentDescription = "Ring icon",
                            tint = triggerTint,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = PieneIcons.ExpandMore,
                            contentDescription = "Pick icon",
                            tint = triggerTint.copy(alpha = 0.78f),
                            modifier = Modifier
                                .size(18.dp)
                                .graphicsLayer { rotationZ = chevronRotation }
                        )
                    }

                    DropdownMenu(
                        expanded = showIconMenu,
                        onDismissRequest = { showIconMenu = false },
                        offset = DpOffset(0.dp, 8.dp),
                        shape = RoundedCornerShape(0.dp),
                        containerColor = Color.Transparent,
                        tonalElevation = 0.dp,
                        shadowElevation = 0.dp,
                        border = null
                    ) {
                        Column(
                            modifier = Modifier.width(210.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            RING_ICON_OPTIONS.forEachIndexed { idx, (key, label) ->
                                val isSelected = iconKey == key
                                val itemShape = pieneGroupedItemShape(idx, RING_ICON_OPTIONS.size)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(itemShape)
                                        .background(
                                            if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                            else MaterialTheme.colorScheme.surfaceContainerHigh
                                        )
                                        .border(
                                            width = 1.dp,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                                            shape = itemShape
                                        )
                                        .clickable {
                                            iconKey = key
                                            showIconMenu = false
                                            persist(newIcon = key)
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(11.dp))
                                            .background(
                                                if (isSelected) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.surfaceContainerHighest
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = ringIconByKey(key),
                                            contentDescription = null,
                                            tint = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (isSelected) {
                                        Icon(
                                            imageVector = PieneIcons.CheckCircle,
                                            contentDescription = "Selected",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .padding(horizontal = 8.dp)
                        .width(1.dp)
                        .height(28.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                )

                BasicTextField(
                    value = name,
                    onValueChange = { next ->
                        name = next
                        persist(newName = next)
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.headlineSmall.copy(
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.SemiBold
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
            Spacer(Modifier.height(14.dp))
        }

        // Live Ring Fan Preview Card
        item {
            RingFanPreviewCard(
                config = config,
                ringName = name,
                iconKey = iconKey,
                items = items,
                highlightedIndex = selectedItemIdx,
                onItemTap = { idx -> selectedItemIdx = idx }
            )
            Spacer(Modifier.height(6.dp))
        }

        // Buttons section header
        item {
            PieneSectionLabel(
                text = "Buttons",
                trailing = "${items.size} of $MAX_RING_BUTTONS"
            )
        }

        itemsIndexed(items, key = { _, item -> item.id }) { index, item ->
            val isDragging = draggingItemId == item.id
            val isHighlighted = index == selectedItemIdx
            val rowShape = if (isDragging) RoundedCornerShape(18.dp)
            else pieneGroupedItemShape(index, totalGroupCount)

            RingButtonRowCard(
                item = item,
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
                onTap = {
                    selectedItemIdx = index
                    removeCandidate = item
                },
                onDragStart = {
                    draggingItemId = item.id
                    dragOffsetY = 0f
                    selectedItemIdx = latestItems.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                },
                onDragDelta = { deltaY -> handleDragDelta(item.id, deltaY) },
                onDragEnd = {
                    draggingItemId = null
                    dragOffsetY = 0f
                }
            )
        }

        // + Add button (bottom cap of grouped list, unlocked!)
        item {
            val canAdd = items.size < MAX_RING_BUTTONS
            val addShape = pieneGroupedItemShape(items.size, totalGroupCount)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pieneBounceClickable(enabled = canAdd, pressedScale = 0.985f) {
                        showAddButtonSheet = true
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
                    tint = if (canAdd) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Add button",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (canAdd) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                )
            }
        }
    }

    if (showAddButtonSheet) {
        AddSliceBottomSheet(
            config = config,
            initialTab = AddSliceTab.APPS,
            sheveryReady = sheveryReady,
            allowRingsAndModules = false,
            spotsLeftOverride = (MAX_RING_BUTTONS - items.size).coerceAtLeast(0),
            onDismiss = { showAddButtonSheet = false },
            onPickSlice = { picked ->
                if (items.size < MAX_RING_BUTTONS) {
                    val updated = items + picked
                    items = updated
                    persist(newItems = updated)
                }
            },
            onRequestShevery = onRequestShevery
        )
    }

    removeCandidate?.let { target ->
        ModalBottomSheet(
            onDismissRequest = { removeCandidate = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
            contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(target.label, style = MaterialTheme.typography.titleLarge)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pieneBounceClickable {
                            val updated = items.filterNot { it.id == target.id }
                            items = updated
                            selectedItemIdx = -1
                            persist(newItems = updated)
                            removeCandidate = null
                        }
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.errorContainer)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(PieneIcons.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "Remove button",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun RingButtonRowCard(
    item: PieSliceItem,
    highlighted: Boolean,
    isDragging: Boolean,
    dragOffsetY: Float,
    shape: RoundedCornerShape,
    modifier: Modifier = Modifier,
    onTap: () -> Unit,
    onDragStart: () -> Unit,
    onDragDelta: (Float) -> Unit,
    onDragEnd: () -> Unit
) {
    val context = LocalContext.current
    val active = highlighted || isDragging
    val bg by animateColorAsState(
        targetValue = if (active) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainer,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "ringBtnBg"
    )
    val titleColor by animateColorAsState(
        targetValue = if (active) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSurface,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "ringBtnTitle"
    )
    val subColor by animateColorAsState(
        targetValue = if (active) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
        else MaterialTheme.colorScheme.primary.copy(alpha = 0.75f),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "ringBtnSub"
    )
    val handleColor by animateColorAsState(
        targetValue = if (active) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "ringBtnHandle"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                translationY = dragOffsetY
                if (isDragging) {
                    scaleX = 1.02f
                    scaleY = 1.02f
                    shadowElevation = 14f
                }
            }
            .clip(shape)
            .background(bg)
            .clickable(onClick = onTap)
            .pointerInput(item.id) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { onDragStart() },
                    onDragEnd = { onDragEnd() },
                    onDragCancel = { onDragEnd() },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        onDragDelta(dragAmount.y)
                    }
                )
            }
            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if ((item.kind == SliceKind.APP || item.kind == SliceKind.SHORTCUT) && !item.appPackage.isNullOrBlank()) {
            val drawable = remember(item.appPackage) {
                AppAndShortcutRepository.loadAppIcon(context, item.appPackage)
            }
            AppDrawableIcon(
                drawable = drawable,
                contentDescription = item.label,
                modifier = Modifier.size(40.dp)
            )
        } else {
            PieneIconBadge(
                icon = sliceIcon(item),
                highlighted = active,
                size = 40.dp
            )
        }

        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.label,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                color = titleColor
            )
            if (item.subtitle.isNotBlank()) {
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = subColor
                )
            }
        }

        Box(
            modifier = Modifier
                .size(width = 40.dp, height = 38.dp)
                .pointerInput(item.id) {
                    detectDragGestures(
                        onDragStart = { onDragStart() },
                        onDragEnd = { onDragEnd() },
                        onDragCancel = { onDragEnd() },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            onDragDelta(dragAmount.y)
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = PieneIcons.DragHandle,
                contentDescription = "Reorder button",
                tint = handleColor,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun RingFanPreviewCard(
    config: PieneConfig,
    ringName: String,
    iconKey: String,
    items: List<PieSliceItem>,
    highlightedIndex: Int,
    onItemTap: (Int) -> Unit = {}
) {
    val context = LocalContext.current
    val activeTheme = config.look.activeTheme
    val isSolidMerged = activeTheme == com.piene.app.model.PieThemeId.SOLID
    val cust = config.look.currentCustomization()
    val primaryArgb = MaterialTheme.colorScheme.primary.toArgb()
    val onPrimaryArgb = MaterialTheme.colorScheme.onPrimary.toArgb()
    val surfaceArgb = MaterialTheme.colorScheme.surfaceContainerHigh.toArgb()
    val onSurfaceArgb = MaterialTheme.colorScheme.onSurface.toArgb()

    val colors = remember(activeTheme, cust.colorStyle, primaryArgb, onPrimaryArgb, surfaceArgb, onSurfaceArgb) {
        com.piene.app.overlay.PieMenuGeometry.resolvePieColors(
            style = cust.colorStyle,
            accentColor = primaryArgb,
            onAccentColor = onPrimaryArgb,
            surfaceColor = surfaceArgb,
            onSurfaceColor = onSurfaceArgb,
            theme = activeTheme
        )
    }
    val tooltipLabel = items.getOrNull(highlightedIndex)?.label ?: ringName.ifBlank { null }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(218.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.surfaceContainer,
                        MaterialTheme.colorScheme.surfaceContainerLowest
                    )
                )
            )
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(items, isSolidMerged, cust.sliceGapDp) {
                    detectTapGestures { offset ->
                        if (items.isEmpty()) return@detectTapGestures
                        val cx = size.width * 0.50f
                        val cy = size.height
                        val parentOuterR = size.height * 0.50f
                        val fanInnerR = parentOuterR + 7.dp.toPx()
                        val fanOuterR = fanInnerR + 40.dp.toPx()
                        val dx = offset.x - cx
                        val dy = offset.y - cy
                        val dist = kotlin.math.hypot(dx, dy)
                        if (dist in (fanInnerR - 8.dp.toPx())..(fanOuterR + 12.dp.toPx())) {
                            val relDeg = Math.toDegrees(kotlin.math.atan2((-dx).toDouble(), (-dy).toDouble())).toFloat()
                            val gapDeg = if (isSolidMerged) 0f else {
                                com.piene.app.overlay.PieMenuGeometry.computeSliceGapDeg(false, cust.sliceGapDp).coerceAtMost(4.5f)
                            }
                            val maxSpan = if (items.size <= 3) 66f else if (items.size <= 5) 100f else 132f
                            val perDeg = (18.5f).coerceAtMost((maxSpan / items.size) - gapDeg).coerceAtLeast(13.5f)
                            val totalSpan = items.size * perDeg + (items.size - 1) * gapDeg
                            val startRel = -totalSpan / 2f
                            val idx = ((relDeg - startRel) / (perDeg + gapDeg)).toInt()
                            if (idx in items.indices) onItemTap(idx)
                        }
                    }
                }
        ) {
            val nc: AndroidCanvas = drawContext.canvas.nativeCanvas
            val cx = size.width * 0.50f
            val cy = size.height
            val parentInnerR = size.height * 0.24f
            val parentOuterR = size.height * 0.50f
            val parentMidAngle = -90f
            val parentHalfSweep = 16.5f
            val unitPx = (parentOuterR / 145f).coerceAtLeast(0.5f)

            if (cust.dimPercent > 0) {
                val dimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    color = android.graphics.Color.argb(((cust.dimPercent / 100f) * 200f).toInt().coerceIn(0, 200), 8, 5, 4)
                }
                nc.drawRect(0f, 0f, size.width, size.height, dimPaint)
            }

            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
            com.piene.app.overlay.PieMenuGeometry.applyShadow(fillPaint, cust.shadowPercent, cust.shadowSoftnessPercent, unitPx)
            val bevelPaint = if (cust.bevelEnabled) {
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    color = android.graphics.Color.argb(72, 255, 255, 255)
                    strokeWidth = (1.15f * unitPx).coerceAtLeast(0.8f)
                }
            } else null

            // 1. Active parent ring wedge
            val parentPath = com.piene.app.overlay.PieMenuGeometry.buildRoundedAnnularSector(
                cx = cx,
                cy = cy,
                innerR = parentInnerR,
                outerR = parentOuterR,
                startAngleDeg = parentMidAngle - parentHalfSweep,
                sweepAngleDeg = parentHalfSweep * 2f,
                cornerRadius = (cust.cornerRadiusDp * unitPx).coerceAtLeast(6.dp.toPx())
            )
            fillPaint.color = colors.active
            nc.drawPath(parentPath, fillPaint)
            if (bevelPaint != null) nc.drawPath(parentPath, bevelPaint)

            val parentIconR = com.piene.app.overlay.PieMenuGeometry.centroidRadius(parentInnerR, parentOuterR, parentHalfSweep * 2f)
            val parentRad = Math.toRadians(parentMidAngle.toDouble())
            PieCanvasIcons.drawSliceIcon(
                context = context,
                canvas = nc,
                slice = PieSliceItem(kind = SliceKind.RING, label = ringName, ringId = iconKey),
                cx = cx + cos(parentRad).toFloat() * parentIconR,
                cy = cy + sin(parentRad).toFloat() * parentIconR,
                sizePx = (cust.iconSizeDp * unitPx).coerceIn(14.dp.toPx(), 24.dp.toPx()),
                tintColor = colors.onActive,
                ringIconKey = iconKey
            )

            // 2. Curved fan of button wedges around the parent (hovered tile pops on top!)
            val count = items.size
            if (count > 0) {
                val fanInnerR = parentOuterR + 7.dp.toPx()
                val fanOuterR = fanInnerR + 40.dp.toPx()
                val gapDeg = if (isSolidMerged) 0f else {
                    com.piene.app.overlay.PieMenuGeometry.computeSliceGapDeg(false, cust.sliceGapDp).coerceAtMost(4.5f)
                }
                val maxSpan = if (count <= 3) 66f else if (count <= 5) 100f else 132f
                val perDeg = (18.5f).coerceAtMost((maxSpan / count) - gapDeg).coerceAtLeast(13.5f)
                val totalSpan = count * perDeg + (count - 1) * gapDeg
                val startDeg = parentMidAngle - totalSpan / 2f
                val fanCorner = (cust.cornerRadiusDp.coerceAtMost(24) * unitPx).coerceAtLeast(5.dp.toPx())
                val fanEdgeCorner = fanCorner * 1.45f

                if (isSolidMerged) {
                    val solidPath = com.piene.app.overlay.PieMenuGeometry.buildRoundedAnnularSector(
                        cx = cx,
                        cy = cy,
                        innerR = fanInnerR,
                        outerR = fanOuterR,
                        startAngleDeg = startDeg,
                        sweepAngleDeg = totalSpan,
                        cornerRadius = (fanCorner * 1.45f).coerceAtLeast(7.dp.toPx())
                    )
                    fillPaint.color = colors.idle
                    nc.drawPath(solidPath, fillPaint)
                    if (bevelPaint != null) nc.drawPath(solidPath, bevelPaint)
                }

                val startRel = -totalSpan / 2f
                val drawOrder = items.indices.sortedBy { if (it == highlightedIndex) 1 else 0 }
                drawOrder.forEach { idx ->
                    val item = items[idx]
                    val isSelected = idx == highlightedIndex
                    val nudge = if (!isSolidMerged && highlightedIndex in items.indices && !isSelected) {
                        if (idx < highlightedIndex) -1.8f else 1.8f
                    } else 0f
                    val relCenter = startRel + idx * (perDeg + gapDeg) + perDeg / 2f + nudge
                    val segCenter = parentMidAngle - relCenter
                    val effSweep = perDeg + if (isSelected) 3.4f else 0f
                    val effInner = fanInnerR - if (isSelected) 2.dp.toPx() else 0f
                    val effOuter = fanOuterR + if (isSelected) 7.dp.toPx() else 0f

                    if (!isSolidMerged || isSelected) {
                        val tilePath = com.piene.app.overlay.PieMenuGeometry.buildRoundedAnnularSector(
                            cx = cx,
                            cy = cy,
                            innerR = effInner,
                            outerR = effOuter,
                            startAngleDeg = segCenter - effSweep / 2f,
                            sweepAngleDeg = effSweep,
                            cornerRadius = fanCorner,
                            startEdgeCornerRadius = if (idx == items.lastIndex) fanEdgeCorner else fanCorner,
                            endEdgeCornerRadius = if (idx == 0) fanEdgeCorner else fanCorner
                        )
                        fillPaint.color = if (isSelected) colors.active else colors.idle
                        nc.drawPath(tilePath, fillPaint)
                        if (bevelPaint != null) nc.drawPath(tilePath, bevelPaint)
                    }

                    val midR = com.piene.app.overlay.PieMenuGeometry.centroidRadius(effInner, effOuter, effSweep)
                    val rad = Math.toRadians(segCenter.toDouble())
                    PieCanvasIcons.drawSliceIcon(
                        context = context,
                        canvas = nc,
                        slice = item,
                        cx = cx + cos(rad).toFloat() * midR,
                        cy = cy + sin(rad).toFloat() * midR,
                        sizePx = ((cust.iconSizeDp * (if (isSelected) 1.04f else 0.88f)) * unitPx).coerceIn(14.dp.toPx(), 26.dp.toPx()),
                        tintColor = if (isSelected) colors.onActive else colors.onIdle
                    )
                }
            }
        }

        if (!tooltipLabel.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 9.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(androidx.compose.ui.graphics.Color(0xFFFFFCFA))
                    .padding(horizontal = 14.dp, vertical = 5.dp)
            ) {
                Text(
                    text = tooltipLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = androidx.compose.ui.graphics.Color(0xFF1E120E)
                )
            }
        }
    }
}

private fun buildFanSectorPath(
    cx: Float,
    cy: Float,
    innerR: Float,
    outerR: Float,
    startDeg: Float,
    sweepDeg: Float,
    cornerR: Float
): AndroidPath {
    val path = AndroidPath()
    val endDeg = startDeg + sweepDeg
    val rCorner = cornerR.coerceAtMost((outerR - innerR) * 0.42f)
    val angOuter = Math.toDegrees((rCorner / outerR).toDouble()).toFloat().coerceAtMost(sweepDeg * 0.35f)
    val angInner = Math.toDegrees((rCorner / innerR).toDouble()).toFloat().coerceAtMost(sweepDeg * 0.35f)

    fun pt(r: Float, deg: Float): Pair<Float, Float> {
        val rad = Math.toRadians(deg.toDouble())
        return cx + cos(rad).toFloat() * r to cy + sin(rad).toFloat() * r
    }

    val outerRect = RectF(cx - outerR, cy - outerR, cx + outerR, cy + outerR)
    val innerRect = RectF(cx - innerR, cy - innerR, cx + innerR, cy + innerR)

    val (s1x, s1y) = pt(innerR + rCorner, startDeg)
    val (o1x, o1y) = pt(outerR - rCorner, startDeg)
    val (oc1x, oc1y) = pt(outerR, startDeg)
    val (o2x, o2y) = pt(outerR, startDeg + angOuter)

    val (oc2x, oc2y) = pt(outerR, endDeg)
    val (e1x, e1y) = pt(outerR - rCorner, endDeg)
    val (e2x, e2y) = pt(innerR + rCorner, endDeg)
    val (ic2x, ic2y) = pt(innerR, endDeg)
    val (i1x, i1y) = pt(innerR, endDeg - angInner)
    val (ic1x, ic1y) = pt(innerR, startDeg)

    path.moveTo(s1x, s1y)
    path.lineTo(o1x, o1y)
    path.quadTo(oc1x, oc1y, o2x, o2y)
    path.arcTo(outerRect, startDeg + angOuter, (sweepDeg - 2f * angOuter).coerceAtLeast(0.5f), false)
    path.quadTo(oc2x, oc2y, e1x, e1y)
    path.lineTo(e2x, e2y)
    path.quadTo(ic2x, ic2y, i1x, i1y)
    path.arcTo(innerRect, endDeg - angInner, -(sweepDeg - 2f * angInner).coerceAtLeast(0.5f), false)
    path.quadTo(ic1x, ic1y, s1x, s1y)
    path.close()
    return path
}
