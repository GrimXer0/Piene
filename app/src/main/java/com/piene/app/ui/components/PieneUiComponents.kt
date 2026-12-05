package com.piene.app.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.piene.app.model.BuiltInAction
import com.piene.app.model.ModuleType
import com.piene.app.model.PieSliceItem
import com.piene.app.model.SliceKind

enum class MainTab(val label: String, val icon: ImageVector) {
    HOME("Home", PieneIcons.Home),
    SLICES("Slices", PieneIcons.Donut),
    LOOK("Look", PieneIcons.Palette),
    HANDLE("Handle", PieneIcons.Swipe),
    SETTINGS("Settings", PieneIcons.Tune)
}

fun actionIcon(action: BuiltInAction): ImageVector = when (action) {
    BuiltInAction.BACK -> PieneIcons.ArrowBack
    BuiltInAction.FORWARD -> PieneIcons.ArrowForward
    BuiltInAction.HOME -> PieneIcons.Home
    BuiltInAction.RECENTS -> PieneIcons.Recents
    BuiltInAction.PREVIOUS_APP -> PieneIcons.SwapHoriz
    BuiltInAction.NOTIFICATIONS -> PieneIcons.Notifications
    BuiltInAction.QUICK_SETTINGS -> PieneIcons.Toggle
    BuiltInAction.CLEAR_NOTIFICATIONS -> PieneIcons.ClearAll
    BuiltInAction.WIFI_PANEL -> PieneIcons.Wifi
    BuiltInAction.NFC_PANEL -> PieneIcons.Nfc
    BuiltInAction.VOLUME_PANEL -> PieneIcons.Tune
    BuiltInAction.ALL_APPS -> PieneIcons.Apps
    BuiltInAction.CLOSE_PANEL -> PieneIcons.ExpandLess
    BuiltInAction.MENU_KEY -> PieneIcons.Menu
    BuiltInAction.SEARCH_KEY -> PieneIcons.Search
    BuiltInAction.CLOSE_APP -> PieneIcons.Close
    BuiltInAction.CLEAR_RECENT_APPS -> PieneIcons.ClearAll
    BuiltInAction.SCREENSHOT -> PieneIcons.Screenshot
    BuiltInAction.LOCK_SCREEN -> PieneIcons.Lock
    BuiltInAction.FLASHLIGHT -> PieneIcons.Flashlight
    BuiltInAction.DND -> PieneIcons.Dnd
    BuiltInAction.POWER_MENU -> PieneIcons.Power
    BuiltInAction.SPLIT_SCREEN -> PieneIcons.SplitScreen
    BuiltInAction.ROTATE_TOGGLE -> PieneIcons.Rotate
    BuiltInAction.ROTATE_LEFT -> PieneIcons.Rotate
    BuiltInAction.ADAPTIVE_BRIGHTNESS -> PieneIcons.Sparkles
    BuiltInAction.SCREEN_TIMEOUT -> PieneIcons.History
    BuiltInAction.SOUND_MODE -> PieneIcons.VolumeUp
    BuiltInAction.VOLUME_UP -> PieneIcons.VolumeUp
    BuiltInAction.VOLUME_DOWN -> PieneIcons.VolumeOff
    BuiltInAction.MEDIA_MUTE -> PieneIcons.VolumeOff
    BuiltInAction.SHOW_VOLUME_SLIDER -> PieneIcons.Tune
    BuiltInAction.NIGHT_LIGHT -> PieneIcons.Sparkles
    BuiltInAction.EXTRA_DIM -> PieneIcons.Sparkles
    BuiltInAction.COLOR_INVERSION -> PieneIcons.Palette
    BuiltInAction.GRAYSCALE -> PieneIcons.Palette
    BuiltInAction.ANSWER_OR_HANG_UP -> PieneIcons.Bolt
    BuiltInAction.ACCESSIBILITY_SHORTCUT -> PieneIcons.Shield
    BuiltInAction.ACCESSIBILITY_BUTTON -> PieneIcons.Shield
    BuiltInAction.WIFI_TOGGLE -> PieneIcons.Wifi
    BuiltInAction.BLUETOOTH_TOGGLE -> PieneIcons.Nfc
    BuiltInAction.MOBILE_DATA_TOGGLE -> PieneIcons.SwapHoriz
    BuiltInAction.DARK_THEME_TOGGLE -> PieneIcons.Palette
    BuiltInAction.BATTERY_SAVER_TOGGLE -> PieneIcons.Battery
    BuiltInAction.LOCATION_TOGGLE -> PieneIcons.Compass
    BuiltInAction.FORCE_STOP -> PieneIcons.Close
    BuiltInAction.RESTART -> PieneIcons.Refresh
    BuiltInAction.RESTART_RECOVERY -> PieneIcons.Refresh
    BuiltInAction.RESTART_BOOTLOADER -> PieneIcons.Power
    BuiltInAction.KEY_ENTER -> PieneIcons.EnterKey
    BuiltInAction.MEDIA_PLAY_PAUSE -> PieneIcons.Play
    BuiltInAction.MEDIA_NEXT -> PieneIcons.SkipNext
    BuiltInAction.MEDIA_PREVIOUS -> PieneIcons.SkipPrev
    BuiltInAction.MEDIA_OUTPUT -> PieneIcons.MusicNote
    BuiltInAction.PAGE_UP -> PieneIcons.ExpandLess
    BuiltInAction.PAGE_DOWN -> PieneIcons.ExpandMore
    BuiltInAction.SCROLL_TO_TOP -> PieneIcons.ExpandLess
    BuiltInAction.SCROLL_TO_BOTTOM -> PieneIcons.ExpandMore
    BuiltInAction.SWITCH_KEYBOARD -> PieneIcons.Keyboard
    BuiltInAction.OPEN_WIFI_SETTINGS -> PieneIcons.Wifi
    BuiltInAction.OPEN_BLUETOOTH_SETTINGS -> PieneIcons.Nfc
    BuiltInAction.OPEN_BATTERY_SETTINGS -> PieneIcons.Battery
    BuiltInAction.OPEN_DATA_USAGE -> PieneIcons.Tune
    BuiltInAction.OPEN_ASSISTANT -> PieneIcons.Sparkles
    BuiltInAction.OPEN_WEB_SEARCH -> PieneIcons.Search
    BuiltInAction.OPEN_APP_INFO -> PieneIcons.Info
    BuiltInAction.OPEN_TIMER -> PieneIcons.History
    BuiltInAction.OPEN_ALARMS -> PieneIcons.Notifications
    BuiltInAction.OPEN_HOTSPOT_SETTINGS -> PieneIcons.Wifi
    BuiltInAction.OPEN_DISPLAY_SETTINGS -> PieneIcons.Palette
    BuiltInAction.OPEN_SOUND_SETTINGS -> PieneIcons.VolumeUp
    BuiltInAction.OPEN_LOCATION_SETTINGS -> PieneIcons.Compass
    BuiltInAction.OPEN_MODES_SETTINGS -> PieneIcons.Dnd
    BuiltInAction.OPEN_DEVELOPER_OPTIONS -> PieneIcons.Terminal
    BuiltInAction.DEV_LAYOUT_BOUNDS -> PieneIcons.GridView
    BuiltInAction.DEV_PROFILE_RENDERING -> PieneIcons.Tune
    BuiltInAction.DEV_GPU_OVERDRAW -> PieneIcons.Layers
    BuiltInAction.DEV_VIEW_UPDATES -> PieneIcons.Sparkles
    BuiltInAction.DEV_LAYER_UPDATES -> PieneIcons.Layers
    BuiltInAction.DEV_SHOW_REFRESH_RATE -> PieneIcons.Bolt
    BuiltInAction.DEV_DEMO_MODE -> PieneIcons.Screenshot
    BuiltInAction.DEV_SHOW_TAPS -> PieneIcons.Swipe
    BuiltInAction.DEV_POINTER_LOCATION -> PieneIcons.Compass
    BuiltInAction.DEV_ANIMATION_SPEED -> PieneIcons.Sparkles
    BuiltInAction.DEV_WIRELESS_DEBUGGING -> PieneIcons.Wifi
    BuiltInAction.DEV_STAY_AWAKE -> PieneIcons.Bolt
}

