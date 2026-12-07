package com.piene.app.service

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.PowerManager
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.core.content.ContextCompat
import com.piene.app.PieneApplication
import com.piene.app.engine.ActionExecutor
import com.piene.app.model.AppThemeMode
import com.piene.app.model.PieneConfig
import com.piene.app.model.PieSliceItem
import com.piene.app.model.SliceKind
import com.piene.app.overlay.EdgeHandleView
import com.piene.app.overlay.PieOverlayView
import com.piene.app.ui.theme.PieneSeedPalettes
import com.piene.app.ui.theme.liftDynamicDarkScheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Accessibility service that tracks foreground apps, performs global actions,
 * and hosts the live edge handles & pie overlay via TYPE_ACCESSIBILITY_OVERLAY
 * (no SYSTEM_ALERT_WINDOW / Display over other apps permission required!).
 */
class PieneAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "PieneA11yOverlay"

        @Volatile
        var instance: PieneAccessibilityService? = null
            private set

        @Volatile
        var currentForegroundPackage: String? = null
            private set

        @Volatile
        var previousForegroundPackage: String? = null
            private set

        private val _foregroundPackageFlow = MutableStateFlow<String?>(null)
        val foregroundPackageFlow: StateFlow<String?> = _foregroundPackageFlow.asStateFlow()

        private val _activeHandlesCount = MutableStateFlow(0)
        val activeHandlesCount: StateFlow<Int> = _activeHandlesCount.asStateFlow()

        private val recentSet = LinkedHashSet<String>()

        fun getRecentPackages(): List<String> = synchronized(recentSet) {
            recentSet.toList().reversed()
        }

        fun isRunning(): Boolean = instance != null

        fun syncWithConfig(config: PieneConfig) {
            instance?.applyConfigNow(config)
        }
    }

    private lateinit var windowManager: WindowManager
    private var serviceScope: CoroutineScope? = null

    private var leftHandle: EdgeHandleView? = null
    private var rightHandle: EdgeHandleView? = null
    private var pieOverlay: PieOverlayView? = null

    private var currentConfig: PieneConfig = PieneConfig()
    private var lastForegroundPkg: String? = null
    private var screenReceiverRegistered = false

    private val screenStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    // Immediately remove all overlay windows so AOD / Doze engages cleanly
                    removeAllOverlays()
                }
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                    refreshOverlaysForCurrentContext()
                }
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        if (!screenReceiverRegistered) {
            runCatching {
                ContextCompat.registerReceiver(this, screenStateReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
                screenReceiverRegistered = true
            }
        }

        serviceScope?.cancel()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        serviceScope = scope

        val repo = PieneApplication.get(this).repository
        currentConfig = repo.config.value
        scope.launch {
            combine(
                repo.config,
                foregroundPackageFlow
            ) { cfg, fgPkg -> cfg to fgPkg }.collect { (cfg, fgPkg) ->
                currentConfig = cfg
                lastForegroundPkg = fgPkg
                refreshOverlaysForCurrentContext()
                pieOverlay?.updateConfig(cfg)
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        refreshOverlaysForCurrentContext()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val pkg = event.packageName?.toString() ?: return
            if (pkg.isBlank() || pkg == "com.android.systemui" || pkg == packageName) return

            val cur = currentForegroundPackage
            if (cur != null && cur != pkg) {
                previousForegroundPackage = cur
            }
            currentForegroundPackage = pkg
            _foregroundPackageFlow.value = pkg

            synchronized(recentSet) {
                recentSet.remove(pkg)
                recentSet.add(pkg)
                if (recentSet.size > 12) {
                    val iter = recentSet.iterator()
                    if (iter.hasNext()) {
                        iter.next()
                        iter.remove()
                    }
                }
            }
        }
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        teardownOverlays()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        teardownOverlays()
        if (instance === this) {
            instance = null
        }
        super.onDestroy()
    }

    private fun teardownOverlays() {
        if (screenReceiverRegistered) {
            runCatching { unregisterReceiver(screenStateReceiver) }
            screenReceiverRegistered = false
        }
        removeAllOverlays()
        serviceScope?.cancel()
        serviceScope = null
    }

    internal fun applyConfigNow(cfg: PieneConfig) {
        currentConfig = cfg
        refreshOverlaysForCurrentContext()
        pieOverlay?.updateConfig(cfg)
    }

    private fun refreshOverlaysForCurrentContext() {
        val cfg = currentConfig
        if (!cfg.enabled || cfg.paused) {
            removeAllOverlays()
            return
        }
        if (shouldSuppressForContext(cfg, lastForegroundPkg)) {
            removeAllOverlays()
        } else {
            syncEdgeHandles(cfg)
        }
    }

    private fun getScreenSize(): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            val dm = resources.displayMetrics
            dm.widthPixels to dm.heightPixels
        }
    }

    private fun shouldSuppressForContext(cfg: PieneConfig, fgPkg: String?): Boolean {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (pm != null && !pm.isInteractive) return true
        if (cfg.settings.pauseInLandscape &&
            resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        ) {
            return true
        }
        if (cfg.settings.pauseOnLockScreen) {
            val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            if (km?.isKeyguardLocked == true) return true
        }
        if (!fgPkg.isNullOrBlank()) {
            if (fgPkg in cfg.settings.excludedPackages) return true
            if (cfg.settings.pauseForGames || cfg.settings.pauseForVideo) {
                val category = runCatching {
                    packageManager.getApplicationInfo(fgPkg, 0).category
                }.getOrDefault(ApplicationInfo.CATEGORY_UNDEFINED)
                if (cfg.settings.pauseForGames && category == ApplicationInfo.CATEGORY_GAME) return true
                if (cfg.settings.pauseForVideo && category == ApplicationInfo.CATEGORY_VIDEO) return true
            }
        }
        return false
    }

    private fun resolveOverlayColors(cfg: PieneConfig): QuadColors {
        val isSystemDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val darkTheme = when (cfg.settings.themeMode) {
            AppThemeMode.LIGHT -> false
            AppThemeMode.DARK -> true
            AppThemeMode.SYSTEM -> isSystemDark
        }
        val seed = PieneSeedPalettes[cfg.settings.seedIndex.coerceIn(0, PieneSeedPalettes.lastIndex)]
        val scheme = when {
            cfg.settings.dynamicTheme && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                if (darkTheme) liftDynamicDarkScheme(dynamicDarkColorScheme(this))
                else dynamicLightColorScheme(this)
            }
            darkTheme -> seed.dark
            else -> seed.light
        }
        val surfaceInt = if (!cfg.settings.dynamicTheme && darkTheme && cfg.settings.seedIndex == 3) {
            Color.rgb(0x41, 0x32, 0x2D)
        } else {
            scheme.surfaceContainerHigh.toArgbInt()
        }
        val onSurfaceInt = if (!cfg.settings.dynamicTheme && darkTheme && cfg.settings.seedIndex == 3) {
            Color.rgb(0xDC, 0xCA, 0xC3)
        } else {
            scheme.onSurface.toArgbInt()
        }
        return QuadColors(
            accent = scheme.primary.toArgbInt(),
            onAccent = scheme.onPrimary.toArgbInt(),
            surface = surfaceInt,
            onSurface = onSurfaceInt
        )
    }

    private data class QuadColors(
        val accent: Int,
        val onAccent: Int,
        val surface: Int,
        val onSurface: Int
    )

    private fun syncEdgeHandles(cfg: PieneConfig) {
        val colors = resolveOverlayColors(cfg)
        if (cfg.handle.leftEdgeEnabled) {
            leftHandle = attachOrUpdateHandle(leftHandle, isRight = false, cfg = cfg, colors = colors)
        } else {
            leftHandle?.let { safeRemoveView(it) }
            leftHandle = null
        }

        if (cfg.handle.rightEdgeEnabled) {
            rightHandle = attachOrUpdateHandle(rightHandle, isRight = true, cfg = cfg, colors = colors)
        } else {
            rightHandle?.let { safeRemoveView(it) }
            rightHandle = null
        }

        _activeHandlesCount.value = (if (leftHandle != null) 1 else 0) + (if (rightHandle != null) 1 else 0)
    }

    private fun attachOrUpdateHandle(
        existing: EdgeHandleView?,
        isRight: Boolean,
        cfg: PieneConfig,
        colors: QuadColors
    ): EdgeHandleView? {
        val (_, screenH) = getScreenSize()
        val density = resources.displayMetrics.density
        val h = cfg.handle

        val lenDp = if (isRight && !h.sameOnBothSides) h.rightLengthDp else h.lengthDp
        val thickDp = if (isRight && !h.sameOnBothSides) h.rightThicknessDp else h.thicknessDp
        val heightPct = if (isRight && !h.sameOnBothSides) h.rightHeightPercent else h.heightPercent

        val touchWidthPx = (thickDp.coerceAtLeast(24) * density).toInt()
        val heightPx = (lenDp * density).toInt().coerceAtLeast((44 * density).toInt())
        val yOffsetPx = ((screenH * (heightPct / 100f)) - heightPx / 2f).toInt()
            .coerceIn(0, (screenH - heightPx).coerceAtLeast(0))

        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS

        val lp = WindowManager.LayoutParams(
            touchWidthPx,
            heightPx,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = (if (isRight) Gravity.END else Gravity.START) or Gravity.TOP
            x = 0
            y = yOffsetPx
            screenOrientation = ActivityInfo.SCREEN_ORIENTATION_BEHIND
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }

        if (existing != null) {
            existing.updateState(cfg, colors.accent, colors.onSurface)
            val updated = runCatching {
                windowManager.updateViewLayout(existing, lp)
                true
            }.getOrDefault(false)
            if (updated) return existing
            safeRemoveView(existing)
        }

        val view = EdgeHandleView(
            context = this,
            isRightEdge = isRight,
            config = cfg,
            accentColor = colors.accent,
            onSurfaceColor = colors.onSurface,
            onSwipeOpenPie = { rightEdge, rx, ry -> openPieOverlay(rightEdge, rx, ry) },
            onDragUpdate = { rx, ry -> pieOverlay?.handlePointerMove(rx, ry) },
            onDragRelease = { rx, ry -> pieOverlay?.handlePointerUp(rx, ry) },
            onDragCancel = { pieOverlay?.closeAnimated() ?: dismissPieOverlay() }
        )
        return runCatching {
            windowManager.addView(view, lp)
            view
        }.onFailure { err ->
            Log.e(TAG, "Failed to attach EdgeHandleView via TYPE_ACCESSIBILITY_OVERLAY (isRight=$isRight)", err)
        }.getOrNull()
    }

    private fun openPieOverlay(isRightEdge: Boolean, rawX: Float, rawY: Float) {
        dismissPieOverlay()
        val (screenW, screenH) = getScreenSize()
        val colors = resolveOverlayColors(currentConfig)
        val view = PieOverlayView(
            context = this,
            config = currentConfig,
            accentColor = colors.accent,
            onAccentColor = colors.onAccent,
            surfaceColor = colors.surface,
            onSurfaceColor = colors.onSurface,
            onSliceSelected = { slice -> handleSliceExecution(slice) },
            onDismissed = { dismissPieOverlay() },
            blockSystemBack = true
        )
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            alpha = 1.0f
            screenOrientation = ActivityInfo.SCREEN_ORIENTATION_BEHIND
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        runCatching {
            leftHandle?.setPieOpen(true)
            rightHandle?.setPieOpen(true)
            windowManager.addView(view, lp)
            pieOverlay = view
            view.openAt(isRightEdge, rawX, rawY, screenW, screenH)
        }.onFailure { err ->
            Log.e(TAG, "Failed to add PieOverlayView via TYPE_ACCESSIBILITY_OVERLAY", err)
            rightHandle?.setPieOpen(false)
            leftHandle?.setPieOpen(false)
        }
    }

    private fun handleSliceExecution(slice: PieSliceItem) {
        if (slice.kind == SliceKind.MODULE || slice.kind == SliceKind.RING) return
        ActionExecutor.executeSlice(this, slice)
    }

    private fun dismissPieOverlay() {
        pieOverlay?.let { safeRemoveView(it) }
        pieOverlay = null
        leftHandle?.setPieOpen(false)
        rightHandle?.setPieOpen(false)
    }

    private fun removeHandles() {
        leftHandle?.let { safeRemoveView(it) }
        leftHandle = null
        rightHandle?.let { safeRemoveView(it) }
        rightHandle = null
        _activeHandlesCount.value = 0
    }

    private fun removeAllOverlays() {
        dismissPieOverlay()
        removeHandles()
    }

    private fun safeRemoveView(view: View) {
        runCatching {
            windowManager.removeViewImmediate(view)
        }
    }

    private fun androidx.compose.ui.graphics.Color.toArgbInt(): Int {
        return Color.argb(
            (alpha * 255f).toInt().coerceIn(0, 255),
            (red * 255f).toInt().coerceIn(0, 255),
            (green * 255f).toInt().coerceIn(0, 255),
            (blue * 255f).toInt().coerceIn(0, 255)
        )
    }
}
