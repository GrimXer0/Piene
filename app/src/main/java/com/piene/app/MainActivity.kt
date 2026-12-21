package com.piene.app

import android.Manifest
import android.app.ActivityManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.piene.app.engine.AppUpdater
import com.piene.app.engine.SheveryBridge
import com.piene.app.engine.UpdateState
import com.piene.app.model.BuiltInAction
import com.piene.app.model.CustomRing
import com.piene.app.model.ModuleType
import com.piene.app.model.PieSliceItem
import com.piene.app.model.SliceKind
import com.piene.app.model.SliderKind
import com.piene.app.service.PieneAccessibilityService
import com.piene.app.service.PieneNotificationListenerService
import com.piene.app.service.PieneOverlayService
import com.piene.app.service.PieneTileService
import com.piene.app.ui.components.MainTab
import com.piene.app.ui.components.PieneFloatingBottomBar
import com.piene.app.ui.components.PienePermissionKind
import com.piene.app.ui.components.PienePermissionPrompt
import com.piene.app.ui.components.PienePermissionRationaleDialog
import com.piene.app.ui.components.PieneUpdateSheet
import com.piene.app.ui.screens.HandleScreen
import com.piene.app.ui.screens.HomeScreen
import com.piene.app.ui.screens.LookScreen
import com.piene.app.ui.screens.OuterRingScreen
import com.piene.app.ui.screens.PracticeOverlayScreen
import com.piene.app.ui.screens.ReliabilityScreen
import com.piene.app.ui.screens.RingEditorScreen
import com.piene.app.ui.screens.RingsScreen
import com.piene.app.ui.screens.SettingsScreen
import com.piene.app.ui.screens.SliceSheetRequest
import com.piene.app.ui.screens.SlidersScreen
import com.piene.app.ui.screens.SlicesScreen
import com.piene.app.ui.theme.PieneTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Protect Piene's configuration, Shevery grant, and updater UI from tapjacking overlays
        window.decorView.filterTouchesWhenObscured = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { window.setHideOverlayWindows(true) }
        }
        lifecycleScope.launch(Dispatchers.IO) {
            SheveryBridge.connectFast(applicationContext)
        }

        setContent {
            val app = remember { PieneApplication.get(this) }
            val repo = app.repository
            val config by repo.config.collectAsState()
            val incomingPermissionPromptKey by app.pendingPermissionPrompt.collectAsState()

            PieneTheme(
                themeMode = config.settings.themeMode,
                dynamicTheme = config.settings.dynamicTheme,
                seedIndex = config.settings.seedIndex
            ) {
                PieneAppRoot(
                    incomingPermissionKey = incomingPermissionPromptKey,
                    onConsumeIncomingPermissionKey = { app.consumePermissionPrompt() }
                )
            }
        }
    }

    companion object {
        const val PROMPT_WRITE_SETTINGS = "write_settings"
        internal const val MAX_BACKUP_BYTES = 512 * 1024 // 512 KB cap for JSON backup import

        fun createPermissionPromptIntent(context: Context, key: String): Intent {
            PieneApplication.get(context).requestPermissionPrompt(key)
            return Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
        }
    }
}