fun moduleIcon(module: ModuleType): ImageVector = when (module) {
    ModuleType.NOW_PLAYING -> PieneIcons.Disc
    ModuleType.CALENDAR -> PieneIcons.Calendar
    ModuleType.RECENT_APPS -> PieneIcons.History
    ModuleType.CURRENT_APP -> PieneIcons.Settings
    ModuleType.MODES -> PieneIcons.Dnd
}

fun ringIcon(iconKey: String): ImageVector = when (iconKey) {
    "navigation" -> PieneIcons.Compass
    "media" -> PieneIcons.MusicNote
    "bolt" -> PieneIcons.Bolt
    "shortcut" -> PieneIcons.Shortcut
    "calendar" -> PieneIcons.Calendar
    "search" -> PieneIcons.Search
    "home" -> PieneIcons.Home
    else -> PieneIcons.Apps
}

fun ringIconForKey(iconKey: String?): ImageVector = when (iconKey) {
    "apps" -> PieneIcons.Apps
    "bolt" -> PieneIcons.Bolt
    "compass", "navigation" -> PieneIcons.Compass
    "music", "media" -> PieneIcons.MusicNote
    "layers" -> PieneIcons.Layers
    "sparkles" -> PieneIcons.Sparkles
    "settings" -> PieneIcons.Settings
    "shortcut" -> PieneIcons.Shortcut
    "calendar" -> PieneIcons.Calendar
    "search" -> PieneIcons.Search
    "home" -> PieneIcons.Home
    else -> PieneIcons.Apps
}

