package com.piene.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

enum class PienePermissionKind {
    WRITE_SETTINGS,
    NOTIFICATION_LISTENER,
    CALENDAR,
    DND_POLICY,
    ACCESSIBILITY
}

data class PienePermissionPrompt(
    val kind: PienePermissionKind,
    val featureName: String? = null
) {
    val icon: ImageVector
        get() = when (kind) {
            PienePermissionKind.WRITE_SETTINGS ->
                if (featureName?.contains("Brightness", ignoreCase = true) == true) {
                    PieneIcons.Brightness
                } else {
                    PieneIcons.Tune
                }
            PienePermissionKind.NOTIFICATION_LISTENER -> PieneIcons.Disc
            PienePermissionKind.CALENDAR -> PieneIcons.Calendar
            PienePermissionKind.DND_POLICY -> PieneIcons.Dnd
            PienePermissionKind.ACCESSIBILITY -> PieneIcons.Settings
        }

    val dialogTitle: String
        get() = when (kind) {
            PienePermissionKind.WRITE_SETTINGS ->
                if (featureName?.contains("Brightness", ignoreCase = true) == true) {
                    "Allow brightness control"
                } else {
                    "Allow system settings access"
                }
            PienePermissionKind.NOTIFICATION_LISTENER -> "Allow Notification access"
            PienePermissionKind.CALENDAR -> "Allow Calendar access"
            PienePermissionKind.DND_POLICY -> "Allow Do Not Disturb access"
            PienePermissionKind.ACCESSIBILITY -> "Turn on Piene Accessibility"
        }

    val explanation: String
        get() = when (kind) {
            PienePermissionKind.WRITE_SETTINGS -> {
                val target = featureName ?: "the Brightness slider"
                "Android requires the Modify system settings permission so $target can change screen settings directly from the pie menu. Without it, dragging brightness won't change your screen level."
            }
            PienePermissionKind.NOTIFICATION_LISTENER -> {
                val target = featureName ?: "Now playing"
                "Android requires Notification access so $target can read active media playback, show album art, and control your track progress. Piene never stores or shares your notifications."
            }
            PienePermissionKind.CALENDAR -> {
                "Allow Calendar access so the Calendar slice can show today's upcoming events and quick directions right inside your pie menu."
            }
            PienePermissionKind.DND_POLICY -> {
                "Android requires Do Not Disturb access so Piene can silence or restore alerts when you trigger the Do Not Disturb slice."
            }
            PienePermissionKind.ACCESSIBILITY -> {
                "Piene uses Android's Accessibility service to draw your edge handles and pie overlay on top of other apps, and to run navigation actions like Back, Home, and Recents."
            }
        }

    val confirmLabel: String
        get() = when (kind) {
            PienePermissionKind.CALENDAR -> "Allow"
            else -> "Open Settings"
        }

    val bannerTitle: String
        get() = when (kind) {
            PienePermissionKind.WRITE_SETTINGS ->
                if (featureName?.contains("Brightness", ignoreCase = true) == true) {
                    "Brightness slider needs permission"
                } else {
                    "${featureName ?: "System setting"} needs permission"
                }
            PienePermissionKind.NOTIFICATION_LISTENER ->
                "${featureName ?: "Now playing"} needs Notification access"
            PienePermissionKind.CALENDAR -> "Calendar slice needs Calendar access"
            PienePermissionKind.DND_POLICY -> "Do Not Disturb slice needs permission"
            PienePermissionKind.ACCESSIBILITY -> "Piene Accessibility is off"
        }

    val bannerSubtitle: String
        get() = when (kind) {
            PienePermissionKind.WRITE_SETTINGS ->
                "Allow Modify system settings so the brightness band can adjust your screen."
            PienePermissionKind.NOTIFICATION_LISTENER ->
                "Enable Notification access to show live media controls and seek progress."
            PienePermissionKind.CALENDAR ->
                "Allow Calendar access to show today's schedule in the pie."
            PienePermissionKind.DND_POLICY ->
                "Allow Do Not Disturb access so Piene can toggle silent alerts."
            PienePermissionKind.ACCESSIBILITY ->
                "Turn on Piene in Accessibility settings to use the edge pie."
        }
}

@Composable
fun PienePermissionRationaleDialog(
    prompt: PienePermissionPrompt,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        icon = {
            PieneIconBadge(
                icon = prompt.icon,
                highlighted = true,
                size = 48.dp
            )
        },
        title = {
            Text(
                text = prompt.dialogTitle,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Text(
                text = prompt.explanation,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("permission_rationale_dismiss")
            ) {
                Text(
                    text = "Not now",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("permission_rationale_confirm")
            ) {
                Text(
                    text = prompt.confirmLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    )
}

@Composable
fun PienePermissionBanner(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String = "Allow",
    onAction: () -> Unit,
    onDismiss: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .clickable(onClick = onAction)
            .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = if (onDismiss != null) 6.dp else 14.dp)
            .testTag("permission_banner_card"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PieneIconBadge(
            icon = icon,
            highlighted = true,
            size = 40.dp
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.84f)
            )
        }
        Spacer(Modifier.width(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Button(
                onClick = onAction,
                shape = RoundedCornerShape(999.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("permission_banner_action")
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (onDismiss != null) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("permission_banner_dismiss")
                ) {
                    Icon(
                        imageVector = PieneIcons.Close,
                        contentDescription = "Dismiss permission reminder",
                        tint = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.72f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
