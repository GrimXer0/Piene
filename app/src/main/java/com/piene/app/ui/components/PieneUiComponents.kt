package com.piene.app.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.piene.app.model.BuiltInAction
import com.piene.app.model.ModuleType
import com.piene.app.model.PieSliceItem
import com.piene.app.model.SliceKind
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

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
    "light", "flashlight" -> PieneIcons.Flashlight
    "moon", "bedtime" -> PieneIcons.Bedtime
    "dnd" -> PieneIcons.Dnd
    "car" -> PieneIcons.DirectionsCar
    "wifi" -> PieneIcons.Wifi
    "bluetooth" -> PieneIcons.Nfc
    "volume" -> PieneIcons.VolumeUp
    "alarm" -> PieneIcons.Alarm
    "heart" -> PieneIcons.Heart
    else -> PieneIcons.Apps
}

fun sliceIcon(slice: PieSliceItem, ringIconKey: String? = null): ImageVector = when (slice.kind) {
    SliceKind.ACTION -> slice.action?.let { actionIcon(it) } ?: PieneIcons.Bolt
    SliceKind.MODULE -> slice.module?.let { moduleIcon(it) } ?: PieneIcons.Disc
    SliceKind.RING -> ringIconForKey(ringIconKey)
    SliceKind.APP -> PieneIcons.Apps
    SliceKind.SHORTCUT -> PieneIcons.Shortcut
    SliceKind.SMART_TRIGGER -> ringIconForKey(slice.smartIconKey ?: "bolt")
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
    val colorScheme = MaterialTheme.colorScheme
    val outerCorner = 20.dp
    val innerCorner = 6.dp
    val total = options.size

    Column(
        modifier = modifier
            .fillMaxWidth()
            .selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(2.5.dp)
    ) {
        options.forEachIndexed { index, option ->
            val isSelected = selected != null && option.value == selected
            val isFirst = index == 0
            val isLast = index == total - 1

            // Material 3 Expressive segmented shape morph: inner seams round out on selection
            val topCorner by animateDpAsState(
                targetValue = if (isFirst || isSelected) outerCorner else innerCorner,
                animationSpec = spring(
                    dampingRatio = 0.78f,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "rowTopCorner$index"
            )
            val bottomCorner by animateDpAsState(
                targetValue = if (isLast || isSelected) outerCorner else innerCorner,
                animationSpec = spring(
                    dampingRatio = 0.78f,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "rowBottomCorner$index"
            )
            val rowShape = RoundedCornerShape(
                topStart = topCorner,
                topEnd = topCorner,
                bottomStart = bottomCorner,
                bottomEnd = bottomCorner
            )

            // Semantic M3 tonal container surfaces (no hardcoded black lerp)
            val bgColor by animateColorAsState(
                targetValue = if (isSelected) colorScheme.primaryContainer
                else colorScheme.surfaceContainerHigh,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "rowBg$index"
            )
            val titleColor by animateColorAsState(
                targetValue = if (isSelected) colorScheme.onPrimaryContainer
                else colorScheme.onSurface,
                animationSpec = tween(200),
                label = "rowTitle$index"
            )
            val subtitleColor by animateColorAsState(
                targetValue = if (isSelected) colorScheme.onPrimaryContainer.copy(alpha = 0.80f)
                else colorScheme.onSurfaceVariant,
                animationSpec = tween(200),
                label = "rowSubtitle$index"
            )
            val checkProgress by animateFloatAsState(
                targetValue = if (isSelected) 1f else 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                ),
                label = "rowCheck$index"
            )

            val interactionSource = remember { MutableInteractionSource() }
            val pressed by interactionSource.collectIsPressedAsState()
            val pressScale by animateFloatAsState(
                targetValue = if (pressed) 0.985f else 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                ),
                label = "rowPress$index"
            )
            val tagKey = option.label.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .graphicsLayer {
                        scaleX = pressScale
                        scaleY = pressScale
                    }
                    .clip(rowShape)
                    .background(bgColor)
                    .selectable(
                        selected = isSelected,
                        onClick = { onSelect(option.value) },
                        role = Role.RadioButton,
                        interactionSource = interactionSource,
                        indication = ripple(
                            color = if (isSelected) colorScheme.onPrimaryContainer else colorScheme.primary
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .testTag("vertical_option_$tagKey"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PieneIconBadge(
                    icon = option.icon,
                    highlighted = isSelected,
                    size = 40.dp
                )
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = option.label,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = titleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!option.subtitle.isNullOrBlank()) {
                        Spacer(Modifier.height(1.dp))
                        Text(
                            text = option.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = subtitleColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                // Fixed-width M3 single-choice radio -> filled check badge (zero horizontal reflow)
                val ringOutlineColor = colorScheme.outline.copy(alpha = 0.72f)
                val badgeFillColor = colorScheme.primary
                val checkStrokeColor = colorScheme.onPrimary
                ComposeCanvas(modifier = Modifier.size(22.dp)) {
                    val p = checkProgress.coerceIn(0f, 1.15f)
                    val clampedP = p.coerceIn(0f, 1f)
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val maxR = size.minDimension / 2f

                    // Unselected M3 radio ring fades out as filled check circle scales in
                    val ringAlpha = (1f - clampedP * 1.4f).coerceIn(0f, 1f)
                    if (ringAlpha > 0.01f) {
                        val strokePx = 1.8.dp.toPx()
                        drawCircle(
                            color = ringOutlineColor.copy(alpha = ringOutlineColor.alpha * ringAlpha),
                            radius = maxR - strokePx / 2f,
                            center = Offset(cx, cy),
                            style = Stroke(width = strokePx)
                        )
                    }

                    // Selected M3 filled primary circle + crisp onPrimary checkmark
                    if (p > 0.01f) {
                        val fillR = (maxR * (0.45f + 0.55f * p)).coerceAtMost(maxR * 1.06f)
                        drawCircle(
                            color = badgeFillColor.copy(alpha = clampedP),
                            radius = fillR,
                            center = Offset(cx, cy)
                        )
                        val checkAlpha = ((clampedP - 0.25f) / 0.75f).coerceIn(0f, 1f)
                        if (checkAlpha > 0.01f) {
                            val checkPath = Path().apply {
                                moveTo(cx - maxR * 0.40f, cy + maxR * 0.02f)
                                lineTo(cx - maxR * 0.12f, cy + maxR * 0.30f)
                                lineTo(cx + maxR * 0.42f, cy - maxR * 0.26f)
                            }
                            drawPath(
                                path = checkPath,
                                color = checkStrokeColor.copy(alpha = checkAlpha),
                                style = Stroke(
                                    width = 2.1.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }
                    }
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
    val tabs = MainTab.entries
    val colorScheme = MaterialTheme.colorScheme
    val pillColor = colorScheme.primaryContainer
    val activeTint = colorScheme.onPrimaryContainer
    val idleTint = colorScheme.onSurfaceVariant
    val extraWeight = 1.05f

    // Single synchronized spring curve for both slot weights and the sliding highlight pill
    // so total weight stays mathematically constant on every frame with zero jitter.
    val barSpring = remember {
        spring<Float>(
            dampingRatio = 0.86f,
            stiffness = 380f
        )
    }

    val tabProgress = tabs.map { tab ->
        animateFloatAsState(
            targetValue = if (tab == currentTab) 1f else 0f,
            animationSpec = barSpring,
            label = "tabProgress_${tab.name}"
        )
    }

    val pillPos by animateFloatAsState(
        targetValue = currentTab.ordinal.toFloat(),
        animationSpec = barSpring,
        label = "tabPillPos"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Floating pill tab container with continuous fluid sliding highlight pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(999.dp))
                .background(colorScheme.surfaceContainerHigh)
                .border(
                    width = 1.dp,
                    color = colorScheme.outlineVariant.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(999.dp)
                )
                .padding(6.dp)
                .selectableGroup()
                .drawBehind {
                    val count = tabs.size
                    val lefts = FloatArray(count)
                    val widths = FloatArray(count)
                    var totalWeight = 0f
                    for (i in 0 until count) {
                        totalWeight += 1f + extraWeight * tabProgress[i].value.coerceIn(0f, 1f)
                    }
                    val safeTotal = totalWeight.coerceAtLeast(1f)
                    var x = 0f
                    for (i in 0 until count) {
                        val w = size.width * ((1f + extraWeight * tabProgress[i].value.coerceIn(0f, 1f)) / safeTotal)
                        lefts[i] = x
                        widths[i] = w
                        x += w
                    }
                    val clampedPos = pillPos.coerceIn(0f, (count - 1).toFloat())
                    val idxLow = floor(clampedPos).toInt().coerceIn(0, count - 1)
                    val idxHigh = ceil(clampedPos).toInt().coerceIn(0, count - 1)
                    val frac = clampedPos - idxLow
                    val pillLeft = lefts[idxLow] + (lefts[idxHigh] - lefts[idxLow]) * frac
                    val pillWidth = widths[idxLow] + (widths[idxHigh] - widths[idxLow]) * frac
                    val cornerR = size.height / 2f
                    drawRoundRect(
                        color = pillColor,
                        topLeft = Offset(pillLeft, 0f),
                        size = Size(pillWidth, size.height),
                        cornerRadius = CornerRadius(cornerR, cornerR)
                    )
                },
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEachIndexed { index, tab ->
                val selected = tab == currentTab
                val progress = tabProgress[index].value.coerceIn(0f, 1f)
                val contentTint = lerp(idleTint, activeTint, progress)

                val interactionSource = remember { MutableInteractionSource() }
                val pressed by interactionSource.collectIsPressedAsState()
                val pressScale by animateFloatAsState(
                    targetValue = if (pressed) 0.94f else 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "tabPress_${tab.name}"
                )

                Box(
                    modifier = Modifier
                        .weight(1f + extraWeight * progress)
                        .height(48.dp)
                        .graphicsLayer {
                            scaleX = pressScale
                            scaleY = pressScale
                        }
                        .clip(RoundedCornerShape(999.dp))
                        .selectable(
                            selected = selected,
                            onClick = { onSelectTab(tab) },
                            role = Role.Tab,
                            interactionSource = interactionSource,
                            indication = ripple(
                                color = if (selected) activeTint else colorScheme.primary
                            )
                        )
                        .testTag("nav_tab_${tab.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            tint = contentTint,
                            modifier = Modifier
                                .size(22.dp)
                                .graphicsLayer {
                                    val s = 1f + 0.06f * progress
                                    scaleX = s
                                    scaleY = s
                                }
                        )
                        // Zero-recomposition layout-phase label reveal synced 1:1 with the sliding pill
                        Box(
                            modifier = Modifier
                                .layout { measurable, constraints ->
                                    val placeable = measurable.measure(constraints.copy(minWidth = 0))
                                    val w = (placeable.width * progress).roundToInt()
                                    layout(w, placeable.height) {
                                        if (w > 0) {
                                            placeable.placeRelativeWithLayer(0, 0) {
                                                alpha = ((progress - 0.20f) / 0.80f).coerceIn(0f, 1f)
                                                translationX = (1f - progress) * (-6.dp.toPx())
                                            }
                                        }
                                    }
                                }
                                .clipToBounds()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = contentTint,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