fun sliceIcon(slice: PieSliceItem, ringIconKey: String? = null): ImageVector = when (slice.kind) {
    SliceKind.ACTION -> slice.action?.let { actionIcon(it) } ?: PieneIcons.Bolt
    SliceKind.MODULE -> slice.module?.let { moduleIcon(it) } ?: PieneIcons.Disc
    SliceKind.RING -> ringIconForKey(ringIconKey)
    SliceKind.APP -> PieneIcons.Apps
    SliceKind.SHORTCUT -> PieneIcons.Shortcut
}

fun Drawable.toComposeBitmap(sizePx: Int = 96): ImageBitmap {
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    setBounds(0, 0, sizePx, sizePx)
    draw(canvas)
    return bmp.asImageBitmap()
}

@Composable
fun AppDrawableIcon(
    drawable: Drawable?,
    contentDescription: String?,
    modifier: Modifier = Modifier.size(38.dp),
    fallbackIcon: ImageVector = PieneIcons.Apps
) {
    val bitmap = remember(drawable) {
        drawable?.let { runCatching { it.toComposeBitmap(96) }.getOrNull() }
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = contentDescription,
            modifier = modifier.clip(CircleShape)
        )
    } else {
        Box(
            modifier = modifier
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = fallbackIcon,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun PieneScreenHeader(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.padding(top = 18.dp, bottom = 14.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun PieneSectionLabel(
    text: String,
    trailing: String? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 18.dp, bottom = 8.dp, start = 4.dp, end = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
        )
        if (!trailing.isNullOrBlank()) {
            Text(
                text = trailing,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

fun Modifier.pieneBounceClickable(
    enabled: Boolean = true,
    pressedScale: Float = 0.97f,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "pressBounce"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClick = onClick
        )
}

@Composable
fun PieneCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    cornerRadius: Dp = 22.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val animColor by animateColorAsState(
        targetValue = containerColor,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "cardBg"
    )
    val shape = RoundedCornerShape(cornerRadius)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.pieneBounceClickable(onClick = onClick) else Modifier)
            .clip(shape)
            .background(animColor)
            .padding(16.dp),
        content = content
    )
}

fun pieneGroupedItemShape(index: Int, totalCount: Int): RoundedCornerShape {
    if (totalCount <= 1) return RoundedCornerShape(20.dp)
    val outer = 20.dp
    val inner = 5.dp
    return when (index) {
        0 -> RoundedCornerShape(topStart = outer, topEnd = outer, bottomStart = inner, bottomEnd = inner)
        totalCount - 1 -> RoundedCornerShape(topStart = inner, topEnd = inner, bottomStart = outer, bottomEnd = outer)
        else -> RoundedCornerShape(inner)
    }
}

@Composable
fun PieneIconBadge(
    icon: ImageVector,
    highlighted: Boolean = false,
    size: Dp = 42.dp,
    roundedSquare: Boolean = false
) {
    val bg by animateColorAsState(
        targetValue = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "badgeBg"
    )
    val fg by animateColorAsState(
        targetValue = if (highlighted) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "badgeFg"
    )
    val badgeScale by animateFloatAsState(
        targetValue = if (highlighted) 1.05f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "badgeScale"
    )
    val badgeShape = if (roundedSquare) RoundedCornerShape(12.dp) else CircleShape
    Box(
        modifier = Modifier
            .size(size)
            .graphicsLayer {
                scaleX = badgeScale
                scaleY = badgeScale
            }
            .clip(badgeShape)
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(size * 0.52f)
        )
    }
}

@Composable
fun PieneSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
            checkedTrackColor = MaterialTheme.colorScheme.primary,
            uncheckedThumbColor = MaterialTheme.colorScheme.outline,
            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            uncheckedBorderColor = MaterialTheme.colorScheme.outlineVariant
        )
    )
}

