package com.piene.app.model

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
enum class SliceKind {
    ACTION,
    MODULE,
    RING,
    APP,
    SHORTCUT
}

@Serializable
enum class BuiltInAction(
    val title: String,
    val description: String,
    val category: ActionCategory,
    val needsShevery: Boolean = false,
    val suggested: Boolean = false
) {
    // Navigation (standard Accessibility / Android APIs)
    BACK("Back", "Goes back one screen", ActionCategory.NAVIGATION, suggested = true),
    HOME("Home", "Goes to your home screen", ActionCategory.NAVIGATION),
    RECENTS("Recents", "Opens recent apps overview", ActionCategory.NAVIGATION),
    PREVIOUS_APP("Previous app", "Jumps to the last app you used", ActionCategory.NAVIGATION),
    NOTIFICATIONS("Notifications", "Opens the notification shade", ActionCategory.NAVIGATION),
    QUICK_SETTINGS("Quick Settings", "Opens the quick settings panel", ActionCategory.NAVIGATION),
    CLEAR_NOTIFICATIONS("Clear notifications", "Dismisses every notification", ActionCategory.NAVIGATION),
    WIFI_PANEL("Wi-Fi & internet", "Wi-Fi and mobile data in one place", ActionCategory.NAVIGATION),
    NFC_PANEL("NFC panel", "Turn NFC on or off", ActionCategory.NAVIGATION),
    VOLUME_PANEL("Volume panel", "Every volume slider at once", ActionCategory.NAVIGATION),
    ALL_APPS("All apps", "Opens your app drawer", ActionCategory.NAVIGATION),
    CLOSE_PANEL("Close panel", "Closes notifications and Quick Settings", ActionCategory.NAVIGATION),

    // Navigation (Shevery privileged actions)
    FORWARD("Forward", "Goes forward a page in your browser", ActionCategory.NAVIGATION, needsShevery = true),
    MENU_KEY("Menu key", "Opens the menu of the app you're in", ActionCategory.NAVIGATION, needsShevery = true),
    SEARCH_KEY("Search key", "Presses the search key", ActionCategory.NAVIGATION, needsShevery = true),
    CLOSE_APP("Close app", "Closes the app you're in", ActionCategory.NAVIGATION, needsShevery = true),
    CLEAR_RECENT_APPS("Clear recent apps", "Closes every app in Recents, as Clear all does", ActionCategory.NAVIGATION, needsShevery = true),

    // Device
    SCREENSHOT("Screenshot", "Captures what's on screen", ActionCategory.DEVICE, suggested = true),
    LOCK_SCREEN("Lock screen", "Turns the screen off", ActionCategory.DEVICE, suggested = true),
    POWER_MENU("Power menu", "Restart, power off and more", ActionCategory.DEVICE),
    SPLIT_SCREEN("Split screen", "Shows two apps side by side", ActionCategory.DEVICE),
    FLASHLIGHT("Flashlight", "Toggles the camera torch", ActionCategory.DEVICE),
    ROTATE_TOGGLE("Auto-rotate", "Turns auto-rotate on or off", ActionCategory.DEVICE, needsShevery = true),
    ROTATE_LEFT("Rotate left", "Turns the screen to the left", ActionCategory.DEVICE, needsShevery = true),
    ADAPTIVE_BRIGHTNESS("Adaptive brightness", "Turns adaptive brightness on or off", ActionCategory.DEVICE),
    SCREEN_TIMEOUT("Screen timeout", "Changes how long the screen stays on", ActionCategory.DEVICE),
    DND("Do Not Disturb", "Silences calls and alerts", ActionCategory.DEVICE, suggested = true),
    SOUND_MODE("Sound mode", "Switch between ring, vibrate and silent", ActionCategory.DEVICE),
    VOLUME_UP("Volume up", "Turns the volume up", ActionCategory.DEVICE),
    VOLUME_DOWN("Volume down", "Turns the volume down", ActionCategory.DEVICE),
    MEDIA_MUTE("Mute", "Mutes media sound", ActionCategory.DEVICE),
    SHOW_VOLUME_SLIDER("Show volume slider", "Shows the volume slider", ActionCategory.DEVICE),
    NIGHT_LIGHT("Night Light", "Tints the screen warm for night", ActionCategory.DEVICE, needsShevery = true),
    EXTRA_DIM("Extra dim", "Dims below the lowest brightness", ActionCategory.DEVICE, needsShevery = true),
    COLOR_INVERSION("Color inversion", "Swaps light and dark colors", ActionCategory.DEVICE, needsShevery = true),
    GRAYSCALE("Grayscale", "Shows everything in black and white", ActionCategory.DEVICE, needsShevery = true),
    ANSWER_OR_HANG_UP("Answer or hang up", "Answers a ringing call or ends the one you're on", ActionCategory.DEVICE),
    ACCESSIBILITY_SHORTCUT("Accessibility shortcut", "Runs your accessibility shortcut", ActionCategory.DEVICE),
    ACCESSIBILITY_BUTTON("Accessibility button", "Does what your accessibility button does", ActionCategory.DEVICE),
    WIFI_TOGGLE("Wi-Fi", "Turns Wi-Fi on or off", ActionCategory.DEVICE, needsShevery = true),
    BLUETOOTH_TOGGLE("Bluetooth", "Turns Bluetooth on or off", ActionCategory.DEVICE, needsShevery = true),
    MOBILE_DATA_TOGGLE("Mobile data", "Turns mobile data on or off", ActionCategory.DEVICE, needsShevery = true),
    DARK_THEME_TOGGLE("Dark theme", "Switches between light and dark", ActionCategory.DEVICE, needsShevery = true),
    BATTERY_SAVER_TOGGLE("Battery Saver", "Turns Battery Saver on or off", ActionCategory.DEVICE, needsShevery = true),
    LOCATION_TOGGLE("Location", "Turns location on or off", ActionCategory.DEVICE, needsShevery = true),
    FORCE_STOP("Force stop", "Stops the app you're in", ActionCategory.DEVICE, needsShevery = true),
    RESTART("Restart", "Restarts your phone", ActionCategory.DEVICE, needsShevery = true),
    RESTART_RECOVERY("Restart to recovery", "Restarts into recovery mode", ActionCategory.DEVICE, needsShevery = true),
    RESTART_BOOTLOADER("Restart to bootloader", "Restarts into the bootloader", ActionCategory.DEVICE, needsShevery = true),
    KEY_ENTER("Enter key", "Sends a hardware Enter key press", ActionCategory.DEVICE, needsShevery = true),

    // Media
    MEDIA_PLAY_PAUSE("Play or pause", "Plays or pauses music and videos", ActionCategory.MEDIA, suggested = true),
    MEDIA_PREVIOUS("Previous track", "Skips to the previous song", ActionCategory.MEDIA),
    MEDIA_NEXT("Next track", "Skips to the next song", ActionCategory.MEDIA),
    MEDIA_OUTPUT("Media output", "Chooses where media plays", ActionCategory.MEDIA),

    // Text
    PAGE_UP("Page up", "Scrolls up one screen", ActionCategory.TEXT, needsShevery = true),
    PAGE_DOWN("Page down", "Scrolls down one screen", ActionCategory.TEXT, needsShevery = true),
    SCROLL_TO_TOP("Scroll to top", "Jumps to the top of the page", ActionCategory.TEXT, needsShevery = true),
    SCROLL_TO_BOTTOM("Scroll to bottom", "Jumps to the end of the page", ActionCategory.TEXT, needsShevery = true),
    SWITCH_KEYBOARD("Switch keyboard", "Changes to your next keyboard", ActionCategory.TEXT),

    // Open
    OPEN_WIFI_SETTINGS("Wi-Fi settings", "Opens Wi-Fi settings", ActionCategory.OPEN),
    OPEN_BLUETOOTH_SETTINGS("Bluetooth settings", "Opens Bluetooth settings", ActionCategory.OPEN),
    OPEN_BATTERY_SETTINGS("Battery settings", "Opens battery settings", ActionCategory.OPEN),
    OPEN_DATA_USAGE("Data usage", "Shows how much data you've used", ActionCategory.OPEN),
    OPEN_ASSISTANT("Assistant", "Opens your assistant", ActionCategory.OPEN),
    OPEN_WEB_SEARCH("Web search", "Searches the web", ActionCategory.OPEN),
    OPEN_APP_INFO("App info", "Opens info for the app you're in", ActionCategory.OPEN),
    OPEN_TIMER("Timer", "Opens your timer", ActionCategory.OPEN),
    OPEN_ALARMS("Alarms", "Opens your alarms", ActionCategory.OPEN),
    OPEN_HOTSPOT_SETTINGS("Hotspot settings", "Opens hotspot settings", ActionCategory.OPEN),
    OPEN_DISPLAY_SETTINGS("Display settings", "Opens display settings", ActionCategory.OPEN),
    OPEN_SOUND_SETTINGS("Sound settings", "Opens sound settings", ActionCategory.OPEN),
    OPEN_LOCATION_SETTINGS("Location settings", "Opens location settings", ActionCategory.OPEN),
    OPEN_MODES_SETTINGS("Modes settings", "Opens Modes and Do Not Disturb settings", ActionCategory.OPEN),
    OPEN_DEVELOPER_OPTIONS("Developer options", "Opens developer options", ActionCategory.OPEN),

    // Developer (Shevery privileged)
    DEV_LAYOUT_BOUNDS("Layout bounds", "Outlines every view on screen", ActionCategory.DEVELOPER, needsShevery = true),
    DEV_PROFILE_RENDERING("Profile rendering", "Bars for how long each frame takes", ActionCategory.DEVELOPER, needsShevery = true),
    DEV_GPU_OVERDRAW("GPU overdraw", "Colors what is drawn more than once", ActionCategory.DEVELOPER, needsShevery = true),
    DEV_VIEW_UPDATES("View updates", "Flashes what redraws", ActionCategory.DEVELOPER, needsShevery = true),
    DEV_LAYER_UPDATES("Layer updates", "Flashes hardware layers as they update", ActionCategory.DEVELOPER, needsShevery = true),
    DEV_SHOW_REFRESH_RATE("Show refresh rate", "Shows the screen's refresh rate", ActionCategory.DEVELOPER, needsShevery = true),
    DEV_DEMO_MODE("Demo mode", "A clean status bar for screenshots", ActionCategory.DEVELOPER, needsShevery = true),
    DEV_SHOW_TAPS("Show taps", "Shows where you touch", ActionCategory.DEVELOPER, needsShevery = true),
    DEV_POINTER_LOCATION("Pointer location", "Shows where you touch and its path", ActionCategory.DEVELOPER, needsShevery = true),
    DEV_ANIMATION_SPEED("Animation speed", "Cycles animations through normal, half and off", ActionCategory.DEVELOPER, needsShevery = true),
    DEV_WIRELESS_DEBUGGING("Wireless debugging", "Turns wireless debugging on or off", ActionCategory.DEVELOPER, needsShevery = true),
    DEV_STAY_AWAKE("Stay awake while charging", "Keeps the screen on while it charges", ActionCategory.DEVELOPER, needsShevery = true)
}

