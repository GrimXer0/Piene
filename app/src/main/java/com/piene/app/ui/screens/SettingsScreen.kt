package com.piene.app.ui.screens

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.piene.app.R
import com.piene.app.engine.AppAndShortcutRepository
import com.piene.app.engine.InstalledAppInfo
import com.piene.app.engine.SheveryStatus
import com.piene.app.engine.UpdateState
import com.piene.app.model.AppThemeMode
import com.piene.app.model.HapticStrength
import com.piene.app.model.PieneConfig
import com.piene.app.model.SettingsConfig
import com.piene.app.service.PieneTileService
import com.piene.app.ui.components.AppDrawableIcon
import com.piene.app.ui.components.PieneActionCardRow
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
import com.piene.app.ui.theme.PieneSeedPalettes
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    config: PieneConfig,
    hasOverlayPermission: Boolean,
    hasAccessibilityPermission: Boolean,
    hasWriteSettings: Boolean,
    isIgnoringBatteryOpt: Boolean,
    sheveryStatus: SheveryStatus,
    onOpenReliabilityScreen: () -> Unit,
    onUpdateSettings: ((SettingsConfig) -> SettingsConfig) -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    updateState: UpdateState = UpdateState.Idle,
    onOpenUpdater: () -> Unit = {}
) {
    val context = LocalContext.current
    val s = config.settings
    var whereExpanded by remember { mutableStateOf(false) }
    var showExcludedAppsSheet by remember { mutableStateOf(false) }
    var showBackupSheet by remember { mutableStateOf(false) }
    var showAboutSheet by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            PieneScreenHeader(
                title = "Settings",
                subtitle = "Where it works, theme, feel and backup"
            )
        }

        // Reliability (matching Screenshot 5!)
        item {
            PieneActionCardRow(
                icon = PieneIcons.Shield,
                title = "Reliability",
                subtitle = if (hasAccessibilityPermission && sheveryStatus.isReady) {
                    "Accessibility & Shevery ready"
                } else {
                    "Uptime, battery, Shevery and recovery"
                },
                onClick = onOpenReliabilityScreen
            )
        }

        // Where Piene works expandable card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
            ) {
                val summaryParts = buildList {
                    if (s.pauseForGames) add("games")
                    if (s.pauseForVideo) add("video")
                    if (s.pauseInLandscape) add("landscape")
                    if (s.pauseOnLockScreen) add("lock screen")
                    if (s.excludedPackages.isNotEmpty()) add("${s.excludedPackages.size} apps")
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { whereExpanded = !whereExpanded }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PieneIconBadge(icon = PieneIcons.PauseCircle)
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Where Piene works", style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (summaryParts.isEmpty()) "Active everywhere"
                            else "Pauses for ${summaryParts.joinToString(", ")}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = if (whereExpanded) PieneIcons.ExpandLess else PieneIcons.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                AnimatedVisibility(visible = whereExpanded) {
                    Column(
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        InlineToggle("Pause for games", s.pauseForGames) { v ->
                            onUpdateSettings { it.copy(pauseForGames = v) }
                        }
                        InlineToggle("Pause for full-screen video", s.pauseForVideo) { v ->
                            onUpdateSettings { it.copy(pauseForVideo = v) }
                        }
                        InlineToggle("Pause in landscape", s.pauseInLandscape) { v ->
                            onUpdateSettings { it.copy(pauseInLandscape = v) }
                        }
                        InlineToggle("Pause on lock screen", s.pauseOnLockScreen) { v ->
                            onUpdateSettings { it.copy(pauseOnLockScreen = v) }
                        }
                        OutlinedButton(
                            onClick = { showExcludedAppsSheet = true },
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Excluded apps (${s.excludedPackages.size})")
                        }
                    }
                }
            }
        }

        // Piene Quick Settings Tile (matching Screenshot 5!)
        item {
            PieneActionCardRow(
                icon = PieneIcons.Toggle,
                title = "Piene tile",
                subtitle = if (config.paused) "Paused · tap Quick Settings tile to resume"
                else "Tap to add Quick Settings pause tile",
                onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val sbm = context.getSystemService(StatusBarManager::class.java)
                        sbm?.requestAddTileService(
                            ComponentName(context, PieneTileService::class.java),
                            context.getString(R.string.app_name),
                            Icon.createWithResource(context, R.drawable.ic_tile_piene),
                            context.mainExecutor
                        ) { _ ->
                            Toast.makeText(context, "Piene tile requested in Quick Settings", Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        Toast.makeText(
                            context,
                            "Edit your Quick Settings shade and drag the Piene tile into place",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                },
                trailing = {}
            )
            Text(
                text = "While paused, handles disappear and nothing opens the pie. Swipes from the edge go to the app instead.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
            )
        }

        // App theme section (matching Screenshot 5!)
        item {
            PieneSectionLabel(text = "App theme")
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Mode", style = MaterialTheme.typography.titleMedium)
                PieneSegmentedPills(
                    options = listOf(
                        PieneOption(AppThemeMode.LIGHT, PieneIcons.Brightness, "Light", "Always light"),
                        PieneOption(AppThemeMode.DARK, PieneIcons.Bedtime, "Dark", "Always dark"),
                        PieneOption(AppThemeMode.SYSTEM, PieneIcons.Tune, "System", "Follow the device")
                    ),
                    selected = s.themeMode,
                    onSelect = { mode -> onUpdateSettings { it.copy(themeMode = mode) } },
                    layout = PienePillLayout.HORIZONTAL
                )
            }
        }

        item {
            PieneSwitchCardRow(
                icon = PieneIcons.Sparkles,
                title = "Dynamic theme",
                subtitle = "Take colors from device wallpaper",
                checked = s.dynamicTheme,
                onCheckedChange = { checked -> onUpdateSettings { it.copy(dynamicTheme = checked) } }
            )
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("App theme", style = MaterialTheme.typography.titleMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    PieneSeedPalettes.forEachIndexed { idx, pal ->
                        val selected = !s.dynamicTheme && s.seedIndex == idx
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(listOf(pal.previewStart, pal.previewEnd))
                                )
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary
                                    else Color.Transparent,
                                    shape = CircleShape
                                )
                                .clickable {
                                    onUpdateSettings { it.copy(seedIndex = idx, dynamicTheme = false) }
                                }
                        )
                    }
                }
            }
        }

        // Feel section (matching Screenshot 5!)
        item {
            PieneSectionLabel(text = "Feel")
        }

        item {
            PieneSwitchCardRow(
                icon = PieneIcons.Vibration,
                title = "Haptic feedback",
                subtitle = "Follows system touch feedback · ticks as you cross slices",
                checked = s.hapticFeedback,
                onCheckedChange = { checked -> onUpdateSettings { it.copy(hapticFeedback = checked) } }
            )
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Strength", style = MaterialTheme.typography.titleMedium)
                PieneSegmentedPills(
                    options = HapticStrength.entries.map {
                        PieneOption(
                            value = it,
                            icon = when (it) {
                                HapticStrength.LIGHT  -> PieneIcons.Sparkles
                                HapticStrength.MEDIUM -> PieneIcons.Vibration
                                HapticStrength.STRONG -> PieneIcons.Refresh
                            },
                            label = it.label
                        )
                    },
                    selected = s.hapticStrength,
                    onSelect = { st ->
                        onUpdateSettings { it.copy(hapticStrength = st) }
                        playPreviewHaptic(context, st)
                    },
                    layout = PienePillLayout.HORIZONTAL
                )
            }
        }

        item {
            PieneSwitchCardRow(
                icon = PieneIcons.Swipe,
                title = "Flick to select",
                subtitle = "Picks by direction, so overshooting still lands",
                checked = s.flickToSelect,
                onCheckedChange = { checked -> onUpdateSettings { it.copy(flickToSelect = checked) } }
            )
        }

        item {
            PieneSwitchCardRow(
                icon = PieneIcons.Apps,
                title = "Open sub-rings in place",
                subtitle = "Swaps sub-rings onto the main pie for easier thumb reach; pull to center to go back",
                checked = s.inPlaceSubRings,
                onCheckedChange = { checked -> onUpdateSettings { it.copy(inPlaceSubRings = checked) } }
            )
        }

        if (!s.inPlaceSubRings) {
            item {
                val reachVal = s.radialReachPercent.coerceIn(100, 180)
                PieneExpressiveSlider(
                    title = "Thumb reach boost",
                    valueLabel = if (reachVal == 100) "1.0× (Off)" else String.format(java.util.Locale.US, "%.2f×", reachVal / 100f),
                    value = reachVal.toFloat(),
                    valueRange = 100f..180f,
                    onValueChange = { v ->
                        val snapped = ((v / 5f).roundToInt() * 5).coerceIn(100, 180)
                        onUpdateSettings { it.copy(radialReachPercent = snapped) }
                    }
                )
            }
        }

        item {
            PieneExpressiveSlider(
                title = "Hold delay",
                valueLabel = if (s.holdDelayMs == 0) "Instant" else "${s.holdDelayMs} ms",
                value = s.holdDelayMs.toFloat(),
                valueRange = 0f..400f,
                onValueChange = { v -> onUpdateSettings { it.copy(holdDelayMs = (v / 25f).roundToInt() * 25) } }
            )
        }

        // Piene section (Backup & Restore + About)
        item {
            PieneSectionLabel(text = "Piene")
        }

        item {
            PieneActionCardRow(
                icon = PieneIcons.Backup,
                title = "Backup & restore",
                subtitle = "Export or import your slices, rings & theme as JSON",
                onClick = { showBackupSheet = true }
            )
        }

        item {
            val updateSubtitle = when (updateState) {
                is UpdateState.Available -> "Update available: ${updateState.release.tagName}"
                is UpdateState.Checking -> "Checking GitHub Releases…"
                is UpdateState.Downloading -> "Downloading update…"
                is UpdateState.UpToDate -> "Up to date (v${updateState.currentVersion})"
                is UpdateState.PermissionRequired -> "Install permission needed to finish update"
                is UpdateState.Error -> "Couldn't check for updates — tap to retry"
                UpdateState.Idle -> "Check GitHub Releases for the latest build"
            }
            PieneActionCardRow(
                icon = PieneIcons.Refresh,
                title = "App updates",
                subtitle = updateSubtitle,
                onClick = onOpenUpdater
            )
        }

        item {
            val versionName = remember(context) {
                runCatching {
                    context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0.1"
                }.getOrDefault("1.0.1")
            }
            PieneActionCardRow(
                icon = PieneIcons.Info,
                title = "Piene $versionName",
                subtitle = "Shevery API integration, privacy and permissions",
                onClick = { showAboutSheet = true }
            )
        }
    }

    // Excluded Apps Picker Sheet
    if (showExcludedAppsSheet) {
        ExcludedAppsSheet(
            excludedPackages = s.excludedPackages.toSet(),
            onDismiss = { showExcludedAppsSheet = false },
            onTogglePackage = { pkg ->
                onUpdateSettings { cur ->
                    val next = if (pkg in cur.excludedPackages) cur.excludedPackages - pkg
                    else cur.excludedPackages + pkg
                    cur.copy(excludedPackages = next)
                }
            }
        )
    }

    // Backup & Restore Sheet
    if (showBackupSheet) {
        ModalBottomSheet(
            onDismissRequest = { showBackupSheet = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Backup & restore", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Save your full Piene configuration (slices, custom rings, shortcuts, look, handle, settings) to a JSON file or restore a previous backup.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = {
                        showBackupSheet = false
                        onExportBackup()
                    },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    Text("Export JSON backup")
                }
                OutlinedButton(
                    onClick = {
                        showBackupSheet = false
                        onImportBackup()
                    },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    Text("Restore from JSON")
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    // About Sheet
    if (showAboutSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAboutSheet = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val aboutVersion = remember(context) {
                    runCatching {
                        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0.1"
                    }.getOrDefault("1.0.1")
                }
                Text("Piene $aboutVersion", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Edge-swipe pie controls built with Kotlin, Jetpack Compose, Material 3 Expressive, Android Accessibility & System Overlay APIs, App Shortcuts XML discovery, and native Shevery-API privilege execution.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "All themes, handle shapes, custom rings, modules, and Shevery privileged actions are completely free and unlocked.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

private fun playPreviewHaptic(context: Context, strength: HapticStrength) {
    val sysEnabled = runCatching {
        Settings.System.getInt(context.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) != 0
    }.getOrDefault(true)
    if (!sysEnabled) return

    val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    } ?: return
    if (!vibrator.hasVibrator()) return

    val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
        vibrator.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK)
    ) {
        val scale = when (strength) {
            HapticStrength.LIGHT -> 0.48f
            HapticStrength.MEDIUM -> 0.82f
            HapticStrength.STRONG -> 1.0f
        }
        VibrationEffect.startComposition()
            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, scale)
            .compose()
    } else {
        VibrationEffect.createOneShot(
            when (strength) {
                HapticStrength.LIGHT -> 6L
                HapticStrength.MEDIUM -> 9L
                HapticStrength.STRONG -> 12L
            },
            when (strength) {
                HapticStrength.LIGHT -> 110
                HapticStrength.MEDIUM -> 210
                HapticStrength.STRONG -> 255
            }
        )
    }

    runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            vibrator.vibrate(
                effect,
                VibrationAttributes.Builder().setUsage(VibrationAttributes.USAGE_TOUCH).build()
            )
        } else {
            vibrator.vibrate(effect)
        }
    }
}

@Composable
private fun InlineToggle(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        PieneSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun PermissionCheckRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PieneIconBadge(icon = icon, highlighted = granted, size = 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        if (granted) {
            Icon(
                imageVector = PieneIcons.CheckCircle,
                contentDescription = "Granted",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )
        } else {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.primary)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExcludedAppsSheet(
    excludedPackages: Set<String>,
    onDismiss: () -> Unit,
    onTogglePackage: (String) -> Unit
) {
    val context = LocalContext.current
    var apps by remember { mutableStateOf<List<InstalledAppInfo>>(emptyList()) }

    LaunchedEffect(Unit) {
        apps = AppAndShortcutRepository.getInstalledApps(context)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(520.dp)
                .padding(horizontal = 18.dp)
        ) {
            Text("Excluded apps", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Piene automatically hides edge handles while these apps are open.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(apps, key = { it.packageName }) { app ->
                    val checked = app.packageName in excludedPackages
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .clickable { onTogglePackage(app.packageName) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AppDrawableIcon(drawable = app.icon, contentDescription = app.label, modifier = Modifier.size(34.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(app.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Checkbox(checked = checked, onCheckedChange = { onTogglePackage(app.packageName) })
                    }
                }
            }
        }
    }
}