@Composable
fun PieneSwitchCardRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .pieneBounceClickable(pressedScale = 0.98f) { onCheckedChange(!checked) }
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PieneIconBadge(icon = icon)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(12.dp))
        PieneSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun PieneActionCardRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .pieneBounceClickable(pressedScale = 0.98f, onClick = onClick)
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PieneIconBadge(icon = icon)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(10.dp))
        if (trailing != null) {
            trailing()
        } else {
            Icon(
                imageVector = PieneIcons.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun PieneExpressiveSlider(
    title: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val fraction = ((value - valueRange.start) / (valueRange.endInclusive - valueRange.start)).coerceIn(0f, 1f)
    val animatedFraction by animateFloatAsState(
        targetValue = fraction,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessHigh
        ),
        label = "sliderFraction"
    )
    var widthPx by remember { mutableFloatStateOf(1f) }
    val activeColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(14.dp))
        ComposeCanvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
                .pointerInput(valueRange) {
                    detectTapGestures { offset ->
                        val f = (offset.x / widthPx).coerceIn(0f, 1f)
                        onValueChange(valueRange.start + f * (valueRange.endInclusive - valueRange.start))
                    }
                }
                .pointerInput(valueRange) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        val f = (change.position.x / widthPx).coerceIn(0f, 1f)
                        onValueChange(valueRange.start + f * (valueRange.endInclusive - valueRange.start))
                    }
                }
        ) {
            val trackH = 12.dp.toPx()
            val cy = size.height / 2f
            val top = cy - trackH / 2f
            val thumbX = (size.width * animatedFraction).coerceIn(8.dp.toPx(), size.width - 8.dp.toPx())
            val gap = 6.dp.toPx()

            // Active filled bar
            val activeW = (thumbX - gap).coerceAtLeast(0f)
            if (activeW > 0f) {
                drawRoundRect(
                    color = activeColor,
                    topLeft = Offset(0f, top),
                    size = Size(activeW, trackH),
                    cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                )
            }

            // Inactive track bar
            val rightStart = (thumbX + gap).coerceAtMost(size.width)
            val rightW = (size.width - rightStart).coerceAtLeast(0f)
            if (rightW > 0f) {
                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(rightStart, top),
                    size = Size(rightW, trackH),
                    cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                )
                // Tiny end dot like Material 3 Expressive slider in screenshots
                drawCircle(
                    color = activeColor.copy(alpha = 0.65f),
                    radius = 2.dp.toPx(),
                    center = Offset(size.width - 6.dp.toPx(), cy)
                )
            }

            // Crisp vertical thumb handle
            drawLine(
                color = activeColor,
                start = Offset(thumbX, cy - 11.dp.toPx()),
                end = Offset(thumbX, cy + 11.dp.toPx()),
                strokeWidth = 3.5.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}

data class PieneOption<T>(
    val value: T,
    val icon: ImageVector,
    val label: String,
    val subtitle: String? = null
)

enum class PienePillLayout {
    /** Vertical list of icon-badge rows + label + optional subtitle + check on selection. */
    VERTICAL,
    /** Compact horizontal chips (icons optional) — original look. */
    HORIZONTAL
}

@Composable
fun <T> PieneSegmentedPills(
    options: List<PieneOption<T>>,
    selected: T?,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    layout: PienePillLayout = PienePillLayout.VERTICAL
) {
    when (layout) {
        PienePillLayout.HORIZONTAL -> horizontalPills(options, selected, onSelect, modifier)
        PienePillLayout.VERTICAL -> verticalOptionList(options, selected, onSelect, modifier)
    }
}