@Serializable
enum class ActionCategory(val label: String) {
    NAVIGATION("Navigation"),
    DEVICE("Device"),
    MEDIA("Media"),
    TEXT("Text"),
    OPEN("Open"),
    DEVELOPER("Developer")
}

@Serializable
enum class ModuleType(
    val title: String,
    val description: String
) {
    NOW_PLAYING("Now playing", "What's playing, its controls and a seek bar"),
    CALENDAR("Calendar", "What's left of your day, and a new event"),
    RECENT_APPS("Recent apps", "The apps you used last, to switch back in a swipe"),
    CURRENT_APP("Current app", "Force stop, App info and more for the app you're in"),
    MODES("Modes", "Switch Android / Pixel Modes via Shevery")
}

@Serializable
data class HoldSliceAction(
    val kind: SliceKind,
    val label: String,
    val subtitle: String = "",
    val action: BuiltInAction? = null,
    val appPackage: String? = null,
    val shortcutId: String? = null,
    val shortcutIntentUri: String? = null
) {
    fun toExecutableSlice(): PieSliceItem = PieSliceItem(
        id = "hold_$label",
        kind = kind,
        label = label,
        subtitle = subtitle,
        action = action,
        appPackage = appPackage,
        shortcutId = shortcutId,
        shortcutIntentUri = shortcutIntentUri
    )
}

