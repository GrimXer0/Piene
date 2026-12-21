package com.piene.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.piene.app.engine.AppAndShortcutRepository
import com.piene.app.engine.AppShortcutGroup
import com.piene.app.engine.InstalledAppInfo
import com.piene.app.extension.PieneSmartBridge
import com.piene.app.model.ActionCategory
import com.piene.app.model.BuiltInAction
import com.piene.app.model.CustomRing
import com.piene.app.model.ModuleType
import com.piene.app.model.PieneConfig
import com.piene.app.model.PieSliceItem
import com.piene.app.model.SliceKind
import com.piene.app.ui.components.AppDrawableIcon
import com.piene.app.ui.components.PieneIconBadge
import com.piene.app.ui.components.PieneIcons
import com.piene.app.ui.components.actionIcon
import com.piene.app.ui.components.moduleIcon
import com.piene.app.ui.components.ringIcon
import com.piene.app.ui.components.ringIconForKey
import com.piene.app.ui.components.sliceIcon

enum class AddSliceTab(val label: String, val icon: ImageVector) {
    ACTIONS("Actions", PieneIcons.Bolt),
    MODULES("Modules", PieneIcons.GridView),
    RINGS("Rings", PieneIcons.Donut),
    APPS("Apps", PieneIcons.Apps),
    SHORTCUTS("Shortcuts", PieneIcons.Shortcut),
    SMART("Smart", PieneIcons.Sparkles)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddSliceBottomSheet(
    config: PieneConfig,
    initialTab: AddSliceTab = AddSliceTab.ACTIONS,
    sheveryReady: Boolean,
    allowRingsAndModules: Boolean = true,
    spotsLeftOverride: Int? = null,
    onDismiss: () -> Unit,
    onPickSlice: (PieSliceItem) -> Unit,
    onEditRing: ((CustomRing) -> Unit)? = null,
    onCreateNewRing: (() -> Unit)? = null,
    onRequestShevery: () -> Unit
) {
    val context = LocalContext.current
    val smartInstalled = remember(context) { PieneSmartBridge.isSmartInstalled(context) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember {
        mutableStateOf(
            if (initialTab == AddSliceTab.SMART && !smartInstalled) AddSliceTab.ACTIONS else initialTab
        )
    }
    var searchQuery by remember { mutableStateOf("") }
    var smartTriggerName by remember { mutableStateOf("") }
    var smartIconKey by remember { mutableStateOf("bolt") }

    var installedApps by remember { mutableStateOf<List<InstalledAppInfo>?>(null) }
    var shortcutGroups by remember { mutableStateOf<List<AppShortcutGroup>?>(null) }
    val expandedShortcutApps = remember { mutableStateMapOf<String, Boolean>() }

    LaunchedEffect(selectedTab) {
        if (selectedTab == AddSliceTab.APPS && installedApps == null) {
            installedApps = AppAndShortcutRepository.getInstalledApps(context)
        }
        if (selectedTab == AddSliceTab.SHORTCUTS && shortcutGroups == null) {
            shortcutGroups = AppAndShortcutRepository.getAppShortcutGroups(context)
        }
    }

    val spotsLeft = spotsLeftOverride ?: (PieneConfig.MAX_SLICES - config.slices.size).coerceAtLeast(0)
    val inPieActions = remember(config.slices) { config.slices.mapNotNull { it.action }.toSet() }
    val inPieRings = remember(config.slices) { config.slices.mapNotNull { it.ringId }.toSet() }

    val availableTabs = remember(allowRingsAndModules, smartInstalled) {
        val base = if (allowRingsAndModules) {
            listOf(AddSliceTab.ACTIONS, AddSliceTab.MODULES, AddSliceTab.RINGS, AddSliceTab.APPS, AddSliceTab.SHORTCUTS)
        } else {
            listOf(AddSliceTab.ACTIONS, AddSliceTab.APPS, AddSliceTab.SHORTCUTS)
        }
        if (smartInstalled) base + AddSliceTab.SMART else base
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
    ) {
        val wellColor = lerp(MaterialTheme.colorScheme.surfaceContainer, Color.Black, 0.10f)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
        ) {
            Text(
                text = "Add a slice",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Pick what the new slice does · $spotsLeft ${if (spotsLeft == 1) "spot" else "spots"} left",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(12.dp))

            // Search bar (matching Screenshots 1, 2, 10)
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search actions, apps and rings") },
                leadingIcon = { Icon(PieneIcons.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = wellColor,
                    unfocusedContainerColor = wellColor,
                    focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                    unfocusedBorderColor = Color.Transparent
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(12.dp))

            // Horizontal filter chips (Actions, Modules, Rings, Apps, Shortcuts — matching Screenshot 1, 2, 10!)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .draggable(
                        orientation = Orientation.Vertical,
                        state = rememberDraggableState { }
                    )
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                availableTabs.forEach { tab ->
                    val selected = selectedTab == tab
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary
                                else wellColor
                            )
                            .clickable { selectedTab = tab }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = null,
                            tint = if (selected) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            val q = searchQuery.trim().lowercase()
            val listState = rememberLazyListState()
            val sheetScrollGuard = remember(listState) {
                object : NestedScrollConnection {
                    private var allowDismissOnThisGesture = false

                    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                        if (source == NestedScrollSource.UserInput && available.y > 0f) {
                            // Only allow downward drag to reach the sheet when already at the very top
                            val atTop = listState.firstVisibleItemIndex == 0 &&
                                listState.firstVisibleItemScrollOffset == 0
                            allowDismissOnThisGesture = atTop
                        } else if (available.y < 0f) {
                            allowDismissOnThisGesture = false
                        }
                        return Offset.Zero
                    }

                    override fun onPostScroll(
                        consumed: Offset,
                        available: Offset,
                        source: NestedScrollSource
                    ): Offset {
                        if (available.y > 0f && (!allowDismissOnThisGesture || source != NestedScrollSource.UserInput)) {
                            return Offset(0f, available.y)
                        }
                        return Offset.Zero
                    }

                    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                        if (available.y > 0f && !allowDismissOnThisGesture) {
                            return Velocity(0f, available.y)
                        }
                        return Velocity.Zero
                    }
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .nestedScroll(sheetScrollGuard),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (selectedTab) {
                    AddSliceTab.ACTIONS -> {
                        val allActions = BuiltInAction.entries.filter { act ->
                            q.isBlank() || act.title.lowercase().contains(q) || act.description.lowercase().contains(q)
                        }

                        if (q.isBlank()) {
                            // Suggested 2-column grid (matching Screenshot 8!)
                            val suggested = allActions.filter { it.suggested }
                            item {
                                Text(
                                    text = "Suggested",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
                                )
                            }
                            val pairs = suggested.chunked(2)
                            items(pairs) { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    pair.forEach { act ->
                                        val alreadyIn = act in inPieActions
                                        SuggestedActionGridItem(
                                            action = act,
                                            alreadyIn = alreadyIn,
                                            enabled = spotsLeft > 0 && !alreadyIn,
                                            onClick = {
                                                onPickSlice(
                                                    PieSliceItem(
                                                        kind = SliceKind.ACTION,
                                                        label = act.title,
                                                        subtitle = act.category.label,
                                                        action = act
                                                    )
                                                )
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }

                        // Categorized action rows with Needs Shevery badge pill!
                        ActionCategory.entries.forEach { category ->
                            val catActions = allActions.filter { it.category == category }
                            if (catActions.isNotEmpty()) {
                                item {
                                    Text(
                                        text = category.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(top = 10.dp, bottom = 2.dp)
                                    )
                                }
                                items(catActions, key = { it.name }) { act ->
                                    val alreadyIn = act in inPieActions
                                    ActionPickerRow(
                                        action = act,
                                        alreadyIn = alreadyIn,
                                        sheveryReady = sheveryReady,
                                        canAdd = spotsLeft > 0 && !alreadyIn,
                                        onClick = {
                                            if (act.needsShevery && !sheveryReady) {
                                                onRequestShevery()
                                            }
                                            if (spotsLeft > 0 && !alreadyIn) {
                                                onPickSlice(
                                                    PieSliceItem(
                                                        kind = SliceKind.ACTION,
                                                        label = act.title,
                                                        subtitle = if (act.needsShevery) "Shevery" else act.category.label,
                                                        action = act
                                                    )
                                                )
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }

                    AddSliceTab.MODULES -> {
                        val mods = ModuleType.entries.filter {
                            q.isBlank() || it.title.lowercase().contains(q) || it.description.lowercase().contains(q)
                        }
                        items(mods, key = { it.name }) { mod ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .clickable(enabled = spotsLeft > 0) {
                                        onPickSlice(
                                            PieSliceItem(
                                                kind = SliceKind.MODULE,
                                                label = mod.title,
                                                subtitle = "Module",
                                                module = mod
                                            )
                                        )
                                    }
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PieneIconBadge(icon = moduleIcon(mod), size = 42.dp)
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(mod.title, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        mod.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    AddSliceTab.RINGS -> {
                        val rings = config.rings.filter {
                            q.isBlank() || it.name.lowercase().contains(q)
                        }
                        items(rings, key = { it.id }) { ring ->
                            val alreadyIn = ring.id in inPieRings
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .alpha(if (alreadyIn) 0.55f else 1f)
                                    .clickable(enabled = spotsLeft > 0 && !alreadyIn) {
                                        onPickSlice(
                                            PieSliceItem(
                                                kind = SliceKind.RING,
                                                label = ring.name,
                                                subtitle = "Ring · ${ring.items.size} buttons",
                                                ringId = ring.id
                                            )
                                        )
                                    }
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PieneIconBadge(icon = ringIcon(ring.iconKey), size = 42.dp)
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(ring.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        if (alreadyIn) "In your pie" else "A ring with ${ring.items.size} buttons",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (onEditRing != null) {
                                    IconButton(onClick = { onEditRing(ring) }) {
                                        Icon(
                                            imageVector = PieneIcons.Edit,
                                            contentDescription = "Edit ring",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        if (onCreateNewRing != null) {
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainer)
                                        .clickable(onClick = onCreateNewRing)
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    PieneIconBadge(icon = PieneIcons.Add, size = 42.dp)
                                    Spacer(Modifier.width(14.dp))
                                    Column {
                                        Text("New ring", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "Make your own group of buttons",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    AddSliceTab.APPS -> {
                        val apps = installedApps
                        if (apps == null) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(32.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator()
                                }
                            }
                        } else {
                            val filtered = apps.filter {
                                q.isBlank() || it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
                            }
                            items(filtered, key = { it.packageName }) { app ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainer)
                                        .clickable(enabled = spotsLeft > 0) {
                                            onPickSlice(
                                                PieSliceItem(
                                                    kind = SliceKind.APP,
                                                    label = app.label,
                                                    subtitle = "App",
                                                    appPackage = app.packageName
                                                )
                                            )
                                            onDismiss()
                                        }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AppDrawableIcon(drawable = app.icon, contentDescription = app.label)
                                    Spacer(Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(app.label, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            app.packageName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // App Shortcuts accordion grouped by App (matching the user's extra screenshot!)
                    AddSliceTab.SHORTCUTS -> {
                        val groups = shortcutGroups
                        if (groups == null) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(32.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator()
                                }
                            }
                        } else {
                            val filteredGroups = groups.mapNotNull { g ->
                                if (q.isBlank()) g
                                else if (g.appLabel.lowercase().contains(q)) g
                                else {
                                    val matched = g.shortcuts.filter {
                                        it.displayLabel.lowercase().contains(q)
                                    }
                                    if (matched.isNotEmpty()) g.copy(shortcuts = matched) else null
                                }
                            }
                            if (filteredGroups.isEmpty()) {
                                item {
                                    Text(
                                        text = "No app shortcuts found matching \"$searchQuery\"",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(20.dp)
                                    )
                                }
                            } else {
                                items(filteredGroups, key = { it.packageName }) { group ->
                                    val isExpanded = expandedShortcutApps[group.packageName] == true || q.isNotBlank()
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        // Parent App Accordion Header
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(18.dp))
                                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                                .clickable {
                                                    expandedShortcutApps[group.packageName] = !isExpanded
                                                }
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            AppDrawableIcon(
                                                drawable = group.appIcon,
                                                contentDescription = group.appLabel,
                                                modifier = Modifier.size(40.dp)
                                            )
                                            Spacer(Modifier.width(14.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = group.appLabel,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = "${group.shortcuts.size} ${if (group.shortcuts.size == 1) "shortcut" else "shortcuts"}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Icon(
                                                imageVector = if (isExpanded) PieneIcons.ExpandLess else PieneIcons.ExpandMore,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        // Expanded shortcut child items (matching Camera -> Selfie / Video!)
                                        if (isExpanded) {
                                            group.shortcuts.forEach { sc ->
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(16.dp))
                                                        .background(wellColor)
                                                        .clickable(enabled = spotsLeft > 0) {
                                                            onPickSlice(
                                                                PieSliceItem(
                                                                    kind = SliceKind.SHORTCUT,
                                                                    label = sc.displayLabel,
                                                                    subtitle = "${group.appLabel} shortcut",
                                                                    appPackage = sc.packageName,
                                                                    shortcutId = sc.id,
                                                                    shortcutIntentUri = sc.intentUri
                                                                )
                                                            )
                                                        }
                                                        .padding(horizontal = 16.dp, vertical = 11.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    AppDrawableIcon(
                                                        drawable = sc.icon ?: group.appIcon,
                                                        contentDescription = sc.displayLabel,
                                                        modifier = Modifier.size(36.dp),
                                                        fallbackIcon = PieneIcons.Shortcut
                                                    )
                                                    Spacer(Modifier.width(14.dp))
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = sc.displayLabel,
                                                            style = MaterialTheme.typography.titleMedium,
                                                            color = MaterialTheme.colorScheme.onSurface
                                                        )
                                                        Text(
                                                            text = "${group.appLabel} shortcut",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    AddSliceTab.SMART -> {
                        val iconChoices = listOf(
                            "bolt", "sparkles", "home", "light", "moon",
                            "car", "music", "wifi", "alarm", "heart", "settings"
                        )
                        val presetNames = listOf("Lights", "Bedtime", "Focus", "Movie mode", "Desk", "Car")
                        val existingTriggers = buildList {
                            config.slices.filter { it.kind == SliceKind.SMART_TRIGGER }.forEach { add(it) }
                            config.rings.forEach { r ->
                                r.items.filter { it.kind == SliceKind.SMART_TRIGGER }.forEach { add(it) }
                            }
                        }.distinctBy { (it.smartTriggerId ?: it.label).lowercase() }

                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "Create Smart Trigger slice",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Tapping this slice fires a trigger inside Smart (Add-ons → Piene → Custom Trigger Slice). Smart can also light it up on/off.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                OutlinedTextField(
                                    value = smartTriggerName,
                                    onValueChange = { if (it.length <= 32) smartTriggerName = it },
                                    placeholder = { Text("Trigger name (e.g. Desk lights)") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = wellColor,
                                        unfocusedContainerColor = wellColor,
                                        focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                                        unfocusedBorderColor = Color.Transparent
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                // Quick preset name chips
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    presetNames.forEach { preset ->
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(wellColor)
                                                .clickable { smartTriggerName = preset }
                                                .padding(horizontal = 12.dp, vertical = 7.dp)
                                        ) {
                                            Text(
                                                text = preset,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                // Icon selector row
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    iconChoices.forEach { key ->
                                        val isPicked = smartIconKey == key
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(
                                                    if (isPicked) MaterialTheme.colorScheme.primary
                                                    else wellColor
                                                )
                                                .clickable { smartIconKey = key },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = ringIconForKey(key),
                                                contentDescription = key,
                                                tint = if (isPicked) MaterialTheme.colorScheme.onPrimary
                                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }

                                val cleanName = smartTriggerName.trim()
                                Button(
                                    onClick = {
                                        val slug = cleanName.lowercase()
                                            .replace(Regex("[^a-z0-9]+"), "_")
                                            .trim('_')
                                            .ifBlank { "trigger_${System.currentTimeMillis() % 10000}" }
                                        onPickSlice(
                                            PieSliceItem(
                                                kind = SliceKind.SMART_TRIGGER,
                                                label = cleanName,
                                                subtitle = "Smart trigger",
                                                smartTriggerId = slug,
                                                smartIconKey = smartIconKey
                                            )
                                        )
                                        smartTriggerName = ""
                                    },
                                    enabled = cleanName.isNotBlank() && spotsLeft > 0,
                                    shape = RoundedCornerShape(999.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(
                                        imageVector = PieneIcons.Sparkles,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Add Smart Trigger")
                                }
                            }
                        }

                        if (existingTriggers.isNotEmpty()) {
                            item {
                                Text(
                                    text = "YOUR SMART TRIGGERS",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 8.dp, bottom = 2.dp, start = 4.dp)
                                )
                            }
                            items(existingTriggers, key = { "existing_smart_${it.smartTriggerId ?: it.id}" }) { existing ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainer)
                                        .clickable(enabled = spotsLeft > 0) {
                                            onPickSlice(
                                                PieSliceItem(
                                                    kind = SliceKind.SMART_TRIGGER,
                                                    label = existing.label,
                                                    subtitle = "Smart trigger",
                                                    smartTriggerId = existing.smartTriggerId ?: existing.id,
                                                    smartIconKey = existing.smartIconKey ?: "bolt"
                                                )
                                            )
                                        }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    PieneIconBadge(
                                        icon = ringIconForKey(existing.smartIconKey ?: "bolt"),
                                        size = 40.dp
                                    )
                                    Spacer(Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = existing.label,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Smart trigger · ${existing.smartTriggerId ?: existing.id}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SuggestedActionGridItem(
    action: BuiltInAction,
    alreadyIn: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .alpha(if (alreadyIn) 0.5f else 1f)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PieneIconBadge(icon = actionIcon(action), size = 36.dp)
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = action.title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (alreadyIn) "In your pie" else action.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ActionPickerRow(
    action: BuiltInAction,
    alreadyIn: Boolean,
    sheveryReady: Boolean,
    canAdd: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .alpha(if (alreadyIn) 0.52f else 1f)
            .clickable(enabled = canAdd || (action.needsShevery && !sheveryReady), onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PieneIconBadge(icon = actionIcon(action), size = 40.dp)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = action.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = if (alreadyIn) "In your pie" else action.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (action.needsShevery && !sheveryReady) {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(MaterialTheme.colorScheme.errorContainer)
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = PieneIcons.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = "Needs Shevery",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RingEditorBottomSheet(
    ring: CustomRing,
    config: PieneConfig,
    sheveryReady: Boolean,
    isNewRing: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (CustomRing, Boolean) -> Unit,
    onDelete: () -> Unit,
    onRequestShevery: () -> Unit
) {
    val context = LocalContext.current
    var name by remember(ring.id) { mutableStateOf(ring.name) }
    var iconKey by remember(ring.id) { mutableStateOf(ring.iconKey) }
    var items by remember(ring.id) { mutableStateOf(ring.items) }
    var addToPie by remember(ring.id) { mutableStateOf(isNewRing && config.slices.size < PieneConfig.MAX_SLICES) }
    var showItemPicker by remember { mutableStateOf(false) }

    val iconChoices = listOf(
        "apps" to "Grid",
        "navigation" to "Compass",
        "media" to "Media",
        "bolt" to "Actions",
        "shortcut" to "Shortcuts",
        "calendar" to "Calendar",
        "search" to "Search",
        "home" to "Home"
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        val wellColor = lerp(MaterialTheme.colorScheme.surfaceContainer, Color.Black, 0.10f)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(if (isNewRing) "New ring" else "Edit ring", style = MaterialTheme.typography.headlineMedium)
                if (!isNewRing) {
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = PieneIcons.Delete,
                            contentDescription = "Delete ring",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Ring name") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            // Live preview card matching active pie theme & look settings
            if (items.isNotEmpty()) {
                val activeTheme = config.look.activeTheme
                val isSolidMerged = activeTheme == com.piene.app.model.PieThemeId.SOLID
                val cust = config.look.currentCustomization()
                val surfaceArgb = MaterialTheme.colorScheme.surfaceContainerHigh.toArgb()
                val colors = com.piene.app.overlay.PieMenuGeometry.resolvePieColors(
                    style = cust.colorStyle,
                    accentColor = MaterialTheme.colorScheme.primary.toArgb(),
                    onAccentColor = MaterialTheme.colorScheme.onPrimary.toArgb(),
                    surfaceColor = surfaceArgb,
                    onSurfaceColor = MaterialTheme.colorScheme.onSurface.toArgb(),
                    theme = activeTheme
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(172.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            androidx.compose.ui.graphics.Brush.verticalGradient(
                                listOf(
                                    MaterialTheme.colorScheme.surfaceContainer,
                                    MaterialTheme.colorScheme.surfaceContainerLowest
                                )
                            )
                        )
                ) {
                    Canvas(modifier = Modifier.fillMaxWidth().height(172.dp)) {
                        val nc = drawContext.canvas.nativeCanvas
                        val cx = size.width * 0.50f
                        val cy = size.height
                        val wInner = 28.dp.toPx()
                        val wOuter = 74.dp.toPx()
                        val unitPx = (wOuter / 110f).coerceAtLeast(0.45f)
                        val fillPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                            style = android.graphics.Paint.Style.FILL
                        }
                        com.piene.app.overlay.PieMenuGeometry.applyShadow(fillPaint, cust.shadowPercent, cust.shadowSoftnessPercent, unitPx)
                        val bevelPaint = if (cust.bevelEnabled) {
                            android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                                style = android.graphics.Paint.Style.STROKE
                                color = android.graphics.Color.argb(72, 255, 255, 255)
                                strokeWidth = (1.15f * unitPx).coerceAtLeast(0.8f)
                            }
                        } else null

                        val wedgePath = com.piene.app.overlay.PieMenuGeometry.buildRoundedAnnularSector(
                            cx = cx, cy = cy, innerR = wInner, outerR = wOuter,
                            startAngleDeg = 248f, sweepAngleDeg = 44f,
                            cornerRadius = (cust.cornerRadiusDp * unitPx).coerceAtLeast(5.dp.toPx())
                        )
                        fillPaint.color = colors.active
                        nc.drawPath(wedgePath, fillPaint)
                        if (bevelPaint != null) nc.drawPath(wedgePath, bevelPaint)

                        val wMidR = com.piene.app.overlay.PieMenuGeometry.centroidRadius(wInner, wOuter, 44f)
                        val wRad = Math.toRadians(270.0)
                        com.piene.app.overlay.PieCanvasIcons.drawSliceIcon(
                            context = context,
                            canvas = nc,
                            slice = PieSliceItem(kind = SliceKind.RING, label = name),
                            cx = cx + kotlin.math.cos(wRad).toFloat() * wMidR,
                            cy = cy + kotlin.math.sin(wRad).toFloat() * wMidR,
                            sizePx = 17.dp.toPx(),
                            tintColor = colors.onActive,
                            ringIconKey = iconKey
                        )

                        val fInner = 81.dp.toPx()
                        val fOuter = 118.dp.toPx()
                        val shown = items.take(7)
                        val gapDeg = if (isSolidMerged) 0f else {
                            com.piene.app.overlay.PieMenuGeometry.computeSliceGapDeg(false, cust.sliceGapDp).coerceAtMost(4.5f)
                        }
                        val span = (shown.size * 24f).coerceIn(50f, 128f)
                        val step = ((span / shown.size) - gapDeg).coerceAtLeast(12f)
                        val totalFanSpan = shown.size * step + (shown.size - 1) * gapDeg
                        val startDeg = 270f - totalFanSpan / 2f
                        val fanCorner = (cust.cornerRadiusDp.coerceAtMost(24) * unitPx).coerceAtLeast(4.dp.toPx())
                        val fanEdgeCorner = fanCorner * 1.45f

                        if (isSolidMerged) {
                            val solidPath = com.piene.app.overlay.PieMenuGeometry.buildRoundedAnnularSector(
                                cx = cx, cy = cy, innerR = fInner, outerR = fOuter,
                                startAngleDeg = startDeg, sweepAngleDeg = totalFanSpan,
                                cornerRadius = (fanCorner * 1.45f).coerceAtLeast(6.dp.toPx())
                            )
                            fillPaint.color = colors.idle
                            nc.drawPath(solidPath, fillPaint)
                            if (bevelPaint != null) nc.drawPath(solidPath, bevelPaint)
                        }

                        val startRel = -totalFanSpan / 2f
                        shown.forEachIndexed { idx, item ->
                            val relStart = startRel + idx * (step + gapDeg)
                            val sDeg = 270f - (relStart + step)
                            val cDeg = 270f - (relStart + step / 2f)
                            if (!isSolidMerged) {
                                val tilePath = com.piene.app.overlay.PieMenuGeometry.buildRoundedAnnularSector(
                                    cx = cx, cy = cy, innerR = fInner, outerR = fOuter,
                                    startAngleDeg = sDeg, sweepAngleDeg = step,
                                    cornerRadius = fanCorner,
                                    startEdgeCornerRadius = if (idx == shown.lastIndex) fanEdgeCorner else fanCorner,
                                    endEdgeCornerRadius = if (idx == 0) fanEdgeCorner else fanCorner
                                )
                                fillPaint.color = colors.idle
                                nc.drawPath(tilePath, fillPaint)
                                if (bevelPaint != null) nc.drawPath(tilePath, bevelPaint)
                            }
                            val midR = com.piene.app.overlay.PieMenuGeometry.centroidRadius(fInner, fOuter, step)
                            val rad = Math.toRadians(cDeg.toDouble())
                            com.piene.app.overlay.PieCanvasIcons.drawSliceIcon(
                                context = context,
                                canvas = nc,
                                slice = item,
                                cx = cx + kotlin.math.cos(rad).toFloat() * midR,
                                cy = cy + kotlin.math.sin(rad).toFloat() * midR,
                                sizePx = (cust.iconSizeDp * 0.86f * unitPx).coerceIn(13.dp.toPx(), 21.dp.toPx()),
                                tintColor = colors.onIdle
                            )
                        }
                    }
                }
            }

            // Ring icon picker so multiple custom rings look distinct in your pie!
            Text(
                text = "Icon",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                iconChoices.forEach { (key, _) ->
                    val selected = iconKey == key
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceContainer
                            )
                            .clickable { iconKey = key },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = ringIcon(key),
                            contentDescription = key,
                            tint = if (selected) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            Text(
                text = "Buttons (${items.size} of ${PieneConfig.MAX_RING_ITEMS})",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height((items.size * 64).coerceIn(0, 250).dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(items, key = { it.id }) { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if ((item.kind == SliceKind.APP || item.kind == SliceKind.SHORTCUT) && !item.appPackage.isNullOrBlank()) {
                            val drawable = remember(item.appPackage) {
                                AppAndShortcutRepository.loadAppIcon(context, item.appPackage)
                            }
                            AppDrawableIcon(drawable = drawable, contentDescription = item.label, modifier = Modifier.size(34.dp))
                        } else {
                            PieneIconBadge(icon = sliceIcon(item), size = 34.dp)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.label, style = MaterialTheme.typography.titleMedium)
                            if (item.subtitle.isNotBlank()) {
                                Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        IconButton(onClick = { items = items.filterNot { it.id == item.id } }) {
                            Icon(PieneIcons.Delete, contentDescription = "Remove", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            if (items.size < PieneConfig.MAX_RING_ITEMS) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .clickable { showItemPicker = true }
                        .padding(vertical = 13.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(PieneIcons.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add app, shortcut or action", style = MaterialTheme.typography.titleMedium)
                }
            }

            if (isNewRing && config.slices.size < PieneConfig.MAX_SLICES) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .clickable { addToPie = !addToPie }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Add directly to pie", style = MaterialTheme.typography.titleMedium)
                    com.piene.app.ui.components.PieneSwitch(
                        checked = addToPie,
                        onCheckedChange = { addToPie = it }
                    )
                }
            }

            Button(
                onClick = {
                    onSave(ring.copy(name = name.ifBlank { "Ring" }, iconKey = iconKey, items = items), addToPie)
                },
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text("Save ring", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(14.dp))
        }
    }

    if (showItemPicker) {
        AddSliceBottomSheet(
            config = config,
            initialTab = AddSliceTab.ACTIONS,
            sheveryReady = sheveryReady,
            allowRingsAndModules = false,
            spotsLeftOverride = (PieneConfig.MAX_RING_ITEMS - items.size).coerceAtLeast(0),
            onDismiss = { showItemPicker = false },
            onPickSlice = { picked ->
                if (items.size < PieneConfig.MAX_RING_ITEMS) {
                    items = items + picked
                }
            },
            onRequestShevery = onRequestShevery
        )
    }
}

private fun buildRingPreviewSector(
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
    val cr = 14f.coerceIn(2f, minOf(radialThickness * 0.34f, innerArcLen * 0.32f).coerceAtLeast(2f))
    val outerAngOff = Math.toDegrees((cr / outerR.coerceAtLeast(1f)).toDouble()).toFloat().coerceAtMost(sweepDeg * 0.30f)
    val innerAngOff = Math.toDegrees((cr / innerR.coerceAtLeast(1f)).toDouble()).toFloat().coerceAtMost(sweepDeg * 0.30f)
    val a0 = startDeg
    val a1 = startDeg + sweepDeg
    val outerRect = Rect(cx - outerR, cy - outerR, cx + outerR, cy + outerR)
    val innerRect = Rect(cx - innerR, cy - innerR, cx + innerR, cy + innerR)

    fun pt(r: Float, deg: Float): Pair<Float, Float> {
        val rad = Math.toRadians(deg.toDouble())
        return (cx + kotlin.math.cos(rad).toFloat() * r) to (cy + kotlin.math.sin(rad).toFloat() * r)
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