@Composable
private fun <T> horizontalPills(
    options: List<PieneOption<T>>,
    selected: T?,
    onSelect: (T) -> Unit,
    modifier: Modifier
) {
    // Inset well: a step darker than the enclosing card (surfaceContainer) by
    // lerping its color toward black — a recessed panel that works in any theme.
    val wellColor = lerp(MaterialTheme.colorScheme.surfaceContainer, Color.Black, 0.10f)
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        options.forEach { option ->
            val isSelected = selected != null && option.value == selected
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        if (isSelected) MaterialTheme.colorScheme.primaryContainer
                        else wellColor
                    )
                    .pieneBounceClickable(pressedScale = 0.985f) { onSelect(option.value) }
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = option.icon,
                    contentDescription = null,
                    tint = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                      else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = option.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun <T> verticalOptionList(
    options: List<PieneOption<T>>,
    selected: T?,
    onSelect: (T) -> Unit,
    modifier: Modifier
) {
    // Inset well: a step darker than the enclosing card by lerping its own color
    // toward black (0.10f) — the same recessed panel used by the horizontal
    // pills and handle tiles, kept identical so every selector matches.
    val cardColor = MaterialTheme.colorScheme.surfaceContainer
    val wellColor = lerp(cardColor, Color.Black, 0.10f)
    val rowShape = RoundedCornerShape(16.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(wellColor)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                shape = RoundedCornerShape(20.dp)
            )
            .padding(8.dp)
    ) {
        options.forEachIndexed { index, option ->
            val isSelected = selected != null && option.value == selected
            // Smooth tone + text/color transition on selection change
            val bgColor by animateColorAsState(
                targetValue = if (isSelected) MaterialTheme.colorScheme.primaryContainer else wellColor,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "rowBg$index"
            )
            val titleColor by animateColorAsState(
                targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                animationSpec = tween(240),
                label = "rowTitle$index"
            )
            val check by animateFloatAsState(
                targetValue = if (isSelected) 1f else 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                ),
                label = "rowCheck$index"
            )
            if (index > 0) Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(rowShape)
                    .background(bgColor)
                    .pieneBounceClickable(pressedScale = 0.985f) { onSelect(option.value) }
                    .padding(horizontal = 12.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PieneIconBadge(icon = option.icon, highlighted = isSelected, size = 38.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = option.label,
                        style = MaterialTheme.typography.titleMedium,
                        color = titleColor,
                        maxLines = 1
                    )
                    if (!option.subtitle.isNullOrBlank()) {
                        Text(
                            text = option.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isSelected) titleColor.copy(alpha = 0.8f)
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                // Check fades + scales in with a bouncy expressive spring
                if (check > 0.01f) {
                    Icon(
                        imageVector = PieneIcons.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = check),
                        modifier = Modifier
                            .size(20.dp * (0.6f + 0.4f * check))
                    )
                }
            }
        }
    }
}

@Composable
fun PieneFloatingBottomBar(
    currentTab: MainTab,
    onSelectTab: (MainTab) -> Unit,
    onQuickPractice: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 30.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Floating pill tab container with expressive morphing highlight expansion
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(999.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(999.dp)
                )
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            MainTab.entries.forEach { tab ->
                val selected = tab == currentTab
                val pillBg by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "tabBg"
                )
                val contentTint by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "tabTint"
                )
                val horizPad by animateDpAsState(
                    targetValue = if (selected) 14.dp else 11.dp,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "tabPad"
                )
                val iconScale by animateFloatAsState(
                    targetValue = if (selected) 1.08f else 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "tabIconScale"
                )

                Row(
                    modifier = Modifier
                        .pieneBounceClickable(pressedScale = 0.93f) { onSelectTab(tab) }
                        .clip(RoundedCornerShape(999.dp))
                        .background(pillBg)
                        .animateContentSize(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioLowBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        )
                        .padding(horizontal = horizPad, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                        tint = contentTint,
                        modifier = Modifier
                            .size(22.dp)
                            .graphicsLayer {
                                scaleX = iconScale
                                scaleY = iconScale
                            }
                    )
                    AnimatedVisibility(
                        visible = selected,
                        enter = expandHorizontally(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioLowBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            ),
                            expandFrom = Alignment.Start
                        ) + fadeIn(tween(180)),
                        exit = shrinkHorizontally(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMedium
                            ),
                            shrinkTowards = Alignment.Start
                        ) + fadeOut(tween(110))
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = contentTint,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