@Serializable
data class PieSliceItem(
    val id: String = UUID.randomUUID().toString(),
    val kind: SliceKind,
    val label: String,
    val subtitle: String = "",
    val action: BuiltInAction? = null,
    val module: ModuleType? = null,
    val ringId: String? = null,
    val appPackage: String? = null,
    val shortcutId: String? = null,
    val shortcutIntentUri: String? = null,
    val hold: HoldSliceAction? = null
)

@Serializable
data class CustomRing(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val iconKey: String = "apps",
    val items: List<PieSliceItem> = emptyList()
)

@Serializable
enum class SliderKind(val label: String) {
    OFF("Off"),
    BRIGHTNESS("Brightness"),
    MEDIA_VOLUME("Media volume"),
    RING_VOLUME("Ring volume"),
    ALARM_VOLUME("Alarm volume"),
    FLASHLIGHT("Flashlight"),
    MEDIA_SEEK("Media seek")
}

@Serializable
enum class PieThemeId(val label: String) {
    EXPRESSIVE("Expressive"),
    SOLID("Solid"),
    NEURAL_EXPRESSIVE("Neural Expressive")
}

@Serializable
enum class PieColorStyle(val label: String) {
    TONAL("App theme colors · Tonal"),
    VIBRANT("App theme colors · Vibrant"),
    MONOCHROME("Monochrome")
}

