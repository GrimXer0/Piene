package com.piene.app.engine

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.res.Configuration
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.location.LocationManager
import android.media.AudioManager
import android.media.session.MediaSessionManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.provider.AlarmClock
import android.provider.Settings
import android.view.KeyEvent
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import com.piene.app.extension.PieneSmartBridge
import com.piene.app.model.BuiltInAction
import com.piene.app.model.ModuleType
import com.piene.app.model.PieSliceItem
import com.piene.app.model.SliceKind
import com.piene.app.model.SliderKind
import com.piene.app.service.PieneAccessibilityService
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object ActionExecutor {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val torchCallbackRegistered = AtomicBoolean(false)

    @Volatile
    var isFlashlightOn: Boolean = false
        private set

    @Volatile
    private var cachedFlashCameraId: String? = null
    @Volatile
    private var cachedFlashCameraResolved: Boolean = false
    @Volatile
    private var cachedMaxTorchLevel: Int = -1

    @Volatile
    private var lastWrittenBrightness: Int = -1
    @Volatile
    private var lastWrittenTorchLevel: Int = -1
    @Volatile
    private var lastMediaSeekDispatchMs: Long = 0L

    @Volatile
    private var pendingSheveryBrightness: Int = -1
    private var sheveryBrightnessJob: Job? = null

    fun ensureTorchCallback(context: Context) {
        if (!torchCallbackRegistered.compareAndSet(false, true)) return
        val appCtx = context.applicationContext
        val cm = appCtx.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return
        runCatching {
            cm.registerTorchCallback(
                object : CameraManager.TorchCallback() {
                    override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                        isFlashlightOn = enabled
                    }
                },
                null
            )
        }.onFailure {
            torchCallbackRegistered.set(false)
        }
    }

    fun isSliceActive(context: Context, slice: PieSliceItem): Boolean = when (slice.kind) {
        SliceKind.ACTION -> slice.action?.let { isActionActive(context, it) } ?: false
        SliceKind.MODULE -> when (slice.module) {
            ModuleType.MODES -> isAnyModeOrDndActive(context)
            else -> false
        }
        SliceKind.SMART_TRIGGER -> PieneSmartBridge.isTriggerActive(
            slice.smartTriggerId ?: slice.id,
            slice.label
        )
        else -> false
    }

    private fun isAnyModeOrDndActive(context: Context): Boolean = runCatching {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm != null && nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
    }.getOrDefault(false)

    fun isActionActive(context: Context, action: BuiltInAction): Boolean {
        val cr = context.contentResolver
        return runCatching {
            when (action) {
                BuiltInAction.FLASHLIGHT -> {
                    ensureTorchCallback(context)
                    isFlashlightOn
                }
                BuiltInAction.DND -> isAnyModeOrDndActive(context)
                BuiltInAction.ROTATE_TOGGLE ->
                    Settings.System.getInt(cr, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
                BuiltInAction.ADAPTIVE_BRIGHTNESS ->
                    Settings.System.getInt(
                        cr,
                        Settings.System.SCREEN_BRIGHTNESS_MODE,
                        Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                    ) == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
                BuiltInAction.MEDIA_MUTE -> {
                    val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                    am != null && (am.isStreamMute(AudioManager.STREAM_MUSIC) || am.getStreamVolume(AudioManager.STREAM_MUSIC) == 0)
                }
                BuiltInAction.NIGHT_LIGHT ->
                    Settings.Secure.getInt(cr, "night_display_activated", 0) == 1
                BuiltInAction.EXTRA_DIM ->
                    Settings.Secure.getInt(cr, "reduce_bright_colors_activated", 0) == 1
                BuiltInAction.COLOR_INVERSION ->
                    Settings.Secure.getInt(cr, Settings.Secure.ACCESSIBILITY_DISPLAY_INVERSION_ENABLED, 0) == 1
                BuiltInAction.GRAYSCALE ->
                    Settings.Secure.getInt(cr, "accessibility_display_daltonizer_enabled", 0) == 1
                BuiltInAction.WIFI_TOGGLE ->
                    Settings.Global.getInt(cr, Settings.Global.WIFI_ON, 0) != 0
                BuiltInAction.BLUETOOTH_TOGGLE ->
                    Settings.Global.getInt(cr, Settings.Global.BLUETOOTH_ON, 0) != 0
                BuiltInAction.MOBILE_DATA_TOGGLE ->
                    Settings.Global.getInt(cr, "mobile_data", 0) != 0
                BuiltInAction.DARK_THEME_TOGGLE ->
                    (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
                BuiltInAction.BATTERY_SAVER_TOGGLE -> {
                    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                    pm?.isPowerSaveMode == true
                }
                BuiltInAction.LOCATION_TOGGLE -> {
                    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        lm?.isLocationEnabled == true
                    } else {
                        Settings.Secure.getInt(cr, Settings.Secure.LOCATION_MODE, Settings.Secure.LOCATION_MODE_OFF) != Settings.Secure.LOCATION_MODE_OFF
                    }
                }
                BuiltInAction.DEV_SHOW_TAPS ->
                    Settings.System.getInt(cr, "show_touches", 0) == 1
                BuiltInAction.DEV_POINTER_LOCATION ->
                    Settings.System.getInt(cr, "pointer_location", 0) == 1
                BuiltInAction.DEV_WIRELESS_DEBUGGING ->
                    Settings.Global.getInt(cr, "adb_wifi_enabled", 0) == 1
                BuiltInAction.DEV_STAY_AWAKE ->
                    Settings.Global.getInt(cr, Settings.Global.STAY_ON_WHILE_PLUGGED_IN, 0) != 0
                BuiltInAction.DEV_DEMO_MODE ->
                    Settings.Global.getInt(cr, "sysui_tuner_demo_on", 0) == 1
                BuiltInAction.DEV_SHOW_REFRESH_RATE ->
                    Settings.System.getInt(cr, "show_refresh_rate", 0) == 1
                else -> false
            }
        }.getOrDefault(false)
    }

    private fun isDeviceLocked(context: Context): Boolean {
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        return km?.isKeyguardLocked == true
    }

    private fun isAllowedOnLockScreen(action: BuiltInAction): Boolean {
        return when (action) {
            BuiltInAction.LOCK_SCREEN,
            BuiltInAction.FLASHLIGHT,
            BuiltInAction.MEDIA_PLAY_PAUSE,
            BuiltInAction.MEDIA_NEXT,
            BuiltInAction.MEDIA_PREVIOUS,
            BuiltInAction.VOLUME_UP,
            BuiltInAction.VOLUME_DOWN,
            BuiltInAction.MEDIA_MUTE,
            BuiltInAction.SOUND_MODE -> true
            else -> false
        }
    }

    fun executeSlice(context: Context, slice: PieSliceItem) {
        when (slice.kind) {
            SliceKind.ACTION -> {
                val action = slice.action ?: return
                executeAction(context, action)
            }
            SliceKind.APP -> {
                if (isDeviceLocked(context)) {
                    toast(context, "Unlock device first")
                    return
                }
                val pkg = slice.appPackage ?: return
                launchApp(context, pkg)
            }
            SliceKind.SHORTCUT -> {
                if (isDeviceLocked(context)) {
                    toast(context, "Unlock device first")
                    return
                }
                launchShortcut(
                    context = context,
                    packageName = slice.appPackage,
                    shortcutId = slice.shortcutId,
                    intentUri = slice.shortcutIntentUri
                )
            }
            SliceKind.SMART_TRIGGER -> {
                if (isDeviceLocked(context)) {
                    toast(context, "Unlock device first")
                    return
                }
                PieneSmartBridge.emitCustomTrigger(
                    context = context,
                    label = slice.label,
                    triggerId = slice.smartTriggerId ?: slice.id
                )
            }
            SliceKind.RING, SliceKind.MODULE -> {
                // Handled directly in the interactive pie overlay UI
            }
        }
    }

    fun executeAction(context: Context, action: BuiltInAction) {
        if (isDeviceLocked(context) && !isAllowedOnLockScreen(action)) {
            toast(context, "Unlock device first")
            return
        }
        val acc = PieneAccessibilityService.instance
        when (action) {
            BuiltInAction.BACK -> requireAccessibility(context, acc) {
                it.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
            }
            BuiltInAction.HOME -> requireAccessibility(context, acc) {
                it.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
            }
            BuiltInAction.RECENTS -> requireAccessibility(context, acc) {
                it.performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS)
            }
            BuiltInAction.PREVIOUS_APP -> {
                val prev = PieneAccessibilityService.previousForegroundPackage
                if (!prev.isNullOrBlank() && prev != context.packageName) {
                    launchApp(context, prev)
                } else {
                    requireAccessibility(context, acc) {
                        it.performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS)
                    }
                }
            }
            BuiltInAction.NOTIFICATIONS -> requireAccessibility(context, acc) {
                it.performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS)
            }
            BuiltInAction.QUICK_SETTINGS -> requireAccessibility(context, acc) {
                it.performGlobalAction(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS)
            }
            BuiltInAction.CLOSE_PANEL -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && acc != null) {
                    acc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
                } else {
                    acc?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
                }
            }
            BuiltInAction.CLEAR_NOTIFICATIONS -> {
                scope.launch {
                    val res = SheveryBridge.execFast(context, "cmd", "statusbar", "collapse")
                    if (res.isFailure) {
                        toast(context, "Enable Shevery or open notifications to clear all")
                    }
                }
            }
            BuiltInAction.WIFI_PANEL -> openPanel(context, Settings.Panel.ACTION_INTERNET_CONNECTIVITY, Settings.ACTION_WIFI_SETTINGS)
            BuiltInAction.NFC_PANEL -> openPanel(context, Settings.Panel.ACTION_NFC, Settings.ACTION_NFC_SETTINGS)
            BuiltInAction.VOLUME_PANEL -> openPanel(context, Settings.Panel.ACTION_VOLUME, Settings.ACTION_SOUND_SETTINGS)
            BuiltInAction.ALL_APPS -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && acc != null) {
                    acc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_ACCESSIBILITY_ALL_APPS)
                } else {
                    val home = Intent(Intent.ACTION_MAIN).apply {
                        addCategory(Intent.CATEGORY_HOME)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    runCatching { context.startActivity(home) }
                }
            }

            // Shevery-powered privileged actions
            BuiltInAction.FORWARD -> runSheveryAction(context, "Forward") {
                SheveryBridge.sendKeyEvent(context, KeyEvent.KEYCODE_FORWARD)
            }
            BuiltInAction.MENU_KEY -> runSheveryAction(context, "Menu key") {
                SheveryBridge.sendKeyEvent(context, KeyEvent.KEYCODE_MENU)
            }
            BuiltInAction.SEARCH_KEY -> runSheveryAction(context, "Search key") {
                SheveryBridge.sendKeyEvent(context, KeyEvent.KEYCODE_SEARCH)
            }
            BuiltInAction.KEY_ENTER -> runSheveryAction(context, "Enter key") {
                SheveryBridge.sendKeyEvent(context, KeyEvent.KEYCODE_ENTER)
            }
            BuiltInAction.CLOSE_APP -> {
                val target = PieneAccessibilityService.currentForegroundPackage
                if (target.isNullOrBlank() || target == context.packageName) {
                    toast(context, "No foreground app to close")
                } else {
                    runSheveryAction(context, "Close app") {
                        SheveryBridge.forceStopPackage(context, target)
                    }
                }
            }
            BuiltInAction.CLEAR_RECENT_APPS -> runSheveryAction(context, "Clear recent apps") {
                SheveryBridge.clearRecentApps(context)
            }
            BuiltInAction.ROTATE_TOGGLE -> runSheveryAction(context, "Auto-rotate") {
                SheveryBridge.toggleAutoRotate(context)
            }

            // Device actions
            BuiltInAction.SCREENSHOT -> requireAccessibility(context, acc) {
                it.performGlobalAction(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT)
            }
            BuiltInAction.LOCK_SCREEN -> requireAccessibility(context, acc) {
                it.performGlobalAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)
            }
            BuiltInAction.POWER_MENU -> requireAccessibility(context, acc) {
                it.performGlobalAction(AccessibilityService.GLOBAL_ACTION_POWER_DIALOG)
            }
            BuiltInAction.SPLIT_SCREEN -> requireAccessibility(context, acc) {
                it.performGlobalAction(AccessibilityService.GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN)
            }
            BuiltInAction.FLASHLIGHT -> toggleFlashlight(context)
            BuiltInAction.ROTATE_LEFT -> runSheveryAction(context, "Rotate left") {
                SheveryBridge.execFast(
                    context,
                    "sh", "-c",
                    "settings put system accelerometer_rotation 0; cur=\$(settings get system user_rotation); next=\$(( (cur + 1) % 4 )); settings put system user_rotation \$next"
                )
            }
            BuiltInAction.ADAPTIVE_BRIGHTNESS -> toggleAdaptiveBrightness(context)
            BuiltInAction.SCREEN_TIMEOUT -> cycleScreenTimeout(context)
            BuiltInAction.DND -> toggleDnd(context)
            BuiltInAction.SOUND_MODE -> cycleSoundMode(context)
            BuiltInAction.VOLUME_UP -> adjustVolume(context, AudioManager.ADJUST_RAISE)
            BuiltInAction.VOLUME_DOWN -> adjustVolume(context, AudioManager.ADJUST_LOWER)
            BuiltInAction.MEDIA_MUTE -> toggleMediaMute(context)
            BuiltInAction.SHOW_VOLUME_SLIDER -> adjustVolume(context, AudioManager.ADJUST_SAME)
            BuiltInAction.NIGHT_LIGHT -> toggleSecureSetting(context, "Night Light", "night_display_activated")
            BuiltInAction.EXTRA_DIM -> toggleSecureSetting(context, "Extra dim", "reduce_bright_colors_activated")
            BuiltInAction.COLOR_INVERSION -> toggleSecureSetting(context, "Color inversion", "accessibility_display_inversion_enabled")
            BuiltInAction.GRAYSCALE -> runSheveryAction(context, "Grayscale") {
                SheveryBridge.execFast(
                    context,
                    "sh", "-c",
                    "cur=\$(settings get secure accessibility_display_daltonizer_enabled); if [ \"\$cur\" = \"1\" ]; then settings put secure accessibility_display_daltonizer_enabled 0; else settings put secure accessibility_display_daltonizer 0; settings put secure accessibility_display_daltonizer_enabled 1; fi"
                )
            }
            BuiltInAction.ANSWER_OR_HANG_UP -> dispatchMediaKey(context, KeyEvent.KEYCODE_HEADSETHOOK)
            BuiltInAction.ACCESSIBILITY_SHORTCUT -> requireAccessibility(context, acc) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    it.performGlobalAction(AccessibilityService.GLOBAL_ACTION_ACCESSIBILITY_SHORTCUT)
                }
            }
            BuiltInAction.ACCESSIBILITY_BUTTON -> requireAccessibility(context, acc) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    it.performGlobalAction(AccessibilityService.GLOBAL_ACTION_ACCESSIBILITY_BUTTON)
                }
            }
            BuiltInAction.WIFI_TOGGLE -> runSheveryAction(context, "Wi-Fi") {
                SheveryBridge.execFast(
                    context,
                    "sh", "-c",
                    "cur=\$(settings get global wifi_on); if [ \"\$cur\" = \"1\" ]; then svc wifi disable; else svc wifi enable; fi"
                )
            }
            BuiltInAction.BLUETOOTH_TOGGLE -> runSheveryAction(context, "Bluetooth") {
                SheveryBridge.execFast(
                    context,
                    "sh", "-c",
                    "cur=\$(settings get global bluetooth_on); if [ \"\$cur\" = \"1\" ]; then svc bluetooth disable; else svc bluetooth enable; fi"
                )
            }
            BuiltInAction.MOBILE_DATA_TOGGLE -> runSheveryAction(context, "Mobile data") {
                SheveryBridge.execFast(
                    context,
                    "sh", "-c",
                    "cur=\$(settings get global mobile_data); if [ \"\$cur\" = \"1\" ]; then svc data disable; else svc data enable; fi"
                )
            }
            BuiltInAction.DARK_THEME_TOGGLE -> runSheveryAction(context, "Dark theme") {
                SheveryBridge.execFast(
                    context,
                    "sh", "-c",
                    "cur=\$(cmd uimode night); case \"\$cur\" in *yes*) cmd uimode night no ;; *) cmd uimode night yes ;; esac"
                )
            }
            BuiltInAction.BATTERY_SAVER_TOGGLE -> runSheveryAction(context, "Battery Saver") {
                SheveryBridge.execFast(
                    context,
                    "sh", "-c",
                    "cur=\$(settings get global low_power); if [ \"\$cur\" = \"1\" ]; then settings put global low_power 0; else settings put global low_power 1; fi"
                )
            }
            BuiltInAction.LOCATION_TOGGLE -> runSheveryAction(context, "Location") {
                SheveryBridge.execFast(
                    context,
                    "sh", "-c",
                    "cur=\$(settings get secure location_mode); if [ \"\$cur\" = \"0\" ]; then settings put secure location_mode 3; else settings put secure location_mode 0; fi"
                )
            }
            BuiltInAction.FORCE_STOP -> {
                val target = PieneAccessibilityService.currentForegroundPackage
                if (target.isNullOrBlank() || target == context.packageName) {
                    toast(context, "No foreground app to force stop")
                } else {
                    runSheveryAction(context, "Force stop") {
                        SheveryBridge.forceStopPackage(context, target)
                    }
                }
            }
            BuiltInAction.RESTART -> runSheveryAction(context, "Restart") {
                SheveryBridge.execFast(context, "svc", "power", "reboot")
            }
            BuiltInAction.RESTART_RECOVERY -> runSheveryAction(context, "Restart to recovery") {
                SheveryBridge.execFast(context, "svc", "power", "reboot", "recovery")
            }
            BuiltInAction.RESTART_BOOTLOADER -> runSheveryAction(context, "Restart to bootloader") {
                SheveryBridge.execFast(context, "svc", "power", "reboot", "bootloader")
            }

            // Media actions
            BuiltInAction.MEDIA_PLAY_PAUSE -> dispatchMediaKey(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            BuiltInAction.MEDIA_NEXT -> dispatchMediaKey(context, KeyEvent.KEYCODE_MEDIA_NEXT)
            BuiltInAction.MEDIA_PREVIOUS -> dispatchMediaKey(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            BuiltInAction.MEDIA_OUTPUT -> {
                val mediaDialog = Intent("com.android.systemui.action.LAUNCH_MEDIA_OUTPUT_DIALOG").apply {
                    setPackage("com.android.systemui")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val opened = runCatching {
                    context.startActivity(mediaDialog)
                    true
                }.getOrDefault(false)
                if (!opened) {
                    startActionIntent(context, Settings.ACTION_SOUND_SETTINGS)
                }
            }

            // Text actions
            BuiltInAction.PAGE_UP -> runSheveryAction(context, "Page up") {
                SheveryBridge.sendKeyEvent(context, KeyEvent.KEYCODE_PAGE_UP)
            }
            BuiltInAction.PAGE_DOWN -> runSheveryAction(context, "Page down") {
                SheveryBridge.sendKeyEvent(context, KeyEvent.KEYCODE_PAGE_DOWN)
            }
            BuiltInAction.SCROLL_TO_TOP -> runSheveryAction(context, "Scroll to top") {
                SheveryBridge.sendKeyEvent(context, KeyEvent.KEYCODE_MOVE_HOME)
            }
            BuiltInAction.SCROLL_TO_BOTTOM -> runSheveryAction(context, "Scroll to bottom") {
                SheveryBridge.sendKeyEvent(context, KeyEvent.KEYCODE_MOVE_END)
            }
            BuiltInAction.SWITCH_KEYBOARD -> {
                val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.showInputMethodPicker()
            }

            // Open actions
            BuiltInAction.OPEN_WIFI_SETTINGS -> startActionIntent(context, Settings.ACTION_WIFI_SETTINGS)
            BuiltInAction.OPEN_BLUETOOTH_SETTINGS -> startActionIntent(context, Settings.ACTION_BLUETOOTH_SETTINGS)
            BuiltInAction.OPEN_BATTERY_SETTINGS -> startActionIntent(context, Intent.ACTION_POWER_USAGE_SUMMARY)
            BuiltInAction.OPEN_DATA_USAGE -> startActionIntent(context, Settings.ACTION_DATA_USAGE_SETTINGS)
            BuiltInAction.OPEN_ASSISTANT -> openPanel(context, Intent.ACTION_VOICE_COMMAND, Intent.ACTION_ASSIST)
            BuiltInAction.OPEN_WEB_SEARCH -> startActionIntent(context, Intent.ACTION_WEB_SEARCH)
            BuiltInAction.OPEN_APP_INFO -> {
                val pkg = PieneAccessibilityService.currentForegroundPackage ?: context.packageName
                openAppInfo(context, pkg)
            }
            BuiltInAction.OPEN_TIMER -> startActionIntent(context, AlarmClock.ACTION_SHOW_TIMERS)
            BuiltInAction.OPEN_ALARMS -> startActionIntent(context, AlarmClock.ACTION_SHOW_ALARMS)
            BuiltInAction.OPEN_HOTSPOT_SETTINGS -> openPanel(
                context,
                "android.settings.TETHER_SETTINGS",
                Settings.ACTION_WIRELESS_SETTINGS
            )
            BuiltInAction.OPEN_DISPLAY_SETTINGS -> startActionIntent(context, Settings.ACTION_DISPLAY_SETTINGS)
            BuiltInAction.OPEN_SOUND_SETTINGS -> startActionIntent(context, Settings.ACTION_SOUND_SETTINGS)
            BuiltInAction.OPEN_LOCATION_SETTINGS -> startActionIntent(context, Settings.ACTION_LOCATION_SOURCE_SETTINGS)
            BuiltInAction.OPEN_MODES_SETTINGS -> openPanel(
                context,
                "android.settings.ZEN_MODE_SETTINGS",
                Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS
            )
            BuiltInAction.OPEN_DEVELOPER_OPTIONS -> startActionIntent(context, Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)

            // Developer actions (Shevery)
            BuiltInAction.DEV_LAYOUT_BOUNDS -> toggleSysProp(context, "Layout bounds", "debug.layout", "true", "false")
            BuiltInAction.DEV_PROFILE_RENDERING -> toggleSysProp(context, "Profile rendering", "debug.hwui.profile", "visual_bars", "false")
            BuiltInAction.DEV_GPU_OVERDRAW -> toggleSysProp(context, "GPU overdraw", "debug.hwui.overdraw", "show", "false")
            BuiltInAction.DEV_VIEW_UPDATES -> toggleSysProp(context, "View updates", "debug.hwui.show_dirty_regions", "true", "false")
            BuiltInAction.DEV_LAYER_UPDATES -> toggleSysProp(context, "Layer updates", "debug.hwui.show_layers_updates", "true", "false")
            BuiltInAction.DEV_SHOW_REFRESH_RATE -> runSheveryAction(context, "Show refresh rate") {
                SheveryBridge.execFast(
                    context,
                    "sh", "-c",
                    "cur=\$(settings get system show_refresh_rate); if [ \"\$cur\" = \"1\" ]; then settings put system show_refresh_rate 0; service call SurfaceFlinger 1034 i32 0; else settings put system show_refresh_rate 1; service call SurfaceFlinger 1034 i32 1; fi"
                )
            }
            BuiltInAction.DEV_DEMO_MODE -> runSheveryAction(context, "Demo mode") {
                SheveryBridge.execFast(
                    context,
                    "sh", "-c",
                    "cur=\$(settings get global sysui_tuner_demo_on); if [ \"\$cur\" = \"1\" ]; then settings put global sysui_tuner_demo_on 0; am broadcast -a com.android.systemui.demo -e command exit; else settings put global sysui_demo_allowed 1; settings put global sysui_tuner_demo_on 1; am broadcast -a com.android.systemui.demo -e command enter; am broadcast -a com.android.systemui.demo -e command clock -e hhmm 1200; am broadcast -a com.android.systemui.demo -e command battery -e level 100 -e plugged false; am broadcast -a com.android.systemui.demo -e command network -e wifi show -e level 4; fi"
                )
            }
            BuiltInAction.DEV_SHOW_TAPS -> toggleSystemSetting(context, "Show taps", "show_touches")
            BuiltInAction.DEV_POINTER_LOCATION -> toggleSystemSetting(context, "Pointer location", "pointer_location")
            BuiltInAction.DEV_ANIMATION_SPEED -> runSheveryAction(context, "Animation speed") {
                SheveryBridge.execFast(
                    context,
                    "sh", "-c",
                    "cur=\$(settings get global animator_duration_scale); case \"\$cur\" in 1|1.0) next=0.5 ;; 0.5) next=0.0 ;; *) next=1.0 ;; esac; settings put global window_animation_scale \$next; settings put global transition_animation_scale \$next; settings put global animator_duration_scale \$next"
                )
            }
            BuiltInAction.DEV_WIRELESS_DEBUGGING -> toggleGlobalSetting(context, "Wireless debugging", "adb_wifi_enabled")
            BuiltInAction.DEV_STAY_AWAKE -> runSheveryAction(context, "Stay awake while charging") {
                val cur = SheveryBridge.execFast(context, "settings", "get", "global", "stay_on_while_plugged_in")
                    .getOrElse { return@runSheveryAction Result.failure(it) }
                    .trim()
                val next = if (cur == "0" || cur == "null" || cur.isBlank()) "7" else "0"
                SheveryBridge.execFast(context, "settings", "put", "global", "stay_on_while_plugged_in", next)
            }
        }
    }

    fun launchApp(context: Context, packageName: String) {
        if (isDeviceLocked(context)) {
            toast(context, "Unlock device first")
            return
        }
        val intent = context.packageManager.getLaunchIntentForPackage(packageName)
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
                .onFailure { toast(context, "Couldn't open $packageName") }
        } else {
            toast(context, "App not found")
        }
    }

    fun openAppInfo(context: Context, packageName: String) {
        if (isDeviceLocked(context)) {
            toast(context, "Unlock device first")
            return
        }
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun launchShortcut(
        context: Context,
        packageName: String?,
        shortcutId: String?,
        intentUri: String?
    ) {
        // 1. Try LauncherApps if host permission is held
        if (!packageName.isNullOrBlank() && !shortcutId.isNullOrBlank()) {
            val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
            if (launcherApps != null && launcherApps.hasShortcutHostPermission()) {
                val ok = runCatching {
                    launcherApps.startShortcut(packageName, shortcutId, null, null, Process.myUserHandle())
                    true
                }.getOrDefault(false)
                if (ok) return
            }
        }

        // 2. Try parsed Intent URI directly after strict sanitization (no Shevery escalation)
        if (!intentUri.isNullOrBlank()) {
            val parsed = runCatching {
                Intent.parseUri(intentUri, Intent.URI_INTENT_SCHEME)
            }.getOrNull()
            if (parsed != null && isSafeShortcutIntent(context, parsed, packageName)) {
                parsed.selector = null
                parsed.clipData = null
                parsed.sourceBounds = null
                parsed.flags = parsed.flags and (
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                        Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                        Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
                    ).inv()
                if (parsed.component == null && !packageName.isNullOrBlank()) {
                    parsed.setPackage(packageName)
                }
                parsed.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val started = runCatching {
                    context.startActivity(parsed)
                    true
                }.getOrDefault(false)
                if (started) return
            }
        }

        // 3. Final fallback: launch the parent app
        if (!packageName.isNullOrBlank()) {
            launchApp(context, packageName)
        }
    }

    private fun isSafeShortcutIntent(context: Context, intent: Intent, expectedPackage: String?): Boolean {
        if (expectedPackage.isNullOrBlank() || expectedPackage == context.packageName) return false
        val targetPkg = intent.component?.packageName ?: intent.`package`
        if (targetPkg == context.packageName) return false
        if (targetPkg != null && targetPkg != expectedPackage) return false
        val scheme = intent.data?.scheme?.lowercase()
        if (scheme == "content" || scheme == "file") return false
        return true
    }

    fun readSliderFraction(context: Context, kind: SliderKind): Float {
        return when (kind) {
            SliderKind.OFF -> 0f
            SliderKind.BRIGHTNESS -> {
                val cur = runCatching {
                    Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
                }.getOrDefault(128)
                val linear = (cur / 255f).coerceIn(0f, 1f)
                // Smooth perceptual curve with fine resolution all the way down to 0%
                Math.pow(linear.toDouble(), 1.0 / 1.5).toFloat().coerceIn(0f, 1f)
            }
            SliderKind.MEDIA_VOLUME -> readStreamFraction(context, AudioManager.STREAM_MUSIC)
            SliderKind.RING_VOLUME -> readStreamFraction(context, AudioManager.STREAM_RING)
            SliderKind.ALARM_VOLUME -> readStreamFraction(context, AudioManager.STREAM_ALARM)
            SliderKind.FLASHLIGHT -> readFlashlightFraction(context)
            SliderKind.MEDIA_SEEK -> readMediaSeekFraction(context)
        }
    }

    fun writeSliderFraction(context: Context, kind: SliderKind, fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        val locked = isDeviceLocked(context)
        when (kind) {
            SliderKind.OFF -> Unit
            SliderKind.BRIGHTNESS -> {
                if (locked) return
                val linear = Math.pow(clamped.toDouble(), 1.5).toFloat()
                val value = Math.round(linear * 255f).coerceIn(0, 255)
                if (value == lastWrittenBrightness) return
                lastWrittenBrightness = value
                if (Settings.System.canWrite(context)) {
                    runCatching {
                        Settings.System.putInt(
                            context.contentResolver,
                            Settings.System.SCREEN_BRIGHTNESS_MODE,
                            Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                        )
                        Settings.System.putInt(
                            context.contentResolver,
                            Settings.System.SCREEN_BRIGHTNESS,
                            value
                        )
                    }
                } else if (SheveryBridge.status.value.isReady) {
                    scheduleCoalescedSheveryBrightness(context.applicationContext, value)
                }
            }
            SliderKind.MEDIA_VOLUME -> writeStreamFraction(context, AudioManager.STREAM_MUSIC, clamped)
            SliderKind.RING_VOLUME -> if (!locked) writeStreamFraction(context, AudioManager.STREAM_RING, clamped)
            SliderKind.ALARM_VOLUME -> if (!locked) writeStreamFraction(context, AudioManager.STREAM_ALARM, clamped)
            SliderKind.FLASHLIGHT -> writeFlashlightFraction(context, clamped)
            SliderKind.MEDIA_SEEK -> if (!locked) writeMediaSeekFraction(context, clamped)
        }
    }

    private fun readStreamFraction(context: Context, stream: Int): Float {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return 0.5f
        val max = am.getStreamMaxVolume(stream).coerceAtLeast(1)
        val cur = am.getStreamVolume(stream)
        return (cur.toFloat() / max.toFloat()).coerceIn(0f, 1f)
    }

    private fun scheduleCoalescedSheveryBrightness(appContext: Context, value: Int) {
        pendingSheveryBrightness = value
        if (sheveryBrightnessJob?.isActive == true) return
        sheveryBrightnessJob = scope.launch(Dispatchers.IO) {
            while (true) {
                val target = pendingSheveryBrightness
                if (target < 0) break
                pendingSheveryBrightness = -1
                if (!isDeviceLocked(appContext)) {
                    SheveryBridge.setBrightnessViaShell(appContext, target)
                }
                delay(45L)
                if (pendingSheveryBrightness < 0) break
            }
        }
    }

    private fun writeStreamFraction(context: Context, stream: Int, fraction: Float) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val max = am.getStreamMaxVolume(stream).coerceAtLeast(1)
        val target = (fraction * max).toInt().coerceIn(0, max)
        if (am.getStreamVolume(stream) == target) return
        runCatching {
            am.setStreamVolume(stream, target, 0)
        }
    }

    private fun toggleFlashlight(context: Context) {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return
        runCatching {
            val backCameraId = cm.cameraIdList.firstOrNull { id ->
                val chars = cm.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val lens = chars.get(CameraCharacteristics.LENS_FACING)
                hasFlash && lens == CameraCharacteristics.LENS_FACING_BACK
            } ?: cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            if (backCameraId != null) {
                val next = !isFlashlightOn
                cm.setTorchMode(backCameraId, next)
                isFlashlightOn = next
            }
        }.onFailure {
            toast(context, "Flashlight unavailable")
        }
    }

    private fun toggleDnd(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (!nm.isNotificationPolicyAccessGranted) {
            val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
            toast(context, "Grant Do Not Disturb access to Piene")
            return
        }
        val current = nm.currentInterruptionFilter
        val next = if (current == NotificationManager.INTERRUPTION_FILTER_ALL) {
            NotificationManager.INTERRUPTION_FILTER_PRIORITY
        } else {
            NotificationManager.INTERRUPTION_FILTER_ALL
        }
        runCatching { nm.setInterruptionFilter(next) }
    }

    private fun dispatchMediaKey(context: Context, keyCode: Int) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val now = SystemClock.uptimeMillis()
        am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
        am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
    }

    private fun toggleMediaMute(context: Context) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        if (cur > 0) {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0)
        } else {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
        }
    }

    private fun openPanel(context: Context, panelAction: String, fallbackAction: String) {
        val panelIntent = Intent(panelAction).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        val ok = runCatching { context.startActivity(panelIntent); true }.getOrDefault(false)
        if (!ok) {
            val fallback = Intent(fallbackAction).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            runCatching { context.startActivity(fallback) }
        }
    }

    private fun startActionIntent(context: Context, action: String) {
        val intent = Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        runCatching { context.startActivity(intent) }
            .onFailure { toast(context, "Unable to open screen") }
    }

    private fun toggleAdaptiveBrightness(context: Context) {
        val cur = runCatching {
            Settings.System.getInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            )
        }.getOrDefault(Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        val next = if (cur == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC) {
            Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
        } else {
            Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
        }
        if (Settings.System.canWrite(context)) {
            runCatching {
                Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, next)
            }
        } else {
            runSheveryAction(context, "Adaptive brightness") {
                SheveryBridge.execFast(context, "settings", "put", "system", "screen_brightness_mode", next.toString())
            }
        }
    }

    private fun cycleScreenTimeout(context: Context) {
        val steps = listOf(30_000, 60_000, 120_000, 300_000, 600_000)
        val cur = runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, 60_000)
        }.getOrDefault(60_000)
        val next = steps.firstOrNull { it > cur } ?: steps.first()
        val label = if (next < 60_000) "${next / 1000}s" else "${next / 60_000}m"
        if (Settings.System.canWrite(context)) {
            runCatching {
                Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, next)
                toast(context, "Screen timeout: $label")
            }
        } else {
            runSheveryAction(context, "Screen timeout") {
                SheveryBridge.execFast(context, "settings", "put", "system", "screen_off_timeout", next.toString())
            }
        }
    }

    private fun cycleSoundMode(context: Context) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val next = when (am.ringerMode) {
            AudioManager.RINGER_MODE_NORMAL -> AudioManager.RINGER_MODE_VIBRATE
            AudioManager.RINGER_MODE_VIBRATE -> AudioManager.RINGER_MODE_SILENT
            else -> AudioManager.RINGER_MODE_NORMAL
        }
        runCatching { am.ringerMode = next }
            .onFailure { toast(context, "Grant Do Not Disturb access to change ringer mode") }
    }

    private fun adjustVolume(context: Context, direction: Int) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        runCatching {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
        }
    }

    private fun toggleSetting(context: Context, label: String, namespace: String, key: String) {
        runSheveryAction(context, label) {
            val cur = SheveryBridge.execFast(context, "settings", "get", namespace, key)
                .getOrElse { return@runSheveryAction Result.failure(it) }
                .trim()
            val next = if (cur == "1") "0" else "1"
            SheveryBridge.execFast(context, "settings", "put", namespace, key, next)
        }
    }

    private fun toggleSecureSetting(context: Context, label: String, key: String) =
        toggleSetting(context, label, "secure", key)

    private fun toggleSystemSetting(context: Context, label: String, key: String) =
        toggleSetting(context, label, "system", key)

    private fun toggleGlobalSetting(context: Context, label: String, key: String) =
        toggleSetting(context, label, "global", key)

    private fun toggleSysProp(context: Context, label: String, prop: String, onVal: String, offVal: String) {
        runSheveryAction(context, label) {
            val cur = SheveryBridge.execFast(context, "getprop", prop)
                .getOrElse { return@runSheveryAction Result.failure(it) }
                .trim()
            val next = if (cur == onVal) offVal else onVal
            val putRes = SheveryBridge.execFast(context, "setprop", prop, next)
            if (putRes.isFailure) return@runSheveryAction putRes
            SheveryBridge.execFast(context, "service", "call", "activity", "1599295570")
        }
    }

    private fun findFlashCameraId(cm: CameraManager): String? {
        if (cachedFlashCameraResolved) return cachedFlashCameraId
        val found = cm.cameraIdList.firstOrNull { id ->
            val chars = cm.getCameraCharacteristics(id)
            chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
        } ?: cm.cameraIdList.firstOrNull { id ->
            cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
        cachedFlashCameraId = found
        cachedFlashCameraResolved = true
        return found
    }

    private fun resolveMaxTorchLevel(cm: CameraManager, id: String): Int {
        if (cachedMaxTorchLevel >= 1) return cachedMaxTorchLevel
        val max = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            cm.getCameraCharacteristics(id)
                .get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1
        } else 1
        cachedMaxTorchLevel = max.coerceAtLeast(1)
        return cachedMaxTorchLevel
    }

    private fun readFlashlightFraction(context: Context): Float {
        if (!isFlashlightOn) return 0f
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return 1f
            return runCatching {
                val id = findFlashCameraId(cm) ?: return 1f
                val max = resolveMaxTorchLevel(cm, id)
                if (max <= 1) return 1f
                val cur = cm.getTorchStrengthLevel(id)
                (cur.toFloat() / max.toFloat()).coerceIn(0f, 1f)
            }.getOrDefault(1f)
        }
        return 1f
    }

    private fun writeFlashlightFraction(context: Context, fraction: Float) {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return
        runCatching {
            val id = findFlashCameraId(cm) ?: return
            if (fraction <= 0.03f) {
                if (isFlashlightOn || lastWrittenTorchLevel != 0) {
                    cm.setTorchMode(id, false)
                    isFlashlightOn = false
                    lastWrittenTorchLevel = 0
                }
                return
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val max = resolveMaxTorchLevel(cm, id)
                if (max > 1) {
                    val level = (fraction * max).toInt().coerceIn(1, max)
                    if (level == lastWrittenTorchLevel && isFlashlightOn) return
                    cm.turnOnTorchWithStrengthLevel(id, level)
                    isFlashlightOn = true
                    lastWrittenTorchLevel = level
                    return
                }
            }
            if (!isFlashlightOn) {
                cm.setTorchMode(id, true)
                isFlashlightOn = true
                lastWrittenTorchLevel = 1
            }
        }
    }

    private fun readMediaSeekFraction(context: Context): Float {
        return ModuleDataProvider.getActiveMediaProgressFraction(context)
    }

    private fun writeMediaSeekFraction(context: Context, fraction: Float) {
        val now = SystemClock.uptimeMillis()
        if (now - lastMediaSeekDispatchMs < 120L) return
        lastMediaSeekDispatchMs = now
        ModuleDataProvider.seekActiveMedia(context, fraction)
    }

    private inline fun requireAccessibility(
        context: Context,
        acc: PieneAccessibilityService?,
        block: (PieneAccessibilityService) -> Unit
    ) {
        if (acc != null) {
            block(acc)
        } else {
            toast(context, "Enable Piene Accessibility Service in Settings → Reliability")
        }
    }

    private fun runSheveryAction(
        context: Context,
        label: String,
        block: suspend () -> Result<String>
    ) {
        scope.launch {
            val res = block()
            if (res.isFailure) {
                withContext(Dispatchers.Main) {
                    toast(context, "$label requires Shevery permission")
                }
            }
        }
    }

    private fun toast(context: Context, msg: String) {
        Toast.makeText(context.applicationContext, msg, Toast.LENGTH_SHORT).show()
    }
}
