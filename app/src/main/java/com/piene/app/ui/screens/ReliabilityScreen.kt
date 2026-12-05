package com.piene.app.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.piene.app.engine.SheveryStatus
import com.piene.app.model.PieneConfig
import com.piene.app.service.PieneNotificationListenerService
import com.piene.app.service.PieneOverlayService
import com.piene.app.ui.components.PieneIconBadge
import com.piene.app.ui.components.PieneIcons
import com.piene.app.ui.components.PieneSectionLabel
import com.piene.app.ui.components.PieneSwitchCardRow

@Composable
fun ReliabilityScreen(
    config: PieneConfig,
    hasOverlayPermission: Boolean,
    hasAccessibilityPermission: Boolean,
    hasWriteSettings: Boolean,
    isIgnoringBatteryOpt: Boolean,
    sheveryStatus: SheveryStatus,
    onBack: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onRequestWriteSettings: () -> Unit,
    onRequestBatteryOpt: () -> Unit,
    onConnectRequestShevery: () -> Unit,
    onToggleHideFromRecents: (Boolean) -> Unit
) {
    val activeHandles by PieneOverlayService.activeHandlesCount.collectAsState()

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
                    text = "Reliability",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Keep Piene running, even on phones that close apps to save battery.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Status section (matching Sensu's Reliability screen!)
        item {
            PieneSectionLabel(text = "Status")
        }

        item {
            StatusInfoRow(
                icon = PieneIcons.History,
                title = "Uptime",
                subtitle = if (PieneOverlayService.isRunning) {
                    "Active · $activeHandles edge ${if (activeHandles == 1) "handle" else "handles"} attached"
                } else {
                    "Stopped · toggle Piene on from Home"
                }
            )
        }

        item {
            StatusInfoRow(
                icon = PieneIcons.Refresh,
                title = "After a restart",
                subtitle = "Starts automatically after your phone reboots"
            )
        }

        // In the background section
        item {
            PieneSectionLabel(text = "In the background")
        }

        item {
            ReliabilityCheckRow(
                icon = PieneIcons.Battery,
                title = "Battery usage",
                subtitle = if (isIgnoringBatteryOpt) "Unrestricted" else "Tap to allow unrestricted background use",
                granted = isIgnoringBatteryOpt,
                actionLabel = "Allow",
                onClick = onRequestBatteryOpt
            )
        }

        item {
            PieneSwitchCardRow(
                icon = PieneIcons.Recents,
                title = "Hide from Recents",
                subtitle = "Clearing recent apps won't close Piene. Open it from its icon instead.",
                checked = config.settings.hideFromRecents,
                onCheckedChange = onToggleHideFromRecents
            )
        }

        // Permissions & Shevery section
        item {
            PieneSectionLabel(text = "Permissions & Shevery")
        }

        item {
            ReliabilityCheckRow(
                icon = PieneIcons.Settings,
                title = "Accessibility Service",
                subtitle = "Draws edge handles & pie overlay, plus Back, Home, Recents & per-app pause",
                granted = hasAccessibilityPermission,
                actionLabel = "Enable",
                onClick = onOpenAccessibilitySettings
            )
        }

        item {
            ReliabilityCheckRow(
                icon = PieneIcons.Terminal,
                title = "Shevery Privilege API",
                subtitle = when {
                    sheveryStatus.isReady -> "Connected & granted (UID ${sheveryStatus.serverUid})"
                    sheveryStatus.binderConnected -> "Shevery connected — tap to grant permission"
                    sheveryStatus.managerInstalled -> "Shevery installed — start service & tap Connect"
                    else -> "Powers browser Forward, Menu key, Close app & Clear recents"
                },
                granted = sheveryStatus.isReady,
                actionLabel = if (sheveryStatus.binderConnected) "Allow" else "Connect",
                onClick = onConnectRequestShevery
            )
        }

        item {
            ReliabilityCheckRow(
                icon = PieneIcons.Tune,
                title = "Modify system settings",
                subtitle = "Allows the Brightness band to adjust screen brightness",
                granted = hasWriteSettings,
                actionLabel = "Grant",
                onClick = onRequestWriteSettings
            )
        }

        item {
            val ctx = LocalContext.current
            val notifGranted = remember(ctx) {
                PieneNotificationListenerService.isConnected ||
                    Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners")
                        ?.contains(ctx.packageName) == true
            }
            ReliabilityCheckRow(
                icon = PieneIcons.Disc,
                title = "Notification access",
                subtitle = "Powers Now Playing controls, Like button, artwork & wavy seek bar",
                granted = notifGranted,
                actionLabel = "Enable",
                onClick = {
                    runCatching {
                        ctx.startActivity(
                            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }
            )
        }

        item {
            val ctx = LocalContext.current
            var calGranted by remember {
                mutableStateOf(
                    ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
                )
            }
            val calLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted -> calGranted = granted }
            ReliabilityCheckRow(
                icon = PieneIcons.Calendar,
                title = "Calendar access",
                subtitle = "Shows today's events & Directions in the Calendar radial module",
                granted = calGranted,
                actionLabel = "Allow",
                onClick = { calLauncher.launch(Manifest.permission.READ_CALENDAR) }
            )
        }
    }
}

@Composable
private fun StatusInfoRow(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PieneIconBadge(icon = icon, size = 40.dp)
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ReliabilityCheckRow(
    icon: ImageVector,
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