@Serializable
enum class PieMotionStyle(val label: String, val subtitle: String) {
    FAN("Fan", "Opens as one"),
    RIPPLE("Ripple", "Middle first"),
    CASCADE("Cascade", "Slice by slice"),
    FLIP("Flip", "Turns face up"),
    GATHER("Gather", "Settles in"),
    SWEEP("Sweep", "Sweeps round"),
    SCALE("Scale", "Scales out"),
    FADE("Fade", "Fades in")
}

@Serializable
enum class PieCenterMode(val label: String) {
    EMPTY("Off"),
    CLOCK("Clock"),
    DATE_BATTERY("Battery"),
    DATE("Date")
}

@Serializable
enum class PieSoundMode(val label: String) {
    OFF("Off"),
    TILE("Tile"),
    PEBBLE("Pebble"),
    GLASS("Glass"),
    KEYS("Keys"),
    NOIR("Noir"),
    WOOD("Wood"),
    CLAY("Clay"),
    MATERIAL("Material"),
    CLICK("Click"),
    SOFT("Soft")
}

@Serializable
data class ThemeCustomization(
    val colorStyle: PieColorStyle = PieColorStyle.TONAL,
    val holePercent: Int = 42,
    val sliceGapDp: Int = 4,
    val cornerRadiusDp: Int = 17,
    val sliderBandThicknessDp: Int = 40,
    val shadowPercent: Int = 20,
    val shadowSoftnessPercent: Int = 50,
    val bevelEnabled: Boolean = false,
    val dimPercent: Int = 0,
    val iconSizeDp: Int = 26,
    val motionSpeedPercent: Int = 100,
    val motionStyle: PieMotionStyle = PieMotionStyle.FAN
)