@Composable
private fun PieneAppRoot(
    incomingPermissionKey: String? = null,
    onConsumeIncomingPermissionKey: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val repo = remember { PieneApplication.get(context).repository }
    val config by repo.config.collectAsState()
    val sheveryStatus by SheveryBridge.status.collectAsState()

    var currentTab by remember { mutableStateOf(MainTab.HOME) }
    val tabBackStack = remember { mutableStateListOf<MainTab>() }
    var showPractice by remember { mutableStateOf(false) }
    var editingRing by remember { mutableStateOf<CustomRing?>(null) }
    var lastEditedRing by remember { mutableStateOf<CustomRing?>(null) }
    if (editingRing != null) {
        lastEditedRing = editingRing
    }
    var showSlidersScreen by remember { mutableStateOf(false) }
    var showRingsScreen by remember { mutableStateOf(false) }
    var showOuterRingScreen by remember { mutableStateOf(false) }
    var showReliabilityScreen by remember { mutableStateOf(false) }
    var sliceSheetRequest by remember { mutableStateOf<SliceSheetRequest?>(null) }

    fun navigateToTab(target: MainTab) {
        if (target == currentTab) return
        if (target == MainTab.HOME) {
            tabBackStack.clear()
        } else {
            tabBackStack.remove(target)
            tabBackStack.add(currentTab)
        }
        currentTab = target
    }

    val canGoBack = showPractice ||
        editingRing != null ||
        showSlidersScreen ||
        showRingsScreen ||
        showOuterRingScreen ||
        showReliabilityScreen ||
        tabBackStack.isNotEmpty() ||
        currentTab != MainTab.HOME

    BackHandler(enabled = canGoBack) {
        when {
            showPractice -> showPractice = false
            editingRing != null -> editingRing = null
            showSlidersScreen -> showSlidersScreen = false
            showRingsScreen -> showRingsScreen = false
            showOuterRingScreen -> showOuterRingScreen = false
            showReliabilityScreen -> showReliabilityScreen = false
            tabBackStack.isNotEmpty() -> currentTab = tabBackStack.removeAt(tabBackStack.lastIndex)
            currentTab != MainTab.HOME -> currentTab = MainTab.HOME
        }
    }

    var hasOverlay by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var hasAccessibility by remember { mutableStateOf(PieneAccessibilityService.isRunning()) }
    var hasWriteSettings by remember { mutableStateOf(Settings.System.canWrite(context)) }
    var hasNotificationAccess by remember { mutableStateOf(PieneNotificationListenerService.isEnabled(context)) }
    var hasCalendarAccess by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasDndAccess by remember {
        mutableStateOf(
            context.getSystemService(NotificationManager::class.java)?.isNotificationPolicyAccessGranted == true
        )
    }
    var ignoringBatteryOpt by remember { mutableStateOf(isBatteryOptIgnored(context)) }
    var pendingPermissionPrompt by remember { mutableStateOf<PienePermissionPrompt?>(null) }
    var homeBannerDismissed by remember { mutableStateOf(false) }
    val updateState by AppUpdater.state.collectAsState()
    var showUpdateSheet by remember { mutableStateOf(false) }
    var updateBannerDismissed by remember { mutableStateOf(false) }
    val currentVersionName = remember(context) { AppUpdater.currentVersionName(context) }

    // Silent background check against GitHub Releases when opening Piene
    LaunchedEffect(Unit) {
        AppUpdater.checkForUpdates(context, silent = true)
    }

    // Trigger an explicit check whenever the user opens the update sheet while Idle
    LaunchedEffect(showUpdateSheet) {
        if (showUpdateSheet && AppUpdater.state.value is UpdateState.Idle) {
            AppUpdater.checkForUpdates(context, silent = false)
        }
    }

    // Notification permission launcher on Android 13+
    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        PieneOverlayService.syncWithConfig(context, repo.config.value)
    }

    // Export JSON Backup launcher
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(repo.exportJson().toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                Toast.makeText(context, "Piene backup exported", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, "Export failed: ${it.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val ioScope = rememberCoroutineScope()

    // Import JSON Backup launcher (reads bounded <= 512 KB off main thread)
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            ioScope.launch {
                val importResult = withContext(Dispatchers.IO) {
                    runCatching {
                        val raw = context.contentResolver.openInputStream(uri)?.use { input ->
                            val out = ByteArrayOutputStream()
                            val buf = ByteArray(8 * 1024)
                            var total = 0
                            while (true) {
                                val read = input.read(buf)
                                if (read == -1) break
                                total += read
                                if (total > MainActivity.MAX_BACKUP_BYTES) {
                                    error("Backup file is too large (max 512 KB)")
                                }
                                out.write(buf, 0, read)
                            }
                            out.toString(Charsets.UTF_8.name())
                        } ?: error("Could not read file")
                        repo.importJson(raw).getOrThrow()
                    }
                }
                importResult.onSuccess { imported ->
                    PieneOverlayService.syncWithConfig(context, imported)
                    Toast.makeText(context, "Backup restored!", Toast.LENGTH_SHORT).show()
                }.onFailure {
                    Toast.makeText(context, "Restore failed: ${it.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun refreshPermissions() {
        hasOverlay = Settings.canDrawOverlays(context)
        hasAccessibility = PieneAccessibilityService.isRunning()
        hasWriteSettings = Settings.System.canWrite(context)
        hasNotificationAccess = PieneNotificationListenerService.isEnabled(context)
        hasCalendarAccess = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
            PackageManager.PERMISSION_GRANTED
        hasDndAccess = context.getSystemService(NotificationManager::class.java)?.isNotificationPolicyAccessGranted == true
        ignoringBatteryOpt = isBatteryOptIgnored(context)
        ioScope.launch(Dispatchers.IO) {
            SheveryBridge.connectFast(context.applicationContext)
        }
        PieneTileService.requestUpdate(context)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Apply Hide from Recents setting dynamically
    LaunchedEffect(config.settings.hideFromRecents) {
        val am = context.getSystemService(ActivityManager::class.java)
        runCatching {
            am?.appTasks?.forEach { it.setExcludeFromRecents(config.settings.hideFromRecents) }
        }
    }

    fun launchWriteSettingsIntent() {
        val intent = Intent(
            Settings.ACTION_MANAGE_WRITE_SETTINGS,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun launchNotificationListenerSettings() {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun launchDndPolicySettings() {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    // Runtime Calendar permission launcher for Calendar module
    val calendarPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCalendarAccess = granted
    }

    fun promptPermission(kind: PienePermissionKind, featureName: String? = null) {
        pendingPermissionPrompt = PienePermissionPrompt(kind = kind, featureName = featureName)
    }

    // Handle just-in-time permission prompts routed from the live pie overlay (e.g. dragging Brightness)
    LaunchedEffect(incomingPermissionKey) {
        if (incomingPermissionKey == MainActivity.PROMPT_WRITE_SETTINGS) {
            onConsumeIncomingPermissionKey()
            if (!Settings.System.canWrite(context) && !sheveryStatus.isReady) {
                promptPermission(PienePermissionKind.WRITE_SETTINGS, "Brightness slider")
            }
        }
    }

    fun ensurePermissionForSlice(slice: PieSliceItem): Boolean {
        val kind = slice.kind
        if (kind == SliceKind.MODULE && slice.module == ModuleType.CALENDAR) {
            if (!hasCalendarAccess) {
                promptPermission(PienePermissionKind.CALENDAR, "Calendar")
                return true
            }
        }
        if (kind == SliceKind.MODULE && slice.module == ModuleType.NOW_PLAYING) {
            if (!hasNotificationAccess) {
                promptPermission(PienePermissionKind.NOTIFICATION_LISTENER, "Now playing")
                return true
            }
        }
        if (kind == SliceKind.MODULE && slice.module == ModuleType.MODES) {
            if (!sheveryStatus.isReady) {
                SheveryBridge.requestPermission(context)
                return true
            }
        }
        val act = slice.action
        if (act != null) {
            val needsWrite = act == BuiltInAction.ADAPTIVE_BRIGHTNESS ||
                act == BuiltInAction.SCREEN_TIMEOUT
            if (needsWrite && !hasWriteSettings && !sheveryStatus.isReady) {
                promptPermission(PienePermissionKind.WRITE_SETTINGS, act.title)
                return true
            }
            if (act == BuiltInAction.DND && !hasDndAccess) {
                promptPermission(PienePermissionKind.DND_POLICY, act.title)
                return true
            }
            if (act.needsShevery && !sheveryStatus.isReady) {
                SheveryBridge.requestPermission(context)
                return true
            }
        }
        return false
    }

    fun ensurePermissionForSlider(kind: SliderKind): Boolean {
        when (kind) {
            SliderKind.BRIGHTNESS -> {
                if (!hasWriteSettings && !sheveryStatus.isReady) {
                    promptPermission(PienePermissionKind.WRITE_SETTINGS, "Brightness slider")
                    return true
                }
            }
            SliderKind.MEDIA_SEEK -> {
                if (!hasNotificationAccess) {
                    promptPermission(PienePermissionKind.NOTIFICATION_LISTENER, "Media seek slider")
                    return true
                }
            }
            else -> Unit
        }
        return false
    }

    val hasBrightnessSlider = config.topSlider == SliderKind.BRIGHTNESS ||
        config.middleSlider == SliderKind.BRIGHTNESS ||
        config.bottomSlider == SliderKind.BRIGHTNESS
    val needsBrightnessWriteSettings = hasBrightnessSlider && !hasWriteSettings && !sheveryStatus.isReady

    // Passive, non-intrusive missing permission summary for Home banner (never auto-opens Settings!)
    val homeMissingPrompt: PienePermissionPrompt? = remember(
        config.slices,
        config.topSlider,
        config.middleSlider,
        config.bottomSlider,
        hasWriteSettings,
        hasNotificationAccess,
        hasCalendarAccess,
        hasDndAccess,
        sheveryStatus.isReady
    ) {
        when {
            needsBrightnessWriteSettings ->
                PienePermissionPrompt(PienePermissionKind.WRITE_SETTINGS, "Brightness slider")
            (config.topSlider == SliderKind.MEDIA_SEEK ||
                config.middleSlider == SliderKind.MEDIA_SEEK ||
                config.bottomSlider == SliderKind.MEDIA_SEEK) && !hasNotificationAccess ->
                PienePermissionPrompt(PienePermissionKind.NOTIFICATION_LISTENER, "Media seek slider")
            config.slices.any { it.kind == SliceKind.MODULE && it.module == ModuleType.NOW_PLAYING } && !hasNotificationAccess ->
                PienePermissionPrompt(PienePermissionKind.NOTIFICATION_LISTENER, "Now playing")
            config.slices.any { it.kind == SliceKind.MODULE && it.module == ModuleType.CALENDAR } && !hasCalendarAccess ->
                PienePermissionPrompt(PienePermissionKind.CALENDAR, "Calendar")
            config.slices.any { it.action == BuiltInAction.DND } && !hasDndAccess ->
                PienePermissionPrompt(PienePermissionKind.DND_POLICY, "Do Not Disturb")
            config.slices.firstOrNull {
                it.action == BuiltInAction.ADAPTIVE_BRIGHTNESS || it.action == BuiltInAction.SCREEN_TIMEOUT
            } != null && !hasWriteSettings && !sheveryStatus.isReady -> {
                val title = config.slices.first {
                    it.action == BuiltInAction.ADAPTIVE_BRIGHTNESS || it.action == BuiltInAction.SCREEN_TIMEOUT
                }.action?.title ?: "System setting"
                PienePermissionPrompt(PienePermissionKind.WRITE_SETTINGS, title)
            }
            else -> null
        }
    }

    // Keep QS tile synced only when active/paused/accessibility state changes
    // (PieneAccessibilityService collects repo.config directly without redundant relayouts)
    LaunchedEffect(config.enabled, config.paused, hasAccessibility) {
        PieneTileService.requestUpdate(context)
    }

    fun requestOverlayPermission() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun openAccessibilitySettings() {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun requestBatteryOptimization() {
        val intent = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun connectAndRequestShevery() {
        val requested = SheveryBridge.requestPermission(context)
        if (!requested) {
            Toast.makeText(
                context,
                "Install & start Shevery (com.hamondev.shevery) first, then tap Connect",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    val activeScreen = when {
        showPractice -> "practice"
        editingRing != null -> "ring_editor"
        showSlidersScreen -> "sliders"
        showRingsScreen -> "rings"
        showOuterRingScreen -> "outer_ring"
        showReliabilityScreen -> "reliability"
        else -> "main"
    }

    AnimatedContent(
        targetState = activeScreen,
        modifier = Modifier.fillMaxSize(),
        transitionSpec = {
            val spec = if (targetState == "practice" || initialState == "practice") {
                fadeIn(tween(200)) togetherWith fadeOut(tween(160))
            } else if (targetState != "main" && initialState == "main") {
                (slideInHorizontally(spring(stiffness = Spring.StiffnessMediumLow)) { it / 5 } + fadeIn(tween(200))) togetherWith
                    (slideOutHorizontally(tween(180)) { -it / 8 } + fadeOut(tween(140)))
            } else {
                (slideInHorizontally(spring(stiffness = Spring.StiffnessMediumLow)) { -it / 8 } + fadeIn(tween(200))) togetherWith
                    (slideOutHorizontally(tween(180)) { it / 5 } + fadeOut(tween(140)))
            }
            spec using null
        },
        label = "rootScreenTransition"
    ) { screen ->
        when (screen) {
            "practice" -> {
                PracticeOverlayScreen(
                    config = config,
                    onClose = { showPractice = false },
                    onBrightnessPermissionNeeded = {
                        promptPermission(PienePermissionKind.WRITE_SETTINGS, "Brightness slider")
                    }
                )
            }

            "ring_editor" -> {
                val targetRing = (editingRing ?: lastEditedRing)?.let { cur ->
                    config.rings.firstOrNull { it.id == cur.id } ?: cur
                }
                if (targetRing != null) {
                    val isBrandNew = config.rings.none { it.id == targetRing.id }
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background,
                        contentColor = MaterialTheme.colorScheme.onBackground
                    ) {
                        Box(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                            RingEditorScreen(
                                ring = targetRing,
                                config = config,
                                sheveryReady = sheveryStatus.isReady,
                                isNewRing = isBrandNew,
                                onBack = { editingRing = null },
                                onSave = { updated ->
                                    repo.upsertRing(updated)
                                    editingRing = updated
                                },
                                onDelete = {
                                    repo.deleteRing(targetRing.id)
                                    editingRing = null
                                },
                                onRequestShevery = ::connectAndRequestShevery
                            )
                        }
                    }
                }
            }

            "sliders" -> {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.onBackground
                ) {
                    Box(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                        SlidersScreen(
                            config = config,
                            onBack = { showSlidersScreen = false },
                            onUpdateSliders = { top, middle, bottom ->
                                val prev = config
                                repo.update { it.copy(topSlider = top, middleSlider = middle, bottomSlider = bottom) }
                                if (top != prev.topSlider) ensurePermissionForSlider(top)
                                if (middle != prev.middleSlider) ensurePermissionForSlider(middle)
                                if (bottom != prev.bottomSlider) ensurePermissionForSlider(bottom)
                            },
                            onToggleTapToSet = { enabled ->
                                repo.update { it.copy(sliderTapToSet = enabled) }
                            },
                            needsBrightnessPermission = needsBrightnessWriteSettings,
                            onRequestBrightnessPermission = {
                                promptPermission(PienePermissionKind.WRITE_SETTINGS, "Brightness slider")
                            }
                        )
                    }
                }
            }

            "rings" -> {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.onBackground
                ) {
                    Box(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                        RingsScreen(
                            config = config,
                            sheveryReady = sheveryStatus.isReady,
                            onBack = { showRingsScreen = false },
                            onUpsertRing = { repo.upsertRing(it) },
                            onDeleteRing = { repo.deleteRing(it) },
                            onAddRingToPie = { ring ->
                                repo.addSlice(
                                    com.piene.app.model.PieSliceItem(
                                        kind = com.piene.app.model.SliceKind.RING,
                                        label = ring.name,
                                        subtitle = "Ring · ${ring.items.size} buttons",
                                        ringId = ring.id
                                    )
                                )
                            },
                            onRequestShevery = ::connectAndRequestShevery
                        )
                    }
                }
            }

            "outer_ring" -> {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.onBackground
                ) {
                    Box(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                        OuterRingScreen(
                            config = config,
                            sheveryReady = sheveryStatus.isReady,
                            onBack = { showOuterRingScreen = false },
                            onUpdateOuterRing = { enabled, ringId ->
                                repo.update { it.copy(outerRingEnabled = enabled, outerRingId = ringId) }
                            },
                            onUpsertRing = { repo.upsertRing(it) },
                            onDeleteRing = { repo.deleteRing(it) },
                            onRequestShevery = ::connectAndRequestShevery
                        )
                    }
                }
            }

            "reliability" -> {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.onBackground
                ) {
                    Box(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                        ReliabilityScreen(
                            config = config,
                            hasOverlayPermission = hasOverlay,
                            hasAccessibilityPermission = hasAccessibility,
                            hasWriteSettings = hasWriteSettings,
                            hasNotificationAccess = hasNotificationAccess,
                            hasCalendarAccess = hasCalendarAccess,
                            isIgnoringBatteryOpt = ignoringBatteryOpt,
                            sheveryStatus = sheveryStatus,
                            onBack = { showReliabilityScreen = false },
                            onRequestOverlayPermission = { promptPermission(PienePermissionKind.ACCESSIBILITY) },
                            onOpenAccessibilitySettings = { promptPermission(PienePermissionKind.ACCESSIBILITY) },
                            onRequestWriteSettings = {
                                promptPermission(PienePermissionKind.WRITE_SETTINGS, "Brightness slider")
                            },
                            onRequestNotificationAccess = {
                                promptPermission(PienePermissionKind.NOTIFICATION_LISTENER, "Now playing")
                            },
                            onRequestCalendarAccess = {
                                promptPermission(PienePermissionKind.CALENDAR, "Calendar")
                            },
                            onRequestBatteryOpt = ::requestBatteryOptimization,
                            onConnectRequestShevery = ::connectAndRequestShevery,
                            onToggleHideFromRecents = { hide ->
                                repo.update { it.copy(settings = it.settings.copy(hideFromRecents = hide)) }
                            }
                        )
                    }
                }
            }

            else -> {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.onBackground
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                    ) {
                        AnimatedContent(
                            targetState = currentTab,
                            modifier = Modifier.fillMaxSize(),
                            transitionSpec = {
                                val forward = targetState.ordinal >= initialState.ordinal
                                val dir = if (forward) 1 else -1
                                ((slideInHorizontally(
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMediumLow
                                    )
                                ) { dir * (it / 10) } + fadeIn(tween(200))) togetherWith
                                    (slideOutHorizontally(tween(150)) { -dir * (it / 14) } + fadeOut(tween(140)))) using null
                            },
                            label = "mainTabTransition"
                        ) { tab ->
            when (tab) {
                MainTab.HOME -> HomeScreen(
                    config = config,
                    hasOverlayPermission = hasOverlay,
                    hasAccessibilityPermission = hasAccessibility,
                    sheveryReady = sheveryStatus.isReady,
                    onToggleEnabled = { on ->
                        repo.update { it.copy(enabled = on, paused = false) }
                    },
                    onRequestOverlayPermission = { promptPermission(PienePermissionKind.ACCESSIBILITY) },
                    onOpenReliability = { showReliabilityScreen = true },
                    onOpenPractice = { showPractice = true },
                    onNavigateTab = ::navigateToTab,
                    onOpenSliders = { showSlidersScreen = true },
                    onOpenRings = { showRingsScreen = true },
                    missingPermissionPrompt = if (homeBannerDismissed) null else homeMissingPrompt,
                    onPromptPermission = { pendingPermissionPrompt = it },
                    onDismissPermissionBanner = { homeBannerDismissed = true },
                    availableUpdate = if (updateBannerDismissed) null else (updateState as? UpdateState.Available)?.release,
                    onOpenUpdater = { showUpdateSheet = true },
                    onDismissUpdateBanner = { updateBannerDismissed = true }
                )

                MainTab.SLICES -> SlicesScreen(
                    config = config,
                    sheveryReady = sheveryStatus.isReady,
                    initialSheet = sliceSheetRequest,
                    onConsumeInitialSheet = { sliceSheetRequest = null },
                    onAddSlice = { slice ->
                        repo.addSlice(slice)
                        ensurePermissionForSlice(slice)
                    },
                    onRemoveSlice = { repo.removeSlice(it) },
                    onReplaceSlice = { id, replacement ->
                        repo.replaceSlice(id, replacement)
                        ensurePermissionForSlice(replacement)
                    },
                    onSetSliceHold = { id, hold -> repo.setSliceHold(id, hold) },
                    onMoveSlice = { from, to -> repo.moveSlice(from, to) },
                    onUpsertRing = { repo.upsertRing(it) },
                    onDeleteRing = { repo.deleteRing(it) },
                    onUpdateNowPlaying = { transform ->
                        repo.update { it.copy(nowPlaying = transform(it.nowPlaying)) }
                    },
                    onUpdateHiddenModes = { hidden ->
                        repo.update { it.copy(hiddenModeIds = hidden) }
                    },
                    onOpenRingEditor = { editingRing = it },
                    onOpenSlidersScreen = { showSlidersScreen = true },
                    onOpenOuterRingScreen = { showOuterRingScreen = true },
                    onRequestShevery = ::connectAndRequestShevery
                )

                MainTab.LOOK -> LookScreen(
                    config = config,
                    onUpdateLook = { transform ->
                        repo.update { it.copy(look = transform(it.look)) }
                    }
                )

                MainTab.HANDLE -> HandleScreen(
                    config = config,
                    onUpdateHandle = { transform ->
                        repo.update { it.copy(handle = transform(it.handle)) }
                    }
                )

                MainTab.SETTINGS -> SettingsScreen(
                    config = config,
                    hasOverlayPermission = hasOverlay,
                    hasAccessibilityPermission = hasAccessibility,
                    hasWriteSettings = hasWriteSettings,
                    isIgnoringBatteryOpt = ignoringBatteryOpt,
                    sheveryStatus = sheveryStatus,
                    onOpenReliabilityScreen = { showReliabilityScreen = true },
                    onUpdateSettings = { transform ->
                        repo.update { it.copy(settings = transform(it.settings)) }
                    },
                    onExportBackup = { exportLauncher.launch("piene-backup.json") },
                    onImportBackup = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                    updateState = updateState,
                    onOpenUpdater = { showUpdateSheet = true }
                )
            }
        }

                        // Floating Expressive Bottom Navigation Bar
                        PieneFloatingBottomBar(
                            currentTab = currentTab,
                            onSelectTab = ::navigateToTab,
                            onQuickPractice = { showPractice = true },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                        )
                    }
                }
            }
        }
    }

    if (showUpdateSheet) {
        PieneUpdateSheet(
            state = updateState,
            currentVersion = currentVersionName,
            onDismiss = { showUpdateSheet = false }
        )
    }

    // Unified informative rationale popup shown before opening any Android Settings or system permission prompt
    pendingPermissionPrompt?.let { prompt ->
        PienePermissionRationaleDialog(
            prompt = prompt,
            onDismiss = { pendingPermissionPrompt = null },
            onConfirm = {
                pendingPermissionPrompt = null
                when (prompt.kind) {
                    PienePermissionKind.WRITE_SETTINGS -> launchWriteSettingsIntent()
                    PienePermissionKind.NOTIFICATION_LISTENER -> launchNotificationListenerSettings()
                    PienePermissionKind.CALENDAR -> calendarPermLauncher.launch(Manifest.permission.READ_CALENDAR)
                    PienePermissionKind.DND_POLICY -> launchDndPolicySettings()
                    PienePermissionKind.ACCESSIBILITY -> openAccessibilitySettings()
                }
            }
        )
    }
}

private fun isBatteryOptIgnored(context: android.content.Context): Boolean {
    val pm = context.getSystemService(PowerManager::class.java) ?: return false
    return pm.isIgnoringBatteryOptimizations(context.packageName)
}