@Serializable
data class LookConfig(
    val activeTheme: PieThemeId = PieThemeId.EXPRESSIVE,
    val expressive: ThemeCustomization = ThemeCustomization(
        colorStyle = PieColorStyle.TONAL,
        holePercent = 42,
        cornerRadiusDp = 17,
        shadowPercent = 20,
        dimPercent = 0,
        iconSizeDp = 26,
        motionSpeedPercent = 100,
        motionStyle = PieMotionStyle.FAN
    ),
    val solid: ThemeCustomization = ThemeCustomization(
        colorStyle = PieColorStyle.TONAL,
        holePercent = 42,
        sliceGapDp = 0,
        cornerRadiusDp = 18,
        shadowPercent = 20,
        dimPercent = 0,
        iconSizeDp = 26,
        motionSpeedPercent = 100,
        motionStyle = PieMotionStyle.FAN
    ),
    val neuralExpressive: ThemeCustomization = ThemeCustomization(
        colorStyle = PieColorStyle.TONAL,
        holePercent = 43,
        sliceGapDp = 5,
        cornerRadiusDp = 22,
        shadowPercent = 30,
        shadowSoftnessPercent = 72,
        bevelEnabled = true,
        dimPercent = 12,
        iconSizeDp = 26,
        motionSpeedPercent = 100,
        motionStyle = PieMotionStyle.RIPPLE
    ),
    val pieSizeDp: Int = 170,
    val fillTheEdge: Boolean = true,
    val centerMode: PieCenterMode = PieCenterMode.CLOCK,
    val showLabelInCenter: Boolean = false,
    val soundMode: PieSoundMode = PieSoundMode.OFF
) {
    fun currentCustomization(): ThemeCustomization = when (activeTheme) {
        PieThemeId.EXPRESSIVE -> expressive
        PieThemeId.SOLID -> solid
        PieThemeId.NEURAL_EXPRESSIVE -> neuralExpressive
    }

    fun withCurrentCustomization(updated: ThemeCustomization): LookConfig = when (activeTheme) {
        PieThemeId.EXPRESSIVE -> copy(expressive = updated)
        PieThemeId.SOLID -> copy(solid = updated)
        PieThemeId.NEURAL_EXPRESSIVE -> copy(neuralExpressive = updated)
    }

    fun resetActiveTheme(): LookConfig {
        val defaults = LookConfig()
        return when (activeTheme) {
            PieThemeId.EXPRESSIVE -> copy(expressive = defaults.expressive)
            PieThemeId.SOLID -> copy(solid = defaults.solid)
            PieThemeId.NEURAL_EXPRESSIVE -> copy(neuralExpressive = defaults.neuralExpressive)
        }
    }
}

@Serializable
enum class HandleShape(val label: String) {
    PILL("Pill"),
    THREAD("Thread"),
    GLOW("Glow"),
    BEADS("Beads"),
    DROP("Drop"),
    MOON("Moon"),
    TAB("Tab"),
    AURORA("Aurora")
}

@Serializable
enum class HandleColorMode(val label: String) {
    THEME("Theme"),
    ACCENT("Accent"),
    CONTRAST("Contrast"),
    CUSTOM("Custom")
}

@Serializable
data class HandleConfig(
    val leftEdgeEnabled: Boolean = true,
    val rightEdgeEnabled: Boolean = true,
    val lengthDp: Int = 90,
    val thicknessDp: Int = 6,
    val heightPercent: Int = 40,
    val sameOnBothSides: Boolean = true,
    val rightLengthDp: Int = 90,
    val rightThicknessDp: Int = 6,
    val rightHeightPercent: Int = 40,
    val shape: HandleShape = HandleShape.PILL,
    val colorMode: HandleColorMode = HandleColorMode.THEME,
    val customColorArgb: Long = 0xFFF4B8A0L,
    val visibilityPercent: Int = 35,
    val stayAboveKeyboard: Boolean = true
)

@Serializable
enum class AppThemeMode(val label: String) {
    LIGHT("Light"),
    DARK("Dark"),
    SYSTEM("System")
}

@Serializable
enum class HapticStrength(val label: String) {
    LIGHT("Light"),
    MEDIUM("Medium"),
    STRONG("Strong")
}

@Serializable
data class SettingsConfig(
    val pauseForGames: Boolean = true,
    val pauseForVideo: Boolean = true,
    val pauseInLandscape: Boolean = false,
    val pauseOnLockScreen: Boolean = true,
    val excludedPackages: List<String> = emptyList(),
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val dynamicTheme: Boolean = false,
    val seedIndex: Int = 3, // Default warm terracotta/peach matching screenshots
    val hapticFeedback: Boolean = true,
    val hapticStrength: HapticStrength = HapticStrength.MEDIUM,
    val flickToSelect: Boolean = true,
    val centerTooltip: Boolean = false,
    val holdDelayMs: Int = 0,
    val hideFromRecents: Boolean = false
)

@Serializable
enum class NowPlayingSeekStyle(val label: String) {
    WAVY("Wavy"),
    STRAIGHT("Straight"),
    OFF("Off")
}

@Serializable
enum class NowPlayingCoverMode(val label: String) {
    IN_CENTER("In the center"),
    OFF("Off")
}

@Serializable
enum class NowPlayingSliceMode(val label: String) {
    COVER("The cover"),
    ICON("Icon")
}

@Serializable
data class NowPlayingModuleConfig(
    val seekStyle: NowPlayingSeekStyle = NowPlayingSeekStyle.WAVY,
    val coverMode: NowPlayingCoverMode = NowPlayingCoverMode.IN_CENTER,
    val sliceMode: NowPlayingSliceMode = NowPlayingSliceMode.COVER
)

@Serializable
data class PieneConfig(
    val schemaVersion: Int = 7,
    val enabled: Boolean = true,
    val paused: Boolean = false,
    val slices: List<PieSliceItem> = defaultSlices(),
    val rings: List<CustomRing> = defaultRings(),
    val outerRingEnabled: Boolean = false,
    val outerRingId: String? = null,
    val topSlider: SliderKind = SliderKind.BRIGHTNESS,
    val middleSlider: SliderKind = SliderKind.OFF,
    val bottomSlider: SliderKind = SliderKind.MEDIA_VOLUME,
    val sliderTapToSet: Boolean = true,
    val nowPlaying: NowPlayingModuleConfig = NowPlayingModuleConfig(),
    val hiddenModeIds: Set<String> = emptySet(),
    val look: LookConfig = LookConfig(),
    val handle: HandleConfig = HandleConfig(),
    val settings: SettingsConfig = SettingsConfig()
) {
    companion object {
        const val MAX_SLICES = 7
        const val MAX_RING_ITEMS = 7

        fun defaultRings(): List<CustomRing> = listOf(
            CustomRing(
                id = "ring_apps",
                name = "Apps",
                iconKey = "apps",
                items = listOf(
                    PieSliceItem(
                        id = "ring_apps_all",
                        kind = SliceKind.ACTION,
                        label = "All apps",
                        subtitle = "Navigation",
                        action = BuiltInAction.ALL_APPS
                    ),
                    PieSliceItem(
                        id = "ring_apps_prev",
                        kind = SliceKind.ACTION,
                        label = "Previous app",
                        subtitle = "Navigation",
                        action = BuiltInAction.PREVIOUS_APP
                    ),
                    PieSliceItem(
                        id = "ring_apps_split",
                        kind = SliceKind.ACTION,
                        label = "Split screen",
                        subtitle = "Device",
                        action = BuiltInAction.SPLIT_SCREEN
                    ),
                    PieSliceItem(
                        id = "ring_apps_shot",
                        kind = SliceKind.ACTION,
                        label = "Screenshot",
                        subtitle = "Device",
                        action = BuiltInAction.SCREENSHOT
                    ),
                    PieSliceItem(
                        id = "ring_apps_lock",
                        kind = SliceKind.ACTION,
                        label = "Lock screen",
                        subtitle = "Device",
                        action = BuiltInAction.LOCK_SCREEN
                    )
                )
            ),
            CustomRing(
                id = "ring_navigation",
                name = "Navigation",
                iconKey = "navigation",
                items = listOf(
                    PieSliceItem(
                        id = "ring_nav_back",
                        kind = SliceKind.ACTION,
                        label = "Back",
                        subtitle = "Navigation",
                        action = BuiltInAction.BACK
                    ),
                    PieSliceItem(
                        id = "ring_nav_forward",
                        kind = SliceKind.ACTION,
                        label = "Forward",
                        subtitle = "Shevery",
                        action = BuiltInAction.FORWARD
                    ),
                    PieSliceItem(
                        id = "ring_nav_menu",
                        kind = SliceKind.ACTION,
                        label = "Menu key",
                        subtitle = "Shevery",
                        action = BuiltInAction.MENU_KEY
                    ),
                    PieSliceItem(
                        id = "ring_nav_search",
                        kind = SliceKind.ACTION,
                        label = "Search key",
                        subtitle = "Shevery",
                        action = BuiltInAction.SEARCH_KEY
                    )
                )
            ),
            CustomRing(
                id = "ring_media",
                name = "Media",
                iconKey = "media",
                items = listOf(
                    PieSliceItem(
                        id = "ring_media_prev",
                        kind = SliceKind.ACTION,
                        label = "Previous track",
                        subtitle = "Media",
                        action = BuiltInAction.MEDIA_PREVIOUS
                    ),
                    PieSliceItem(
                        id = "ring_media_play",
                        kind = SliceKind.ACTION,
                        label = "Play or pause",
                        subtitle = "Media",
                        action = BuiltInAction.MEDIA_PLAY_PAUSE
                    ),
                    PieSliceItem(
                        id = "ring_media_next",
                        kind = SliceKind.ACTION,
                        label = "Next track",
                        subtitle = "Media",
                        action = BuiltInAction.MEDIA_NEXT
                    )
                )
            )
        )

        fun defaultSlices(): List<PieSliceItem> = listOf(
            PieSliceItem(
                id = "slice_qs",
                kind = SliceKind.ACTION,
                label = "Quick Settings",
                subtitle = "Navigation",
                action = BuiltInAction.QUICK_SETTINGS
            ),
            PieSliceItem(
                id = "slice_notif",
                kind = SliceKind.ACTION,
                label = "Notifications",
                subtitle = "Navigation",
                action = BuiltInAction.NOTIFICATIONS
            ),
            PieSliceItem(
                id = "slice_home",
                kind = SliceKind.ACTION,
                label = "Home",
                subtitle = "Navigation",
                action = BuiltInAction.HOME
            ),
            PieSliceItem(
                id = "slice_recents",
                kind = SliceKind.ACTION,
                label = "Recents",
                subtitle = "Navigation",
                action = BuiltInAction.RECENTS
            ),
            PieSliceItem(
                id = "slice_apps_ring",
                kind = SliceKind.RING,
                label = "Apps",
                subtitle = "Ring · 5 buttons",
                ringId = "ring_apps"
            )
        )
    }

    fun sliderSummary(): String {
        val parts = listOf(topSlider, middleSlider, bottomSlider).filter { it != SliderKind.OFF }
        return when (parts.size) {
            0 -> "Off"
            1 -> parts[0].label
            2 -> "${parts[0].label} and ${parts[1].label}"
            else -> "${parts[0].label}, ${parts[1].label} and ${parts[2].label}"
        }
    }

    fun handleEdgeSummary(): String = when {
        handle.leftEdgeEnabled && handle.rightEdgeEnabled -> "Both edges"
        handle.leftEdgeEnabled -> "Left edge"
        handle.rightEdgeEnabled -> "Right edge"
        else -> "None"
    }

    fun ringCountInPie(): Int = slices.count { it.kind == SliceKind.RING }
}
