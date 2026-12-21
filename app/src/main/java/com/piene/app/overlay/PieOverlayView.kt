package com.piene.app.overlay

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Build
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.text.TextPaint
import android.text.TextUtils
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.SoundEffectConstants
import android.view.View
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import androidx.core.view.ViewCompat
import com.piene.app.MainActivity
import com.piene.app.engine.ActionExecutor
import com.piene.app.engine.ModuleDataProvider
import com.piene.app.engine.SheveryBridge
import com.piene.app.extension.PieneSmartBridge
import com.piene.app.model.CustomRing
import com.piene.app.model.HapticStrength
import com.piene.app.model.ModuleType
import com.piene.app.model.NowPlayingCoverMode
import com.piene.app.model.NowPlayingSeekStyle
import com.piene.app.model.NowPlayingSliceMode
import com.piene.app.model.PieneConfig
import com.piene.app.model.PieCenterMode
import com.piene.app.model.PieColorStyle
import com.piene.app.model.PieMotionStyle
import com.piene.app.model.PieSliceItem
import com.piene.app.model.PieSoundMode
import com.piene.app.model.PieThemeId
import com.piene.app.model.ThemeCustomization
import com.piene.app.model.SliceKind
import com.piene.app.model.SliderKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

class PieOverlayView(
    context: Context,
    private var config: PieneConfig,
    private val accentColor: Int,
    private val onAccentColor: Int,
    private val surfaceColor: Int,
    private val onSurfaceColor: Int,
    private val onSliceSelected: (PieSliceItem) -> Unit,
    private val onDismissed: () -> Unit,
    private val onBrightnessPermissionNeeded: (() -> Unit)? = null
) : View(context) {

    private val density = resources.displayMetrics.density
    private var visibleSlicesCache: List<PieSliceItem> = config.visibleSlices()
    private val winLoc = IntArray(2)
    private val leftExclusionRect = Rect()
    private val rightExclusionRect = Rect()
    private val appliedLeftExclusionRect = Rect()
    private val appliedRightExclusionRect = Rect()

    private var isRightEdge = true
    private var rawAnchorY = 0f
    private var fallbackScreenW = 0
    private var fallbackScreenH = 0
    private var anchorX = 0f
    private var anchorY = 0f
    private var openProgress = 1f
    private var openAnimator: ValueAnimator? = null
    private var isClosing = false

    private var hoveredSliceIndex = -1
    private var hoveredOuterRingIndex = -1
    private var isHoldActionActive = false
    private var holdSwitchRunnable: Runnable? = null
    private var hoverOpenRunnable: Runnable? = null
    private var lastLocalX: Float = 0f
    private var lastLocalY: Float = 0f

    // Per-slice spring physics for snappy selection pop & neighbor bounce-away
    private val sliceSelectPos = FloatArray(10)
    private val sliceSelectVel = FloatArray(10)
    private val sliceNudgePos = FloatArray(10)
    private val sliceNudgeVel = FloatArray(10)
    private var lastHighlightedIdx = -1
    private val subSelectPos = FloatArray(16)
    private val subSelectVel = FloatArray(16)
    private val subNudgePos = FloatArray(16)
    private val subNudgeVel = FloatArray(16)
    private var lastSubHighlightedIdx = -1
    private val l2SelectPos = FloatArray(16)
    private val l2SelectVel = FloatArray(16)
    private val l2NudgePos = FloatArray(16)
    private val l2NudgeVel = FloatArray(16)
    private var lastL2HighlightedIdx = -1
    private var wheelBouncePos = 0f
    private var wheelBounceVel = 0f
    private var lastSpringFrameMs = 0L

    // Two-stage focused sub-ring & multi-level radial module state
    private var focusedRing: CustomRing? = null
    private var focusedModule: ModuleType? = null
    private var focusedModuleNodes: List<ModuleDataProvider.RadialModuleNode> = emptyList()
    private var prefetchedCalendarNodes: List<ModuleDataProvider.RadialModuleNode>? = null
    private var prefetchedNowPlaying: ModuleDataProvider.NowPlayingSnapshot? = null
    private var prefetchedModesNodes: List<ModuleDataProvider.RadialModuleNode>? = null
    private var prefetchedActiveMode: ModuleDataProvider.RadialModuleNode? = null
    private var focusedNowPlaying: ModuleDataProvider.NowPlayingSnapshot? = null
    private var focusedSliceIndex = -1
    private var focusedSliceCenterRel = 0f
    private var hoveredRingIndex = -1
    private var hoveredModuleIndex = -1
    private var activeSliceIds: Set<String> = emptySet()
    private var ringOpenProgress = 0f
    private var ringAnimator: ValueAnimator? = null

    // Level-2 radial sub-ring (e.g. Calendar event -> Directions / Join / Open / Share)
    private var focusedLevel2ParentIndex = -1
    private var focusedLevel2ParentCenterRel = 0f
    private var focusedLevel2Nodes: List<ModuleDataProvider.RadialModuleNode> = emptyList()
    private var hoveredLevel2Index = -1
    private var level2OpenProgress = 0f
    private var level2Animator: ValueAnimator? = null

    // Now Playing outer curved seek bar state
    private var isSeekingNowPlaying = false
    private var nowPlayingSeekFraction = 0f
    private var lastSeekHapticBucket = -1

    private val hasFocusedOverlay: Boolean
        get() = focusedRing != null || focusedModule != null

    private var activeSlider: SliderSlot? = null
    private var draggedUnauthorizedBrightness = false
    private var topSliderValue = 0.60f
    private var middleSliderValue = 0.50f
    private var bottomSliderValue = 0.30f
    private var sliderDragStartAngle = 0f
    private var sliderDragStartValue = 0.5f
    private var lastSliderHapticBucket = -1

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val slicePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val hubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val sliderFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val sliderTrackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val ellipsizeTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val dateFormat = SimpleDateFormat("d EEE", Locale.getDefault())
    private val dayFormat = SimpleDateFormat("EEE", Locale.getDefault())
    private val monthDayFormat = SimpleDateFormat("MMM d", Locale.getDefault())

    private var cachedCenterPrimary: String = ""
    private var cachedCenterSecondary: String = ""
    private var cachedSystemHapticEnabled: Boolean = true
    private var straightSeekTickPending: Boolean = false
    private val straightSeekTickRunnable = Runnable {
        straightSeekTickPending = false
        if (isAttachedToWindow && !isClosing && focusedModule == ModuleType.NOW_PLAYING) {
            invalidate()
        }
    }

    private var viewScope: CoroutineScope? = null

    private val cachedVibrator: Vibrator? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }
    private val cachedAudioManager: AudioManager? by lazy {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    private val cachedSupportsClickPrimitive: Boolean by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val v = cachedVibrator
            v != null && v.hasVibrator() && runCatching {
                v.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK)
            }.getOrDefault(false)
        } else false
    }
    private val cachedTouchVibrationAttrs: VibrationAttributes? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            VibrationAttributes.Builder()
                .setUsage(VibrationAttributes.USAGE_TOUCH)
                .build()
        } else null
    }

    private enum class SliderSlot { TOP, MIDDLE, BOTTOM }

    fun updateConfig(newConfig: PieneConfig) {
        this.config = newConfig
        this.visibleSlicesCache = newConfig.visibleSlices()
        recomputeAnchor()
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        appliedLeftExclusionRect.setEmpty()
        appliedRightExclusionRect.setEmpty()
        applyGestureExclusion()
    }

    override fun onDetachedFromWindow() {
        appliedLeftExclusionRect.setEmpty()
        appliedRightExclusionRect.setEmpty()
        cancelHoldSwitch()
        removeCallbacks(straightSeekTickRunnable)
        straightSeekTickPending = false
        viewScope?.cancel()
        viewScope = null
        openAnimator?.removeAllListeners()
        openAnimator?.cancel()
        ringAnimator?.removeAllListeners()
        ringAnimator?.cancel()
        level2Animator?.removeAllListeners()
        level2Animator?.cancel()
        prefetchedCalendarNodes = null
        prefetchedNowPlaying = null
        prefetchedModesNodes = null
        prefetchedActiveMode = null
        focusedNowPlaying = null
        focusedModuleNodes = emptyList()
        focusedLevel2Nodes = emptyList()
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        recomputeAnchor()
        applyGestureExclusion()
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        recomputeAnchor()
        applyGestureExclusion()
    }

    private fun applyGestureExclusion() {
        val effW = if (width > 0) width else fallbackScreenW
        val effH = if (height > 0) height else fallbackScreenH
        if (effW <= 0 || effH <= 0) return
        val edgeW = (80f * density).toInt().coerceAtMost(effW / 2)
        val maxBandH = (196f * density).toInt().coerceAtMost(effH)
        val halfBand = maxBandH / 2
        val targetY = if (rawAnchorY > 0f) (rawAnchorY - winLoc[1]) else anchorY
        val centerY = targetY.toInt().coerceIn(halfBand, (effH - halfBand).coerceAtLeast(halfBand))
        val top = (centerY - halfBand).coerceIn(0, (effH - maxBandH).coerceAtLeast(0))
        val bottom = (top + maxBandH).coerceAtMost(effH)
        leftExclusionRect.set(0, top, edgeW, bottom)
        rightExclusionRect.set(effW - edgeW, top, effW, bottom)
        if (leftExclusionRect != appliedLeftExclusionRect || rightExclusionRect != appliedRightExclusionRect) {
            appliedLeftExclusionRect.set(leftExclusionRect)
            appliedRightExclusionRect.set(rightExclusionRect)
            ViewCompat.setSystemGestureExclusionRects(
                this,
                listOf(Rect(leftExclusionRect), Rect(rightExclusionRect))
            )
        }
    }

    private fun recomputeAnchor() {
        getLocationOnScreen(winLoc)
        val dm = resources.displayMetrics
        val effW = if (width > 0) width else if (fallbackScreenW > 0) fallbackScreenW else dm.widthPixels
        val effH = if (height > 0) height else if (fallbackScreenH > 0) fallbackScreenH else dm.heightPixels

        val localAnchorY = rawAnchorY - winLoc[1]
        val safeEdgePad = (92f * density).coerceAtMost(effH * 0.20f)
        anchorX = if (isRightEdge) effW.toFloat() else 0f
        anchorY = localAnchorY.coerceIn(safeEdgePad, (effH - safeEdgePad).coerceAtLeast(safeEdgePad))
    }

    fun openAt(rightEdge: Boolean, rawX: Float, rawY: Float, screenW: Int = 0, screenH: Int = 0) {
        isClosing = false
        isRightEdge = rightEdge
        rawAnchorY = rawY
        fallbackScreenW = screenW
        fallbackScreenH = screenH
        recomputeAnchor()
        applyGestureExclusion()

        hoveredSliceIndex = -1
        hoveredOuterRingIndex = -1
        cancelHoldSwitch()
        sliceSelectPos.fill(0f)
        sliceSelectVel.fill(0f)
        sliceNudgePos.fill(0f)
        sliceNudgeVel.fill(0f)
        lastHighlightedIdx = -1
        subSelectPos.fill(0f)
        subSelectVel.fill(0f)
        subNudgePos.fill(0f)
        subNudgeVel.fill(0f)
        lastSubHighlightedIdx = -1
        l2SelectPos.fill(0f)
        l2SelectVel.fill(0f)
        l2NudgePos.fill(0f)
        l2NudgeVel.fill(0f)
        lastL2HighlightedIdx = -1
        wheelBouncePos = 0f
        wheelBounceVel = 0f
        lastSpringFrameMs = SystemClock.uptimeMillis()
        focusedRing = null
        focusedModule = null
        focusedModuleNodes = emptyList()
        focusedNowPlaying = null
        focusedSliceIndex = -1
        hoveredRingIndex = -1
        hoveredModuleIndex = -1
        ringOpenProgress = 0f
        clearLevel2Immediate()
        isSeekingNowPlaying = false
        activeSlider = null
        draggedUnauthorizedBrightness = false
        lastSliderHapticBucket = -1

        // Cache center-hub text and system haptic setting once per pie open (zero IPC/allocations in onDraw)
        refreshCenterHubCache()
        cachedSystemHapticEnabled = isSystemHapticEnabled()

        // Prefetch Calendar, Now Playing & Modes asynchronously on Dispatchers.IO so frame 1 never stalls
        prefetchedCalendarNodes = null
        prefetchedNowPlaying = null
        prefetchedModesNodes = null
        prefetchedActiveMode = null
        viewScope?.cancel()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        viewScope = scope
        val appCtx = context.applicationContext
        val visSlices = visibleSlicesCache
        val hasCal = visSlices.any { it.kind == SliceKind.MODULE && it.module == ModuleType.CALENDAR }
        val hasNp = visSlices.any { it.kind == SliceKind.MODULE && it.module == ModuleType.NOW_PLAYING }
        val hasModes = visSlices.any { it.kind == SliceKind.MODULE && it.module == ModuleType.MODES }
        val hiddenModes = config.hiddenModeIds

        if (hasCal || hasNp || hasModes) {
            scope.launch(Dispatchers.IO) {
                val cal = if (hasCal) ModuleDataProvider.getCalendarNodes(appCtx) else null
                val np = if (hasNp) ModuleDataProvider.getNowPlayingSnapshot(appCtx) else null
                val modes = if (hasModes) ModuleDataProvider.getModesNodes(appCtx, hiddenModes) else null
                withContext(Dispatchers.Main.immediate) {
                    if (!isAttachedToWindow || isClosing) return@withContext
                    if (cal != null) {
                        prefetchedCalendarNodes = cal
                        if (focusedModule == ModuleType.CALENDAR && focusedModuleNodes.isEmpty()) {
                            focusedModuleNodes = cal
                        }
                    }
                    if (np != null) {
                        prefetchedNowPlaying = np
                        if (focusedModule == ModuleType.NOW_PLAYING && focusedNowPlaying == null) {
                            focusedNowPlaying = np
                            focusedModuleNodes = np.controls
                            nowPlayingSeekFraction = np.progressFraction
                        }
                    }
                    if (modes != null) {
                        prefetchedModesNodes = modes
                        prefetchedActiveMode = modes.firstOrNull { it.isActive }
                        if (focusedModule == ModuleType.MODES && focusedModuleNodes.isEmpty()) {
                            focusedModuleNodes = modes
                        }
                    }
                    invalidate()
                }
            }
        }

        refreshActiveTileStates()

        topSliderValue = ActionExecutor.readSliderFraction(context, config.topSlider)
        middleSliderValue = ActionExecutor.readSliderFraction(context, config.middleSlider)
        bottomSliderValue = ActionExecutor.readSliderFraction(context, config.bottomSlider)

        openAnimator?.cancel()
        if (!ValueAnimator.areAnimatorsEnabled()) {
            openProgress = 1f
            invalidate()
        } else {
            openProgress = 0f
            val speedScale = (config.look.currentCustomization().motionSpeedPercent / 100f).coerceIn(0.4f, 2f)
            val durationMs = (220f / speedScale).toLong().coerceIn(80L, 420L)
            openAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = durationMs
                interpolator = DecelerateInterpolator(1.6f)
                addUpdateListener {
                    openProgress = it.animatedValue as Float
                    invalidate()
                }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        openProgress = 1f
                        invalidate()
                    }
                })
                start()
            }
        }
    }

    private fun refreshCenterHubCache() {
        val now = Date()
        when (config.look.centerMode) {
            PieCenterMode.CLOCK -> {
                cachedCenterPrimary = timeFormat.format(now)
                cachedCenterSecondary = dateFormat.format(now)
            }
            PieCenterMode.DATE_BATTERY -> {
                cachedCenterPrimary = "${readBatteryPercent()}%"
                cachedCenterSecondary = dateFormat.format(now)
            }
            PieCenterMode.DATE -> {
                cachedCenterPrimary = dayFormat.format(now)
                cachedCenterSecondary = monthDayFormat.format(now)
            }
            PieCenterMode.EMPTY -> {
                cachedCenterPrimary = ""
                cachedCenterSecondary = ""
            }
        }
    }

    private fun refreshActiveTileStates() {
        val active = HashSet<String>()
        visibleSlicesCache.forEach { slice ->
            if (ActionExecutor.isSliceActive(context, slice)) active.add(slice.id)
        }
        resolveActiveOuterRing()?.items?.forEach { item ->
            if (ActionExecutor.isSliceActive(context, item)) active.add(item.id)
        }
        activeSliceIds = active
    }

    private fun refreshSubRingActiveStates(ring: CustomRing) {
        val next = HashSet(activeSliceIds)
        ring.items.forEach { item ->
            if (ActionExecutor.isSliceActive(context, item)) next.add(item.id) else next.remove(item.id)
        }
        activeSliceIds = next
    }

    fun handlePointerMove(rawX: Float, rawY: Float) {
        if (isClosing) return
        val prevSlice = hoveredSliceIndex
        val prevRing = focusedRing
        val prevRingIdx = hoveredRingIndex
        val prevOuterIdx = hoveredOuterRingIndex
        val prevMod = focusedModule
        val prevModIdx = hoveredModuleIndex
        val prevL2Idx = hoveredLevel2Index
        val prevSlider = activeSlider
        val prevSeeking = isSeekingNowPlaying
        val prevSeekFrac = nowPlayingSeekFraction

        evaluateHitTest(rawX - winLoc[0], rawY - winLoc[1])

        val changed = hoveredSliceIndex != prevSlice ||
            focusedRing !== prevRing ||
            hoveredRingIndex != prevRingIdx ||
            hoveredOuterRingIndex != prevOuterIdx ||
            focusedModule != prevMod ||
            hoveredModuleIndex != prevModIdx ||
            hoveredLevel2Index != prevL2Idx ||
            activeSlider != prevSlider ||
            activeSlider != null ||
            isSeekingNowPlaying != prevSeeking ||
            (isSeekingNowPlaying && abs(nowPlayingSeekFraction - prevSeekFrac) > 0.002f)

        if (changed) {
            invalidate()
        }
    }

    fun handlePointerUp(rawX: Float, rawY: Float) {
        if (isClosing) return
        getLocationOnScreen(winLoc)
        evaluateHitTest(rawX - winLoc[0], rawY - winLoc[1])

        // 1. Focused radial module release (Now Playing seek / controls, Calendar events & Level-2 Directions, Recent Apps, Current App)
        if (focusedModule != null) {
            when {
                isSeekingNowPlaying -> {
                    ModuleDataProvider.seekActiveMedia(context, nowPlayingSeekFraction)
                }
                focusedLevel2Nodes.isNotEmpty() && hoveredLevel2Index in focusedLevel2Nodes.indices -> {
                    val node = focusedLevel2Nodes[hoveredLevel2Index]
                    node.onExecute(context)
                }
                hoveredModuleIndex in focusedModuleNodes.indices -> {
                    val node = focusedModuleNodes[hoveredModuleIndex]
                    node.onExecute(context)
                }
            }
            closeAnimated()
            return
        }

        val releasedSlider = activeSlider
        if (releasedSlider != null) {
            val (kind, value) = when (releasedSlider) {
                SliderSlot.TOP -> config.topSlider to topSliderValue
                SliderSlot.MIDDLE -> config.middleSlider to middleSliderValue
                SliderSlot.BOTTOM -> config.bottomSlider to bottomSliderValue
            }
            PieneSmartBridge.emitSliderChanged(context, kind, value)
        }

        val activeOuterRing = resolveActiveOuterRing()
        val selectedItem: PieSliceItem? = when {
            activeSlider != null -> null
            focusedRing != null && hoveredRingIndex in (focusedRing?.items?.indices ?: IntRange.EMPTY) -> {
                focusedRing!!.items[hoveredRingIndex]
            }
            focusedRing != null -> null
            activeOuterRing != null && hoveredOuterRingIndex in activeOuterRing.items.indices -> {
                activeOuterRing.items[hoveredOuterRingIndex]
            }
            hoveredSliceIndex in visibleSlicesCache.indices -> {
                val slice = visibleSlicesCache[hoveredSliceIndex]
                when {
                    slice.kind == SliceKind.RING -> null
                    slice.kind == SliceKind.MODULE -> null
                    isHoldActionActive && slice.hold != null -> slice.hold.toExecutableSlice()
                    else -> slice
                }
            }
            else -> null
        }

        cancelHoldSwitch()
        val needsBrightnessPrompt = draggedUnauthorizedBrightness
        draggedUnauthorizedBrightness = false
        if (selectedItem != null) {
            onSliceSelected(selectedItem)
        }
        closeAnimated()
        if (needsBrightnessPrompt && !Settings.System.canWrite(context) && !SheveryBridge.status.value.isReady) {
            val now = SystemClock.uptimeMillis()
            if (onBrightnessPermissionNeeded != null) {
                onBrightnessPermissionNeeded.invoke()
            } else if (now - lastBrightnessPromptMs >= BRIGHTNESS_PROMPT_COOLDOWN_MS) {
                lastBrightnessPromptMs = now
                runCatching {
                    context.startActivity(
                        MainActivity.createPermissionPromptIntent(context, MainActivity.PROMPT_WRITE_SETTINGS)
                    )
                }
            }
        }
    }

    fun closeAnimated() {
        if (isClosing) return
        isClosing = true
        cancelHoldSwitch()
        openAnimator?.cancel()
        ringAnimator?.cancel()
        level2Animator?.cancel()

        if (!ValueAnimator.areAnimatorsEnabled() || openProgress <= 0.01f) {
            onDismissed()
            return
        }

        val startOpen = openProgress
        val startRing = ringOpenProgress
        val startL2 = level2OpenProgress
        val speedScale = (config.look.currentCustomization().motionSpeedPercent / 100f).coerceIn(0.4f, 2f)
        val durationMs = (200f / speedScale).toLong().coerceIn(70L, 380L)
        openAnimator = ValueAnimator.ofFloat(1f, 0f).apply {
            duration = durationMs
            interpolator = AccelerateInterpolator(1.6f)
            addUpdateListener {
                val frac = it.animatedValue as Float
                openProgress = startOpen * frac
                ringOpenProgress = startRing * frac
                level2OpenProgress = startL2 * frac
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    openProgress = 0f
                    ringOpenProgress = 0f
                    level2OpenProgress = 0f
                    onDismissed()
                }
            })
            start()
        }
    }

    private fun cancelHoldSwitch() {
        holdSwitchRunnable?.let { removeCallbacks(it) }
        holdSwitchRunnable = null
        hoverOpenRunnable?.let { removeCallbacks(it) }
        hoverOpenRunnable = null
        isHoldActionActive = false
    }

    private fun scheduleHoldSwitch(sliceIndex: Int) {
        cancelHoldSwitch()
        val slice = visibleSlicesCache.getOrNull(sliceIndex) ?: return
        if (config.settings.inPlaceSubRings && (slice.kind == SliceKind.RING || (slice.kind == SliceKind.MODULE && slice.module != null))) {
            val r = Runnable {
                if (hoveredSliceIndex == sliceIndex && focusedRing == null && focusedModule == null && activeSlider == null) {
                    val centerRel = computeSliceCenterRel(sliceIndex)
                    if (slice.kind == SliceKind.RING) {
                        val targetRing = config.rings.firstOrNull { it.id == slice.ringId }
                        if (targetRing != null && targetRing.items.isNotEmpty()) {
                            performTickHaptic(stronger = true)
                            enterFocusedRing(targetRing, sliceIndex, centerRel)
                            evaluateHitTest(lastLocalX, lastLocalY)
                            invalidate()
                        }
                    } else if (slice.kind == SliceKind.MODULE && slice.module != null) {
                        performTickHaptic(stronger = true)
                        enterFocusedModule(slice.module, sliceIndex, centerRel)
                        evaluateHitTest(lastLocalX, lastLocalY)
                        invalidate()
                    }
                }
            }
            hoverOpenRunnable = r
            postDelayed(r, 250L)
            return
        }
        if (slice.hold == null || slice.kind == SliceKind.RING || slice.kind == SliceKind.MODULE) return
        val r = Runnable {
            if (hoveredSliceIndex == sliceIndex && focusedRing == null && focusedModule == null && activeSlider == null) {
                isHoldActionActive = true
                performTickHaptic(stronger = true)
                invalidate()
            }
        }
        holdSwitchRunnable = r
        postDelayed(r, 500L)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                handlePointerMove(event.rawX, event.rawY)
                return true
            }
            MotionEvent.ACTION_UP -> {
                handlePointerUp(event.rawX, event.rawY)
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                closeAnimated()
                return true
            }
        }
        return true
    }

    private fun enterFocusedRing(ring: CustomRing, sliceIdx: Int, sliceCenterRel: Float) {
        if (focusedRing?.id == ring.id) return
        focusedRing = ring
        focusedSliceIndex = sliceIdx
        focusedSliceCenterRel = sliceCenterRel
        hoveredRingIndex = -1
        activeSlider = null
        refreshSubRingActiveStates(ring)

        ringAnimator?.cancel()
        if (!ValueAnimator.areAnimatorsEnabled()) {
            ringOpenProgress = 1f
            invalidate()
        } else {
            ringAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 165L
                interpolator = DecelerateInterpolator(2.2f)
                addUpdateListener {
                    ringOpenProgress = it.animatedValue as Float
                    invalidate()
                }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        ringOpenProgress = 1f
                        invalidate()
                    }
                })
                start()
            }
        }
    }

    private fun exitFocusedRing() {
        if (focusedRing == null) return
        ringAnimator?.cancel()
        val collapsingRing = focusedRing
        val collapsingSlice = focusedSliceIndex
        val startRp = ringOpenProgress
        if (!ValueAnimator.areAnimatorsEnabled() || startRp <= 0.05f) {
            focusedRing = null
            focusedSliceIndex = -1
            hoveredRingIndex = -1
            ringOpenProgress = 0f
            invalidate()
            return
        }
        hoveredRingIndex = -1
        ringAnimator = ValueAnimator.ofFloat(startRp, 0f).apply {
            duration = 135L
            interpolator = DecelerateInterpolator(2.0f)
            addUpdateListener {
                ringOpenProgress = it.animatedValue as Float
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (focusedRing === collapsingRing && focusedSliceIndex == collapsingSlice) {
                        focusedRing = null
                        focusedSliceIndex = -1
                        hoveredRingIndex = -1
                        ringOpenProgress = 0f
                        invalidate()
                    }
                }
            })
            start()
        }
    }

    private fun enterFocusedModule(module: ModuleType, sliceIdx: Int, sliceCenterRel: Float) {
        if (focusedModule == module) return
        focusedRing = null
        focusedModule = module
        focusedSliceIndex = sliceIdx
        focusedSliceCenterRel = sliceCenterRel
        hoveredModuleIndex = -1
        isSeekingNowPlaying = false
        lastSeekHapticBucket = -1
        clearLevel2Immediate()
        activeSlider = null

        when (module) {
            ModuleType.NOW_PLAYING -> {
                val snap = prefetchedNowPlaying ?: ModuleDataProvider.getNowPlayingSnapshot(context)
                focusedNowPlaying = snap
                prefetchedNowPlaying = snap
                focusedModuleNodes = snap.controls
                nowPlayingSeekFraction = snap.progressFraction
            }
            ModuleType.CALENDAR -> {
                focusedNowPlaying = null
                focusedModuleNodes = prefetchedCalendarNodes ?: ModuleDataProvider.getCalendarNodes(context)
                prefetchedCalendarNodes = null
            }
            ModuleType.RECENT_APPS -> {
                focusedNowPlaying = null
                focusedModuleNodes = ModuleDataProvider.getRecentAppNodes(context)
            }
            ModuleType.CURRENT_APP -> {
                focusedNowPlaying = null
                focusedModuleNodes = ModuleDataProvider.getCurrentAppNodes(context)
            }
            ModuleType.MODES -> {
                focusedNowPlaying = null
                val modes = prefetchedModesNodes ?: ModuleDataProvider.getModesNodes(context, config.hiddenModeIds)
                prefetchedModesNodes = null
                prefetchedActiveMode = modes.firstOrNull { it.isActive }
                focusedModuleNodes = modes
            }
        }

        ringAnimator?.cancel()
        if (!ValueAnimator.areAnimatorsEnabled()) {
            ringOpenProgress = 1f
            invalidate()
        } else {
            ringAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 165L
                interpolator = DecelerateInterpolator(2.2f)
                addUpdateListener {
                    ringOpenProgress = it.animatedValue as Float
                    invalidate()
                }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        ringOpenProgress = 1f
                        invalidate()
                    }
                })
                start()
            }
        }
    }

    private fun exitFocusedModule() {
        if (focusedModule == null) return
        ringAnimator?.cancel()
        clearLevel2Immediate()
        isSeekingNowPlaying = false
        val collapsingMod = focusedModule
        val collapsingSlice = focusedSliceIndex
        val startRp = ringOpenProgress
        if (!ValueAnimator.areAnimatorsEnabled() || startRp <= 0.05f) {
            focusedModule = null
            focusedModuleNodes = emptyList()
            focusedNowPlaying = null
            focusedSliceIndex = -1
            hoveredModuleIndex = -1
            ringOpenProgress = 0f
            invalidate()
            return
        }
        hoveredModuleIndex = -1
        ringAnimator = ValueAnimator.ofFloat(startRp, 0f).apply {
            duration = 135L
            interpolator = DecelerateInterpolator(2.0f)
            addUpdateListener {
                ringOpenProgress = it.animatedValue as Float
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (focusedModule == collapsingMod && focusedSliceIndex == collapsingSlice) {
                        focusedModule = null
                        focusedModuleNodes = emptyList()
                        focusedNowPlaying = null
                        focusedSliceIndex = -1
                        hoveredModuleIndex = -1
                        ringOpenProgress = 0f
                        invalidate()
                    }
                }
            })
            start()
        }
    }

    private fun enterLevel2(parentIdx: Int, parentCenterRel: Float, subNodes: List<ModuleDataProvider.RadialModuleNode>) {
        if (focusedLevel2ParentIndex == parentIdx && focusedLevel2Nodes.isNotEmpty()) return
        focusedLevel2ParentIndex = parentIdx
        focusedLevel2ParentCenterRel = parentCenterRel
        focusedLevel2Nodes = subNodes
        hoveredLevel2Index = -1
        level2Animator?.cancel()
        if (!ValueAnimator.areAnimatorsEnabled()) {
            level2OpenProgress = 1f
            invalidate()
        } else {
            level2Animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 150L
                interpolator = DecelerateInterpolator(2.2f)
                addUpdateListener {
                    level2OpenProgress = it.animatedValue as Float
                    invalidate()
                }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        level2OpenProgress = 1f
                        invalidate()
                    }
                })
                start()
            }
        }
    }

    private fun clearLevel2Immediate() {
        level2Animator?.cancel()
        focusedLevel2ParentIndex = -1
        focusedLevel2Nodes = emptyList()
        hoveredLevel2Index = -1
        level2OpenProgress = 0f
    }

    private fun computeNodeFanLayout(count: Int, centerRelInput: Float, isLevel2: Boolean = false): Triple<Float, Float, Float> {
        val safeCount = count.coerceAtLeast(1)
        val isSolid = config.look.activeTheme == PieThemeId.SOLID
        val gapDeg = if (isSolid) 0f else {
            PieMenuGeometry.computeSliceGapDeg(false, config.look.currentCustomization().sliceGapDp).coerceAtMost(4.5f)
        }
        if (config.settings.inPlaceSubRings && !isLevel2) {
            val fullSpan = computeTotalSpanDeg()
            val totalSpan = minOf(fullSpan, safeCount * 38f + (safeCount - 1) * gapDeg)
            val perTile = ((totalSpan - (safeCount - 1) * gapDeg) / safeCount).coerceAtLeast(14f)
            val startRel = -totalSpan / 2f
            return Triple(startRel, perTile, gapDeg)
        }
        val maxTotalSpan = if (safeCount <= 3) 64f else if (safeCount <= 5) 98f else 132f
        val perTile = (18.2f).coerceAtMost((maxTotalSpan / safeCount) - gapDeg).coerceAtLeast(13.5f)
        val totalSpan = safeCount * perTile + (safeCount - 1) * gapDeg
        val startRel = (centerRelInput - totalSpan / 2f).coerceIn(-88f, 88f - totalSpan)
        return Triple(startRel, perTile, gapDeg)
    }

    private fun hasAnySlider(): Boolean =
        config.topSlider != SliderKind.OFF ||
            config.middleSlider != SliderKind.OFF ||
            config.bottomSlider != SliderKind.OFF

    private fun resolveActiveOuterRing(): CustomRing? {
        if (!config.outerRingEnabled) return null
        val ring = config.rings.firstOrNull { it.id == config.outerRingId }
            ?: config.rings.firstOrNull()
        return ring?.takeIf { it.items.isNotEmpty() }
    }

    private fun computeOuterRingRadii(mainOuterR: Float): Pair<Float, Float> {
        val inner = mainOuterR + 6f * density
        val outer = inner + 44f * density
        return inner to outer
    }

    private fun computeSliderBaseInnerR(mainOuterR: Float): Float {
        return if (resolveActiveOuterRing() != null) {
            computeOuterRingRadii(mainOuterR).second + 6f * density
        } else {
            mainOuterR + 8f * density
        }
    }

    private fun computeOuterRadiusPx(): Float = config.look.pieSizeDp * density

    private fun computePieIconScale(): Float = (config.look.pieSizeDp / 170f).coerceIn(0.68f, 1.35f)

    private fun computeInnerRadiusPx(outerR: Float): Float {
        val holeFrac = (config.look.currentCustomization().holePercent / 100f).coerceIn(0.28f, 0.56f)
        return outerR * holeFrac
    }

    private fun computeTotalSpanDeg(): Float =
        PieMenuGeometry.computeTotalSpanDeg()

    private fun computeSliceCenterRel(sliceIndex: Int): Float {
        val count = visibleSlicesCache.size.coerceAtLeast(1)
        val totalSpan = computeTotalSpanDeg()
        val isSolid = config.look.activeTheme == PieThemeId.SOLID
        val gapDeg = PieMenuGeometry.computeSliceGapDeg(isSolid, config.look.currentCustomization().sliceGapDp)
        val sliceSweep = ((totalSpan / count) - gapDeg).coerceAtLeast(10f)
        val startRel = -totalSpan / 2f
        val relStart = startRel + sliceIndex * (sliceSweep + gapDeg) + gapDeg / 2f
        return relStart + sliceSweep / 2f
    }

    private fun computeFanLayout(ring: CustomRing): Triple<Float, Float, Float> {
        val count = ring.items.size.coerceAtLeast(1)
        val isSolid = config.look.activeTheme == PieThemeId.SOLID
        val gapDeg = if (isSolid) 0f else {
            PieMenuGeometry.computeSliceGapDeg(false, config.look.currentCustomization().sliceGapDp).coerceAtMost(4.5f)
        }
        if (config.settings.inPlaceSubRings) {
            val fullSpan = computeTotalSpanDeg()
            val totalSpan = minOf(fullSpan, count * 38f + (count - 1) * gapDeg)
            val perTile = ((totalSpan - (count - 1) * gapDeg) / count).coerceAtLeast(14f)
            val startRel = -totalSpan / 2f
            return Triple(startRel, perTile, gapDeg)
        }
        val maxTotalSpan = if (count <= 3) 64f else if (count <= 5) 98f else 132f
        val perTile = (18.2f).coerceAtMost((maxTotalSpan / count) - gapDeg).coerceAtLeast(13.5f)
        val totalSpan = count * perTile + (count - 1) * gapDeg
        val startRel = (focusedSliceCenterRel - totalSpan / 2f).coerceIn(-88f, 88f - totalSpan)
        return Triple(startRel, perTile, gapDeg)
    }

    private fun evaluateHitTest(px: Float, py: Float) {
        lastLocalX = px
        lastLocalY = py
        val dx = px - anchorX
        val dy = py - anchorY
        val rawDist = hypot(dx, dy)
        val outerR = computeOuterRadiusPx()
        val innerR = computeInnerRadiusPx(outerR)
        val inPlace = config.settings.inPlaceSubRings
        val reachMul = if (!inPlace) (config.settings.radialReachPercent / 100f).coerceIn(1.0f, 1.8f) else 1f
        val dist = rawDist * reachMul

        val inwardX = if (isRightEdge) -dx else dx
        val relAngleDeg = Math.toDegrees(atan2(dy.toDouble(), inwardX.toDouble())).toFloat()

        // 1a. If ANY focused radial module is open:
        val mod = focusedModule
        if (mod != null) {
            val exitR = if (inPlace) innerR * 0.92f else outerR - 8f * density
            if (dist < exitR) {
                exitFocusedModule()
                evaluateHitTest(px, py)
                return
            }
            if (!inPlace && dist < outerR + 10f * density) {
                hoveredModuleIndex = -1
                isSeekingNowPlaying = false
                if (focusedLevel2Nodes.isNotEmpty()) clearLevel2Immediate()
                return
            }

            val level1OuterR = if (inPlace) outerR else outerR + 83f * density
            val flick = config.settings.flickToSelect
            // Level 2A: Now Playing curved outer seek bar
            val seekMinDist = if (inPlace) level1OuterR + 6f * density else level1OuterR + 4f * density
            val seekMaxDist = if (flick) Float.MAX_VALUE else if (inPlace) outerR + 64f * density else outerR + 140f * density
            if (mod == ModuleType.NOW_PLAYING &&
                config.nowPlaying.seekStyle != NowPlayingSeekStyle.OFF &&
                dist >= seekMinDist &&
                dist <= seekMaxDist
            ) {
                isSeekingNowPlaying = true
                hoveredModuleIndex = -1
                val seekCenter = if (inPlace) 0f else focusedSliceCenterRel.coerceIn(-40f, 40f)
                val seekHalfSpan = 42f
                // Bottom (+seekHalfSpan) = 0%, Top (-seekHalfSpan) = 100% (matching Sensu's 1:28 bottom -> 3:34 top!)
                val frac = (((seekCenter + seekHalfSpan) - relAngleDeg) / (seekHalfSpan * 2f)).coerceIn(0f, 1f)
                nowPlayingSeekFraction = frac
                val bucket = (frac * 18f).toInt()
                if (bucket != lastSeekHapticBucket) {
                    lastSeekHapticBucket = bucket
                    performTickHaptic()
                }
                return
            }
            isSeekingNowPlaying = false

            // Level 2B: Second expandable radial ring (e.g. Calendar event -> Directions / Join / Open / Share)
            if (focusedLevel2Nodes.isNotEmpty()) {
                val l2OuterR = if (inPlace) outerR + 68f * density else outerR + 148f * density
                if (dist < level1OuterR - 4f * density) {
                    clearLevel2Immediate()
                } else if (!flick && dist > l2OuterR + 8f * density) {
                    hoveredLevel2Index = -1
                    return
                } else {
                    val (l2Start, l2PerTile, l2Gap) = computeNodeFanLayout(
                        focusedLevel2Nodes.size,
                        focusedLevel2ParentCenterRel,
                        isLevel2 = true
                    )
                    val l2Idx = ((relAngleDeg - l2Start) / (l2PerTile + l2Gap)).toInt()
                    val nextL2 = if (l2Idx in focusedLevel2Nodes.indices) l2Idx else -1
                    if (nextL2 != hoveredLevel2Index) {
                        hoveredLevel2Index = nextL2
                        if (nextL2 >= 0) performTickHaptic()
                    }
                    return
                }
            }

            // Level 1 module fan hit-test
            val level1MaxDist = if (inPlace) level1OuterR + 12f * density else level1OuterR + 8f * density
            if (!flick && dist > level1MaxDist) {
                hoveredModuleIndex = -1
                return
            }
            val (startRel, perTile, gapDeg) = computeNodeFanLayout(focusedModuleNodes.size, focusedSliceCenterRel, isLevel2 = false)
            val step = perTile + gapDeg
            val idx = ((relAngleDeg - startRel) / step).toInt()
            val nextIdx = if (idx in focusedModuleNodes.indices) idx else -1
            if (nextIdx != hoveredModuleIndex) {
                hoveredModuleIndex = nextIdx
                if (nextIdx >= 0) performTickHaptic()
            }

            // Push further outward past Level 1 through a node with subNodes -> open Level 2!
            if (dist >= level1OuterR + 2f * density && nextIdx in focusedModuleNodes.indices) {
                val node = focusedModuleNodes[nextIdx]
                if (node.subNodes.isNotEmpty()) {
                    val parentCenterRel = startRel + nextIdx * step + perTile / 2f
                    enterLevel2(nextIdx, parentCenterRel, node.subNodes)
                }
            }
            return
        }

        // 1b. If ANY focused sub-ring is open:
        val ring = focusedRing
        if (ring != null) {
            val exitR = if (inPlace) innerR * 0.92f else outerR - 8f * density
            if (dist < exitR) {
                exitFocusedRing()
                // Immediately re-evaluate so the main wheel highlights the slice under the thumb right away
                evaluateHitTest(px, py)
                return
            }
            // Hysteresis band only needed when sub-ring is stacked outside the main wheel
            if (!inPlace && dist < outerR + 10f * density) {
                hoveredRingIndex = -1
                return
            }
            val fanOuterR = if (inPlace) outerR + 12f * density else outerR + 83f * density
            if (!config.settings.flickToSelect && dist > fanOuterR + 8f * density) {
                hoveredRingIndex = -1
                return
            }
            // In the sub-ring band -> select & expand hovered tile
            val (startRel, perTile, gapDeg) = computeFanLayout(ring)
            val step = perTile + gapDeg
            val idx = ((relAngleDeg - startRel) / step).toInt()
            val nextRingIdx = if (idx in ring.items.indices) idx else -1
            if (nextRingIdx != hoveredRingIndex) {
                hoveredRingIndex = nextRingIdx
                if (nextRingIdx >= 0) performTickHaptic()
            }
            return
        }

        // 2. If already dragging an outer slider, allow pulling back inward to exit back to the inner ring!
        val bandThicknessPx = config.look.currentCustomization().sliderBandThicknessDp.coerceIn(24, 56) * density
        val sliderBaseInner = computeSliderBaseInnerR(outerR)
        val sliderRingInner = sliderBaseInner - 3.5f * density
        val sliderRingOuter = sliderBaseInner + bandThicknessPx + 14f * density
        val lockedSlider = activeSlider
        if (lockedSlider != null) {
            val sliderExitInner = sliderBaseInner - 9f * density
            if (dist < sliderExitInner) {
                activeSlider = null
                // Fall through so inner ring / main pie immediately highlights under the finger
            } else {
                updateSliderFromAngle(lockedSlider, relAngleDeg)
                return
            }
        }

        // 3. Swipe THROUGH a RING or MODULE slice (crossing outward past outerR) -> open focused radial ring!
        if (hoveredSliceIndex in visibleSlicesCache.indices && dist >= outerR - 2f * density) {
            val hovered = visibleSlicesCache[hoveredSliceIndex]
            if (hovered.kind == SliceKind.RING) {
                val targetRing = config.rings.firstOrNull { it.id == hovered.ringId }
                if (targetRing != null && targetRing.items.isNotEmpty()) {
                    val centerRel = computeSliceCenterRel(hoveredSliceIndex)
                    enterFocusedRing(targetRing, hoveredSliceIndex, centerRel)
                    evaluateHitTest(px, py)
                    return
                }
            } else if (hovered.kind == SliceKind.MODULE && hovered.module != null) {
                val centerRel = computeSliceCenterRel(hoveredSliceIndex)
                enterFocusedModule(hovered.module, hoveredSliceIndex, centerRel)
                evaluateHitTest(px, py)
                return
            }
        }

        // 3b. Optional Outer Ring (buttons around the slices, a reach past them!)
        val activeOuterRing = resolveActiveOuterRing()
        if (activeOuterRing != null) {
            val (orInner, orOuter) = computeOuterRingRadii(outerR)
            val maxOrDist = if (config.settings.flickToSelect && !hasAnySlider()) Float.MAX_VALUE else orOuter + 6f * density
            if (dist >= orInner - 3f * density && dist <= maxOrDist) {
                val totalSpan = computeTotalSpanDeg()
                val startRel = -totalSpan / 2f
                val step = totalSpan / activeOuterRing.items.size
                val idx = ((relAngleDeg - startRel) / step).toInt()
                val nextIdx = if (idx in activeOuterRing.items.indices) idx else -1
                if (nextIdx != hoveredOuterRingIndex) {
                    hoveredOuterRingIndex = nextIdx
                    if (nextIdx >= 0) performTickHaptic()
                }
                hoveredSliceIndex = -1
                cancelHoldSwitch()
                return
            }
        }
        hoveredOuterRingIndex = -1

        // 4. Outer curved sliders (supports 1-band full-circle, 2-band, or 3-band layout + Tap-to-set vs relative drag!)
        val sliderMaxDist = if (config.settings.flickToSelect) Float.MAX_VALUE else sliderRingOuter + 12f * density
        if (hasAnySlider() && dist in sliderRingInner..sliderMaxDist) {
            val layouts = PieMenuGeometry.computeSliderBandLayouts(
                top = config.topSlider,
                middle = config.middleSlider,
                bottom = config.bottomSlider,
                fillLeftToRight = false
            )
            val pickedBand = PieMenuGeometry.pickSliderBand(layouts, relAngleDeg)
            val pickedSlot: SliderSlot? = when (pickedBand?.slot) {
                PieMenuGeometry.SliderBandSlot.TOP -> SliderSlot.TOP
                PieMenuGeometry.SliderBandSlot.MIDDLE -> SliderSlot.MIDDLE
                PieMenuGeometry.SliderBandSlot.BOTTOM -> SliderSlot.BOTTOM
                null -> null
            }
            if (pickedSlot != null) {
                activeSlider = pickedSlot
                hoveredSliceIndex = -1
                cancelHoldSwitch()
                sliderDragStartAngle = relAngleDeg
                sliderDragStartValue = when (pickedSlot) {
                    SliderSlot.TOP -> topSliderValue
                    SliderSlot.MIDDLE -> middleSliderValue
                    SliderSlot.BOTTOM -> bottomSliderValue
                }
                if (config.sliderTapToSet) {
                    updateSliderFromAngle(pickedSlot, relAngleDeg)
                }
                return
            }
        }

        // 5. Main pie slices (hovering a RING slice highlights it as "Apps ›" without auto-opening)
        val maxSliceDist = if (config.settings.flickToSelect && !hasAnySlider() && activeOuterRing == null) Float.MAX_VALUE else outerR + 6f * density
        if (dist > innerR * 0.88f && dist <= maxSliceDist) {
            val slices = visibleSlicesCache
            if (slices.isNotEmpty()) {
                val totalSpan = computeTotalSpanDeg()
                val startRel = -totalSpan / 2f
                val step = totalSpan / slices.size
                val idx = ((relAngleDeg - startRel) / step).toInt()
                val nextIdx = if (idx in slices.indices) idx else -1
                if (nextIdx != hoveredSliceIndex) {
                    hoveredSliceIndex = nextIdx
                    if (nextIdx >= 0) {
                        performTickHaptic()
                        scheduleHoldSwitch(nextIdx)
                    } else {
                        cancelHoldSwitch()
                    }
                }
            }
        } else {
            hoveredSliceIndex = -1
            cancelHoldSwitch()
        }
    }

    private fun updateSliderFromAngle(slot: SliderSlot, relAngleDeg: Float) {
        val targetBandSlot = when (slot) {
            SliderSlot.TOP -> PieMenuGeometry.SliderBandSlot.TOP
            SliderSlot.MIDDLE -> PieMenuGeometry.SliderBandSlot.MIDDLE
            SliderSlot.BOTTOM -> PieMenuGeometry.SliderBandSlot.BOTTOM
        }
        val band = PieMenuGeometry.computeSliderBandLayouts(
            top = config.topSlider,
            middle = config.middleSlider,
            bottom = config.bottomSlider,
            fillLeftToRight = false
        ).firstOrNull { it.slot == targetBandSlot } ?: return

        val span = band.endRel - band.startRel // negative = upward
        val fraction = if (config.sliderTapToSet) {
            ((relAngleDeg - band.startRel) / span).coerceIn(0f, 1f)
        } else {
            val delta = (relAngleDeg - sliderDragStartAngle) / span
            (sliderDragStartValue + delta).coerceIn(0f, 1f)
        }

        val kind = band.kind
        when (slot) {
            SliderSlot.TOP -> topSliderValue = fraction
            SliderSlot.MIDDLE -> middleSliderValue = fraction
            SliderSlot.BOTTOM -> bottomSliderValue = fraction
        }
        if (kind == SliderKind.BRIGHTNESS && !Settings.System.canWrite(context) && !SheveryBridge.status.value.isReady) {
            draggedUnauthorizedBrightness = true
        }
        ActionExecutor.writeSliderFraction(context, kind, fraction)

        val bucket = (fraction * 16f).toInt()
        if (bucket != lastSliderHapticBucket) {
            lastSliderHapticBucket = bucket
            performTickHaptic()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cust = config.look.currentCustomization()
        val p = openProgress.coerceIn(0f, 1f)
        val rp = if (hasFocusedOverlay) ringOpenProgress.coerceIn(0f, 1f) else 0f
        val mainVisAlpha = (1f - rp).coerceIn(0f, 1f)

        // Optional backdrop dim (0% by default)
        if (cust.dimPercent > 0) {
            val dimAlpha = ((cust.dimPercent / 100f) * 200f * p).toInt().coerceIn(0, 200)
            if (dimAlpha > 0) {
                bgPaint.color = Color.argb(dimAlpha, 12, 8, 6)
                canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
            }
        }

        val fanP = (p / 0.78f).coerceIn(0f, 1f)
        val scale = when (cust.motionStyle) {
            PieMotionStyle.SCALE -> 0.25f + 0.75f * fanP
            else -> 1f
        }
        val outerR = computeOuterRadiusPx() * scale
        val innerR = computeInnerRadiusPx(outerR)
        val baseAlphaMul = when (cust.motionStyle) {
            PieMotionStyle.FADE -> p
            PieMotionStyle.SCALE -> (fanP / 0.40f).coerceIn(0f, 1f)
            PieMotionStyle.FAN, PieMotionStyle.SWEEP -> (fanP / 0.25f).coerceIn(0f, 1f)
            else -> 1f
        }
        val mainAlphaMul = baseAlphaMul * mainVisAlpha

        val theme = config.look.activeTheme
        val isSolidMerged = theme == PieThemeId.SOLID

        val resolvedColors = PieMenuGeometry.resolvePieColors(
            style = cust.colorStyle,
            accentColor = accentColor,
            onAccentColor = onAccentColor,
            surfaceColor = surfaceColor,
            onSurfaceColor = onSurfaceColor,
            idleAlphaMul = mainAlphaMul,
            activeAlphaMul = baseAlphaMul,
            theme = theme
        )
        val sliceIdleColor = resolvedColors.idle
        val sliceActiveColor = resolvedColors.active
        slicePaint.shader = null
        hubPaint.shader = null
        sliderFillPaint.shader = null
        sliderTrackPaint.shader = null
        borderPaint.shader = null
        PieMenuGeometry.applyShadow(slicePaint, cust.shadowPercent, cust.shadowSoftnessPercent, density, baseAlphaMul)
        PieMenuGeometry.applyShadow(hubPaint, cust.shadowPercent, cust.shadowSoftnessPercent, density, mainAlphaMul)
        PieMenuGeometry.applyShadow(sliderFillPaint, cust.shadowPercent, cust.shadowSoftnessPercent, density, mainAlphaMul)
        PieMenuGeometry.applyShadow(sliderTrackPaint, cust.shadowPercent, cust.shadowSoftnessPercent, density, mainAlphaMul)

        val sliderP = ((p - 0.28f) / 0.72f).coerceIn(0f, 1f)

        // Step per-slice & sympathetic wheel spring physics before drawing so every layer bounces in sync!
        val slices = visibleSlicesCache
        val highlightedIdx = if (hasFocusedOverlay) focusedSliceIndex else hoveredSliceIndex
        val nowMs = SystemClock.uptimeMillis()
        val dt = if (lastSpringFrameMs > 0L) {
            ((nowMs - lastSpringFrameMs) / 1000f).coerceIn(0.001f, 0.032f)
        } else 0.016f
        lastSpringFrameMs = nowMs

        val countSafe = slices.size.coerceAtMost(sliceSelectPos.size)
        if (highlightedIdx != lastHighlightedIdx) {
            if (highlightedIdx >= 0 && !hasFocusedOverlay) {
                for (i in 0 until countSafe) {
                    if (i != highlightedIdx) {
                        val side = if (i < highlightedIdx) -1f else 1f
                        val dist = abs(i - highlightedIdx)
                        if (!isSolidMerged) {
                            sliceNudgeVel[i] += side * 18f
                        }
                        sliceSelectVel[i] -= 2.4f / (1f + 0.25f * (dist - 1))
                    }
                }
                wheelBounceVel += 19f
            }
            lastHighlightedIdx = highlightedIdx
        }

        var springsMoving = false
        val selStiff = 500f
        val selDamp = 19.5f
        val nudgeStiff = 460f
        val nudgeDamp = 18.5f
        for (i in 0 until countSafe) {
            val targetSel = if (i == highlightedIdx) 1f else 0f
            val targetNudge = if (!isSolidMerged && highlightedIdx >= 0 && !hasFocusedOverlay && i != highlightedIdx) {
                if (i < highlightedIdx) -2.7f else 2.7f
            } else 0f

            // Step selection spring
            val fSel = (targetSel - sliceSelectPos[i]) * selStiff - sliceSelectVel[i] * selDamp
            sliceSelectVel[i] += fSel * dt
            sliceSelectPos[i] += sliceSelectVel[i] * dt
            if (abs(targetSel - sliceSelectPos[i]) > 0.002f || abs(sliceSelectVel[i]) > 0.004f) {
                springsMoving = true
            } else {
                sliceSelectPos[i] = targetSel
                sliceSelectVel[i] = 0f
            }

            // Step neighbor bounce spring
            val fNudge = (targetNudge - sliceNudgePos[i]) * nudgeStiff - sliceNudgeVel[i] * nudgeDamp
            sliceNudgeVel[i] += fNudge * dt
            sliceNudgePos[i] += sliceNudgeVel[i] * dt
            if (abs(targetNudge - sliceNudgePos[i]) > 0.005f || abs(sliceNudgeVel[i]) > 0.01f) {
                springsMoving = true
            } else {
                sliceNudgePos[i] = targetNudge
                sliceNudgeVel[i] = 0f
            }
        }

        // Step sympathetic whole-wheel bounce spring (hub, outer ring, outer sliders)
        val fWheel = (0f - wheelBouncePos) * 440f - wheelBounceVel * 18.5f
        wheelBounceVel += fWheel * dt
        wheelBouncePos += wheelBounceVel * dt
        if (abs(wheelBouncePos) > 0.01f || abs(wheelBounceVel) > 0.02f) {
            springsMoving = true
        } else {
            wheelBouncePos = 0f
            wheelBounceVel = 0f
        }

        // Step Level-1 focused module / folder sub-ring spring physics
        val subCount = when {
            focusedModule != null -> focusedModuleNodes.size
            focusedRing != null -> focusedRing!!.items.size
            else -> 0
        }.coerceAtMost(subSelectPos.size)
        val subActiveIdx = when {
            focusedModule != null -> if (focusedLevel2Nodes.isNotEmpty()) focusedLevel2ParentIndex else hoveredModuleIndex
            focusedRing != null -> hoveredRingIndex
            else -> -1
        }
        if (subCount == 0) {
            if (lastSubHighlightedIdx != -1) {
                subSelectPos.fill(0f)
                subSelectVel.fill(0f)
                subNudgePos.fill(0f)
                subNudgeVel.fill(0f)
                lastSubHighlightedIdx = -1
            }
        } else {
            if (subActiveIdx != lastSubHighlightedIdx) {
                if (subActiveIdx >= 0) {
                    for (i in 0 until subCount) {
                        if (i != subActiveIdx) {
                            val side = if (i < subActiveIdx) -1f else 1f
                            val dist = abs(i - subActiveIdx)
                            if (!isSolidMerged) {
                                subNudgeVel[i] += side * 18f
                            }
                            subSelectVel[i] -= 2.4f / (1f + 0.25f * (dist - 1))
                        }
                    }
                }
                lastSubHighlightedIdx = subActiveIdx
            }
            for (i in 0 until subCount) {
                val targetSel = if (i == subActiveIdx) 1f else 0f
                val targetNudge = if (!isSolidMerged && subActiveIdx >= 0 && i != subActiveIdx) {
                    if (i < subActiveIdx) -2.7f else 2.7f
                } else 0f

                val fSel = (targetSel - subSelectPos[i]) * selStiff - subSelectVel[i] * selDamp
                subSelectVel[i] += fSel * dt
                subSelectPos[i] += subSelectVel[i] * dt
                if (abs(targetSel - subSelectPos[i]) > 0.002f || abs(subSelectVel[i]) > 0.004f) {
                    springsMoving = true
                } else {
                    subSelectPos[i] = targetSel
                    subSelectVel[i] = 0f
                }

                val fNudge = (targetNudge - subNudgePos[i]) * nudgeStiff - subNudgeVel[i] * nudgeDamp
                subNudgeVel[i] += fNudge * dt
                subNudgePos[i] += subNudgeVel[i] * dt
                if (abs(targetNudge - subNudgePos[i]) > 0.005f || abs(subNudgeVel[i]) > 0.01f) {
                    springsMoving = true
                } else {
                    subNudgePos[i] = targetNudge
                    subNudgeVel[i] = 0f
                }
            }
        }

        // Step Level-2 focused module ring spring physics
        val l2Count = focusedLevel2Nodes.size.coerceAtMost(l2SelectPos.size)
        val l2ActiveIdx = if (l2Count > 0) hoveredLevel2Index else -1
        if (l2Count == 0) {
            if (lastL2HighlightedIdx != -1) {
                l2SelectPos.fill(0f)
                l2SelectVel.fill(0f)
                l2NudgePos.fill(0f)
                l2NudgeVel.fill(0f)
                lastL2HighlightedIdx = -1
            }
        } else {
            if (l2ActiveIdx != lastL2HighlightedIdx) {
                if (l2ActiveIdx >= 0) {
                    for (i in 0 until l2Count) {
                        if (i != l2ActiveIdx) {
                            val side = if (i < l2ActiveIdx) -1f else 1f
                            val dist = abs(i - l2ActiveIdx)
                            if (!isSolidMerged) {
                                l2NudgeVel[i] += side * 18f
                            }
                            l2SelectVel[i] -= 2.4f / (1f + 0.25f * (dist - 1))
                        }
                    }
                }
                lastL2HighlightedIdx = l2ActiveIdx
            }
            for (i in 0 until l2Count) {
                val targetSel = if (i == l2ActiveIdx) 1f else 0f
                val targetNudge = if (!isSolidMerged && l2ActiveIdx >= 0 && i != l2ActiveIdx) {
                    if (i < l2ActiveIdx) -2.7f else 2.7f
                } else 0f

                val fSel = (targetSel - l2SelectPos[i]) * selStiff - l2SelectVel[i] * selDamp
                l2SelectVel[i] += fSel * dt
                l2SelectPos[i] += l2SelectVel[i] * dt
                if (abs(targetSel - l2SelectPos[i]) > 0.002f || abs(l2SelectVel[i]) > 0.004f) {
                    springsMoving = true
                } else {
                    l2SelectPos[i] = targetSel
                    l2SelectVel[i] = 0f
                }

                val fNudge = (targetNudge - l2NudgePos[i]) * nudgeStiff - l2NudgeVel[i] * nudgeDamp
                l2NudgeVel[i] += fNudge * dt
                l2NudgePos[i] += l2NudgeVel[i] * dt
                if (abs(targetNudge - l2NudgePos[i]) > 0.005f || abs(l2NudgeVel[i]) > 0.01f) {
                    springsMoving = true
                } else {
                    l2NudgePos[i] = targetNudge
                    l2NudgeVel[i] = 0f
                }
            }
        }
        if (springsMoving && isAttachedToWindow) {
            postInvalidateOnAnimation()
        }

        val wheelPulsePx = (if (activeSlider == null) wheelBouncePos else 0f) * density

        // 0a. Optional Outer Ring drawn behind the fan so it emerges smoothly from behind the expanded fan!
        val activeOuterRing = resolveActiveOuterRing()
        if (activeOuterRing != null && mainAlphaMul > 0.02f && sliderP > 0.01f) {
            val orAlpha = mainAlphaMul * sliderP
            val orColors = PieMenuGeometry.resolvePieColors(
                style = cust.colorStyle,
                accentColor = accentColor,
                onAccentColor = onAccentColor,
                surfaceColor = surfaceColor,
                onSurfaceColor = onSurfaceColor,
                idleAlphaMul = orAlpha,
                activeAlphaMul = orAlpha,
                theme = theme
            )
            drawOuterRing(canvas, activeOuterRing, outerR + wheelPulsePx * 1.15f, orColors, orAlpha, sliderP, cust, isSolidMerged)
        }

        // 0b. Outer curved sliders drawn BEHIND the fan so they animate in sync with the chosen motion style!
        val effSliderP = if (cust.motionStyle == PieMotionStyle.FADE || cust.motionStyle == PieMotionStyle.SCALE) p else sliderP
        if (hasAnySlider() && mainAlphaMul > 0.02f && effSliderP > 0.01f) {
            drawOuterSliders(canvas, outerR + wheelPulsePx * 0.9f, mainAlphaMul, effSliderP, cust, theme)
        }

        // 1. Draw main pie slices with symmetric open/close motion choreography!
        if (slices.isNotEmpty()) {
            val fullSpan = computeTotalSpanDeg()
            val fanFrac = when (cust.motionStyle) {
                PieMotionStyle.FAN -> 0.12f + 0.88f * fanP
                PieMotionStyle.SWEEP -> 0.08f + 0.92f * fanP
                else -> 1f
            }
            val totalSpan = fullSpan * fanFrac
            val gapDeg = PieMenuGeometry.computeSliceGapDeg(isSolidMerged, cust.sliceGapDp)
            val sliceSweep = ((totalSpan / slices.size) - gapDeg).coerceAtLeast(6f)
            val startRel = if (cust.motionStyle == PieMotionStyle.SWEEP) -fullSpan / 2f else -totalSpan / 2f
            val cornerR = cust.cornerRadiusDp * density * (0.4f + 0.6f * fanP)
            val iconSizePx = cust.iconSizeDp * density * computePieIconScale()

            // For Solid theme: draw one merged, seamless half-ring base behind all slices
            if (isSolidMerged && mainAlphaMul > 0.02f && fanP > 0.02f) {
                val baseInner = if (cust.motionStyle == PieMotionStyle.FAN) innerR * (0.45f + 0.55f * fanP) else innerR
                val baseGrow = if (cust.motionStyle == PieMotionStyle.FAN) 0.35f + 0.65f * fanP else 1f
                val baseOuter = baseInner + (outerR - innerR) * baseGrow
                val solidPath = buildRoundedAnnularSector(
                    cx = anchorX,
                    cy = anchorY,
                    innerR = baseInner,
                    outerR = baseOuter,
                    startAngleDeg = relToCanvasAngle(startRel, totalSpan),
                    sweepAngleDeg = totalSpan,
                    cornerRadius = cornerR * 1.7f
                )
                slicePaint.color = sliceIdleColor
                canvas.drawPath(solidPath, slicePaint)
                if (cust.bevelEnabled) {
                    borderPaint.color = Color.argb((65 * mainAlphaMul).toInt().coerceIn(0, 255), 255, 255, 255)
                    borderPaint.strokeWidth = 1.15f * density
                    canvas.drawPath(solidPath, borderPaint)
                }
            }

            val drawOrder = slices.indices.sortedBy {
                when {
                    it == highlightedIdx -> 2
                    slices[it].id in activeSliceIds -> 1
                    else -> 0
                }
            }
            val midIndex = (slices.size - 1) / 2f

            val inPlaceFocused = config.settings.inPlaceSubRings && hasFocusedOverlay
            drawOrder.forEach { index ->
                val slice = slices[index]
                val isHighlighted = index == highlightedIdx
                val isOn = slice.id in activeSliceIds
                if ((!isHighlighted || inPlaceFocused) && mainAlphaMul <= 0.02f) return@forEach

                // Per-slice staggered animation progress for Ripple, Cascade, Flip, Gather
                val sliceP = when (cust.motionStyle) {
                    PieMotionStyle.RIPPLE -> {
                        val distFromMid = abs(index - midIndex) / midIndex.coerceAtLeast(1f)
                        ((fanP - distFromMid * 0.32f) / 0.68f).coerceIn(0f, 1f)
                    }
                    PieMotionStyle.CASCADE -> {
                        val order = index.toFloat() / (slices.size - 1).coerceAtLeast(1)
                        ((fanP - order * 0.38f) / 0.62f).coerceIn(0f, 1f)
                    }
                    PieMotionStyle.FLIP -> {
                        val order = index.toFloat() / (slices.size - 1).coerceAtLeast(1)
                        ((fanP - order * 0.24f) / 0.76f).coerceIn(0f, 1f)
                    }
                    else -> fanP
                }
                if (sliceP <= 0.01f) return@forEach

                val baseSliceAlpha = when (cust.motionStyle) {
                    PieMotionStyle.RIPPLE, PieMotionStyle.CASCADE, PieMotionStyle.GATHER -> sliceP
                    PieMotionStyle.FLIP -> (sliceP / 0.35f).coerceIn(0f, 1f)
                    else -> 1f
                }
                val sliceAlphaMul = if (inPlaceFocused && isHighlighted) baseSliceAlpha * (1f - rp) else baseSliceAlpha

                val selSpring = if (index < sliceSelectPos.size) sliceSelectPos[index] else if (isHighlighted) 1f else 0f
                val nudgeSpring = if (index < sliceNudgePos.size) sliceNudgePos[index] else 0f
                val baseRelStart = startRel + index * (sliceSweep + gapDeg) + gapDeg / 2f
                val relCenter = baseRelStart + sliceSweep / 2f + nudgeSpring
                val expandAng = when {
                    isHighlighted && hasFocusedOverlay -> 1.9f * selSpring + 5.5f * rp
                    else -> 1.9f * selSpring.coerceAtLeast(-0.15f)
                }
                val flipScale = if (cust.motionStyle == PieMotionStyle.FLIP) (0.05f + 0.95f * sliceP) else 1f
                val effSweep = (sliceSweep + expandAng * 2f) * flipScale
                val relStart = relCenter - effSweep / 2f
                val canvasStart = relToCanvasAngle(relStart, effSweep)

                val gatherOffset = if (cust.motionStyle == PieMotionStyle.GATHER) (1f - sliceP) * 34f * density else 0f
                val radialGrow = when (cust.motionStyle) {
                    PieMotionStyle.FAN -> 0.35f + 0.65f * sliceP
                    PieMotionStyle.RIPPLE, PieMotionStyle.CASCADE -> 0.18f + 0.82f * sliceP
                    else -> 1f
                }

                val activeInwardPull = 2.5f * density * selSpring
                val neighborRecoil = if (!isHighlighted) (abs(nudgeSpring) / 2.7f).coerceIn(0f, 1.4f) * 1.8f * density else 0f
                val baseInner = when {
                    isHighlighted && hasFocusedOverlay -> (innerR - 4f * density * rp) + gatherOffset
                    cust.motionStyle == PieMotionStyle.FAN -> innerR * (0.45f + 0.55f * sliceP)
                    else -> innerR + gatherOffset
                }
                val effInnerR = (baseInner - activeInwardPull).coerceAtLeast(16f * density)
                val highlightOutward = when {
                    isHighlighted && hasFocusedOverlay -> 11.5f * density * selSpring + 5f * density * rp
                    else -> 11.5f * density * selSpring - neighborRecoil
                }
                val effOuterR = effInnerR + ((outerR + highlightOutward) - baseInner) * radialGrow

                if (!isSolidMerged || isHighlighted || isOn) {
                    val edgeCornerR = cornerR * 2.0f
                    val isEdgeAtStart = (isRightEdge && index == slices.lastIndex) || (!isRightEdge && index == 0)
                    val isEdgeAtEnd = (isRightEdge && index == 0) || (!isRightEdge && index == slices.lastIndex)
                    val path = buildRoundedAnnularSector(
                        cx = anchorX,
                        cy = anchorY,
                        innerR = effInnerR,
                        outerR = effOuterR,
                        startAngleDeg = canvasStart,
                        sweepAngleDeg = effSweep,
                        cornerRadius = cornerR,
                        startEdgeCornerRadius = if (isEdgeAtStart) edgeCornerR else cornerR,
                        endEdgeCornerRadius = if (isEdgeAtEnd) edgeCornerR else cornerR
                    )

                    val baseSliceColor = when {
                        isHighlighted -> sliceActiveColor
                        isOn -> resolvedColors.toggled
                        else -> sliceIdleColor
                    }
                    slicePaint.color = if (sliceAlphaMul < 0.995f) {
                        Color.argb(
                            (Color.alpha(baseSliceColor) * sliceAlphaMul).toInt().coerceIn(0, 255),
                            Color.red(baseSliceColor),
                            Color.green(baseSliceColor),
                            Color.blue(baseSliceColor)
                        )
                    } else baseSliceColor
                    canvas.drawPath(path, slicePaint)

                    if (cust.bevelEnabled) {
                        borderPaint.color = Color.argb((65 * (if (isHighlighted) 1f else mainAlphaMul) * sliceAlphaMul).toInt().coerceIn(0, 255), 255, 255, 255)
                        borderPaint.strokeWidth = 1.15f * density
                        canvas.drawPath(path, borderPaint)
                    }
                }

                val midR = centroidRadius(effInnerR, effOuterR, effSweep)
                val rad = Math.toRadians(relToCanvasCenterAngle(relCenter).toDouble())
                val ix = anchorX + cos(rad).toFloat() * midR
                val iy = anchorY + sin(rad).toFloat() * midR
                val rawIconTint = when {
                    isHighlighted -> resolvedColors.onActive
                    isOn -> resolvedColors.onToggled
                    else -> resolvedColors.onIdle
                }
                val iconTint = if (sliceAlphaMul < 0.995f) {
                    Color.argb(
                        (Color.alpha(rawIconTint) * sliceAlphaMul).toInt().coerceIn(0, 255),
                        Color.red(rawIconTint),
                        Color.green(rawIconTint),
                        Color.blue(rawIconTint)
                    )
                } else rawIconTint
                val ringIconKey = if (slice.kind == SliceKind.RING) {
                    config.rings.firstOrNull { it.id == slice.ringId }?.iconKey
                } else null
                val npSnap = if (slice.kind == SliceKind.MODULE &&
                    slice.module == ModuleType.NOW_PLAYING &&
                    config.nowPlaying.sliceMode == NowPlayingSliceMode.COVER
                ) {
                    if (isHighlighted && focusedModule == ModuleType.NOW_PLAYING) {
                        focusedNowPlaying ?: prefetchedNowPlaying
                    } else {
                        prefetchedNowPlaying?.takeIf { it.isPlaying }
                    }
                } else null
                val npArt = npSnap?.artwork
                if (npArt != null) {
                    val coverAlphaMul = (if (isHighlighted && focusedModule == ModuleType.NOW_PLAYING) {
                        maxOf(mainAlphaMul, rp)
                    } else {
                        mainAlphaMul
                    }) * sliceAlphaMul
                    val coverSizePx = 42f * density * (0.25f + 0.75f * sliceP).coerceIn(0.15f, 1f) * (1f + 0.14f * selSpring)
                    PieCanvasIcons.drawBitmapClippedRoundedRect(
                        canvas = canvas,
                        bitmap = npArt,
                        cx = ix,
                        cy = iy,
                        size = coverSizePx,
                        cornerRadius = (coverSizePx * 0.26f),
                        alpha = (255 * coverAlphaMul).toInt().coerceIn(0, 255)
                    )
                } else {
                    val effectiveSlice = if (isHighlighted && isHoldActionActive && slice.hold != null) {
                        slice.hold.toExecutableSlice()
                    } else slice
                    val effIconSizePx = iconSizePx * (0.25f + 0.75f * sliceP).coerceIn(0.15f, 1f) * (1f + 0.14f * selSpring)
                    val activeModeNode = if (effectiveSlice.kind == SliceKind.MODULE &&
                        effectiveSlice.module == ModuleType.MODES
                    ) prefetchedActiveMode else null
                    if (activeModeNode != null) {
                        PieCanvasIcons.drawRadialModuleIcon(context, canvas, activeModeNode, ix, iy, effIconSizePx, iconTint)
                    } else {
                        PieCanvasIcons.drawSliceIcon(context, canvas, effectiveSlice, ix, iy, effIconSizePx, iconTint, ringIconKey)
                    }
                }

                // Centered radial outward chevron on sub-ring & expandable module slices (only when not already expanded!)
                if ((slice.kind == SliceKind.RING || slice.kind == SliceKind.MODULE) && !hasFocusedOverlay) {
                    val indR = effOuterR - 11f * density
                    val canvasDeg = relToCanvasCenterAngle(relCenter)
                    val indAngle = Math.toRadians(canvasDeg.toDouble())
                    val bx = anchorX + cos(indAngle).toFloat() * indR
                    val by = anchorY + sin(indAngle).toFloat() * indR
                    val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = iconTint
                        style = Paint.Style.STROKE
                        strokeWidth = 1.9f * density
                        strokeCap = Paint.Cap.ROUND
                        strokeJoin = Paint.Join.ROUND
                        alpha = (200 * if (isHighlighted) 1f else mainAlphaMul).toInt()
                    }
                    val s = 3.6f * density
                    canvas.save()
                    canvas.translate(bx, by)
                    canvas.rotate(canvasDeg)
                    // Points outward along +X in local rotated coordinates
                    canvas.drawLine(-s * 0.6f, -s, s * 0.6f, 0f, badgePaint)
                    canvas.drawLine(s * 0.6f, 0f, -s * 0.6f, s, badgePaint)
                    canvas.restore()
                }
            }
        }

        // Resolve active tooltip text once so Center Hub (when Show label in center is on) & Tooltip Pill stay in sync
        val tooltip = resolveTooltipText()
        val npCenterCoverActive = focusedModule == ModuleType.NOW_PLAYING &&
            config.nowPlaying.coverMode == NowPlayingCoverMode.IN_CENTER &&
            focusedNowPlaying?.artwork != null &&
            rp > 0.02f
        val showLabelInHub = config.look.showLabelInCenter && !npCenterCoverActive && !tooltip.isNullOrBlank()
        val showBackInHub = config.settings.inPlaceSubRings && hasFocusedOverlay && !npCenterCoverActive && rp > 0.02f
        val backParentName = if (showBackInHub) {
            focusedRing?.name ?: focusedModule?.title ?: "Back"
        } else null

        // 2. Center Hub (shows Center of the pie by default; swaps to selected label or Back indicator when in-place sub-ring is open)
        val hubAlphaMul = if (showLabelInHub || showBackInHub) maxOf(mainAlphaMul, rp * baseAlphaMul) else mainAlphaMul
        if (hubAlphaMul > 0.02f) {
            val hubColors = if ((showLabelInHub || showBackInHub) && rp > 0.02f) {
                PieMenuGeometry.resolvePieColors(
                    style = cust.colorStyle,
                    accentColor = accentColor,
                    onAccentColor = onAccentColor,
                    surfaceColor = surfaceColor,
                    onSurfaceColor = onSurfaceColor,
                    idleAlphaMul = hubAlphaMul,
                    activeAlphaMul = hubAlphaMul,
                    theme = theme
                )
            } else resolvedColors
            drawCenterHub(
                canvas = canvas,
                hubR = (innerR - 6.5f * density + wheelPulsePx * 0.7f) * (0.4f + 0.6f * fanP),
                colors = hubColors,
                alphaMul = hubAlphaMul * fanP,
                cust = cust,
                centerLabel = if (showLabelInHub) tooltip else null,
                backParentName = backParentName
            )
        }
        if (npCenterCoverActive) {
            val art = focusedNowPlaying?.artwork
            val hubR = (innerR - 6.5f * density).coerceAtLeast(36f * density)
            if (art != null) {
                PieCanvasIcons.drawBitmapClippedCircle(
                    canvas = canvas,
                    bitmap = art,
                    cx = anchorX,
                    cy = anchorY,
                    radius = hubR,
                    alpha = (255 * rp).toInt().coerceIn(0, 255)
                )
            }
        }

        // 4a. Focused Sub-Ring App Fan (curves around the enlarged peach parent wedge, selected tile pops on top!)
        val ring = focusedRing
        if (ring != null && ring.items.isNotEmpty() && rp > 0.01f) {
            val fanColors = PieMenuGeometry.resolvePieColors(
                style = cust.colorStyle,
                accentColor = accentColor,
                onAccentColor = onAccentColor,
                surfaceColor = surfaceColor,
                onSurfaceColor = onSurfaceColor,
                idleAlphaMul = rp,
                activeAlphaMul = rp,
                theme = theme
            )
            drawFocusedSubRing(canvas, ring, outerR, fanColors, rp, cust, isSolidMerged)
        }

        // 4b. Focused Radial Module Ring (Now Playing controls + wavy seek bar, Calendar events + Level-2 Directions, Recent Apps, Current App)
        val mod = focusedModule
        if (mod != null && rp > 0.01f) {
            val fanColors = PieMenuGeometry.resolvePieColors(
                style = cust.colorStyle,
                accentColor = accentColor,
                onAccentColor = onAccentColor,
                surfaceColor = surfaceColor,
                onSurfaceColor = onSurfaceColor,
                idleAlphaMul = rp,
                activeAlphaMul = rp,
                theme = theme
            )
            drawFocusedModuleRing(canvas, focusedModuleNodes, outerR, fanColors, rp, cust, isSolidMerged)

            if (mod == ModuleType.NOW_PLAYING && config.nowPlaying.seekStyle != NowPlayingSeekStyle.OFF) {
                drawNowPlayingSeekBar(canvas, outerR, fanColors, rp, cust)
            }
            if (focusedLevel2Nodes.isNotEmpty() && level2OpenProgress > 0.01f) {
                val l2Colors = PieMenuGeometry.resolvePieColors(
                    style = cust.colorStyle,
                    accentColor = accentColor,
                    onAccentColor = onAccentColor,
                    surfaceColor = surfaceColor,
                    onSurfaceColor = onSurfaceColor,
                    idleAlphaMul = level2OpenProgress,
                    activeAlphaMul = level2OpenProgress,
                    theme = theme
                )
                drawFocusedLevel2Ring(canvas, focusedLevel2Nodes, outerR, l2Colors, level2OpenProgress, cust, isSolidMerged)
            }
        }

        // 5. Floating White Tooltip Pill (hidden when label is displayed inside the center hub)
        if (!tooltip.isNullOrBlank() && !showLabelInHub) {
            drawTooltipPill(canvas, tooltip, outerR, baseAlphaMul)
        }
    }

    private fun drawFocusedModuleRing(
        canvas: Canvas,
        nodes: List<ModuleDataProvider.RadialModuleNode>,
        mainOuterR: Float,
        colors: PieMenuGeometry.PieResolvedColors,
        rp: Float,
        cust: ThemeCustomization,
        isSolidMerged: Boolean
    ) {
        if (nodes.isEmpty()) return
        val inPlace = config.settings.inPlaceSubRings
        val animInnerR: Float
        val animOuterR: Float
        if (inPlace) {
            val mainInnerR = computeInnerRadiusPx(mainOuterR)
            animInnerR = mainInnerR + (1f - rp) * 12f * density
            animOuterR = mainOuterR - (1f - rp) * 10f * density
        } else {
            val baseInnerR = mainOuterR + 23f * density
            val tileDepth = 60f * density
            animInnerR = baseInnerR - (1f - rp) * 16f * density
            animOuterR = animInnerR + tileDepth * (0.75f + 0.25f * rp)
        }

        val (startRel, perTile, gapDeg) = computeNodeFanLayout(nodes.size, focusedSliceCenterRel, isLevel2 = false)
        val cornerR = (cust.cornerRadiusDp.coerceAtMost(24) * density).coerceAtLeast(4f * density)
        val edgeCornerR = cornerR * 1.45f
        val totalFanSpan = nodes.size * perTile + (nodes.size - 1) * gapDeg

        PieMenuGeometry.applyShadow(slicePaint, cust.shadowPercent, cust.shadowSoftnessPercent, density, rp)

        if (isSolidMerged) {
            val solidPath = buildRoundedAnnularSector(
                cx = anchorX,
                cy = anchorY,
                innerR = animInnerR,
                outerR = animOuterR,
                startAngleDeg = relToCanvasAngle(startRel, totalFanSpan),
                sweepAngleDeg = totalFanSpan,
                cornerRadius = (cornerR * 1.45f).coerceAtLeast(8f * density)
            )
            slicePaint.color = colors.idle
            canvas.drawPath(solidPath, slicePaint)
            if (cust.bevelEnabled) {
                borderPaint.color = Color.argb((65 * rp).toInt().coerceIn(0, 255), 255, 255, 255)
                borderPaint.strokeWidth = 1.15f * density
                canvas.drawPath(solidPath, borderPaint)
            }
        }

        val activeIdx = if (focusedLevel2Nodes.isNotEmpty()) focusedLevel2ParentIndex else hoveredModuleIndex
        val drawOrder = nodes.indices.sortedBy {
            when {
                it == activeIdx -> 2
                nodes[it].isActive -> 1
                else -> 0
            }
        }
        drawOrder.forEach { idx ->
            val node = nodes[idx]
            val isHovered = idx == activeIdx
            val isOn = node.isActive
            val selSpring = if (idx < subSelectPos.size) subSelectPos[idx] else if (isHovered) 1f else 0f
            val nudgeSpring = if (!isSolidMerged && idx < subNudgePos.size) subNudgePos[idx] else 0f
            val baseRelStart = startRel + idx * (perTile + gapDeg)
            val relCenter = baseRelStart + perTile / 2f + nudgeSpring

            val expandAng = 1.9f * selSpring.coerceAtLeast(-0.15f)
            val sweep = perTile + expandAng * 2f
            val relStart = relCenter - sweep / 2f
            val canvasStart = relToCanvasAngle(relStart, sweep)

            val neighborRecoil = if (!isSolidMerged && !isHovered) {
                (abs(nudgeSpring) / 2.7f).coerceIn(0f, 1.4f) * 1.8f * density
            } else 0f
            val effInner = animInnerR - 2.0f * density * selSpring
            val effOuter = animOuterR + 10.5f * density * selSpring - neighborRecoil

            if (!isSolidMerged || isHovered || isOn) {
                val isEdgeAtStart = (isRightEdge && idx == nodes.lastIndex) || (!isRightEdge && idx == 0)
                val isEdgeAtEnd = (isRightEdge && idx == 0) || (!isRightEdge && idx == nodes.lastIndex)
                val path = buildRoundedAnnularSector(
                    cx = anchorX,
                    cy = anchorY,
                    innerR = effInner,
                    outerR = effOuter,
                    startAngleDeg = canvasStart,
                    sweepAngleDeg = sweep,
                    cornerRadius = cornerR,
                    startEdgeCornerRadius = if (isEdgeAtStart) edgeCornerR else cornerR,
                    endEdgeCornerRadius = if (isEdgeAtEnd) edgeCornerR else cornerR
                )

                slicePaint.color = when {
                    isHovered -> colors.active
                    isOn -> colors.toggled
                    else -> colors.idle
                }
                canvas.drawPath(path, slicePaint)
                if (cust.bevelEnabled) {
                    borderPaint.color = Color.argb((65 * rp).toInt().coerceIn(0, 255), 255, 255, 255)
                    borderPaint.strokeWidth = 1.15f * density
                    canvas.drawPath(path, borderPaint)
                }
            }

            val midR = centroidRadius(effInner, effOuter, sweep)
            val rad = Math.toRadians(relToCanvasCenterAngle(relCenter).toDouble())
            val ix = anchorX + cos(rad).toFloat() * midR
            val iy = anchorY + sin(rad).toFloat() * midR
            val tint = when {
                isHovered -> colors.onActive
                isOn -> colors.onToggled
                else -> colors.onIdle
            }
            val iconSize = cust.iconSizeDp * density * computePieIconScale() * (0.94f + 0.16f * selSpring.coerceAtLeast(-0.1f))
            PieCanvasIcons.drawRadialModuleIcon(context, canvas, node, ix, iy, iconSize, tint)

            // Draw crisp centered radial outward chevron on tiles that expand into a Level-2 ring (e.g. Calendar event with Directions!)
            if (node.subNodes.isNotEmpty()) {
                val chevR = effOuter - 9f * density
                val canvasDeg = relToCanvasCenterAngle(relCenter)
                val cx = anchorX + cos(rad).toFloat() * chevR
                val cy = anchorY + sin(rad).toFloat() * chevR
                val chevPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = tint
                    style = Paint.Style.STROKE
                    strokeWidth = 1.8f * density
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                    alpha = (210 * rp).toInt().coerceIn(0, 255)
                }
                val s = 3.2f * density
                canvas.save()
                canvas.translate(cx, cy)
                canvas.rotate(canvasDeg)
                canvas.drawLine(-s * 0.6f, -s, s * 0.6f, 0f, chevPaint)
                canvas.drawLine(s * 0.6f, 0f, -s * 0.6f, s, chevPaint)
                canvas.restore()
            }
        }
    }

    private fun drawFocusedLevel2Ring(
        canvas: Canvas,
        nodes: List<ModuleDataProvider.RadialModuleNode>,
        mainOuterR: Float,
        colors: PieMenuGeometry.PieResolvedColors,
        l2p: Float,
        cust: ThemeCustomization,
        isSolidMerged: Boolean
    ) {
        if (nodes.isEmpty()) return
        val baseInnerR = if (config.settings.inPlaceSubRings) mainOuterR + 8f * density else mainOuterR + 97f * density
        val tileDepth = 56f * density
        val animInnerR = baseInnerR - (1f - l2p) * 14f * density
        val animOuterR = animInnerR + tileDepth * (0.75f + 0.25f * l2p)

        val (startRel, perTile, gapDeg) = computeNodeFanLayout(nodes.size, focusedLevel2ParentCenterRel, isLevel2 = true)
        val cornerR = (cust.cornerRadiusDp.coerceAtMost(24) * density).coerceAtLeast(4f * density)
        val edgeCornerR = cornerR * 1.45f
        val totalFanSpan = nodes.size * perTile + (nodes.size - 1) * gapDeg

        PieMenuGeometry.applyShadow(slicePaint, cust.shadowPercent, cust.shadowSoftnessPercent, density, l2p)

        if (isSolidMerged) {
            val solidPath = buildRoundedAnnularSector(
                cx = anchorX,
                cy = anchorY,
                innerR = animInnerR,
                outerR = animOuterR,
                startAngleDeg = relToCanvasAngle(startRel, totalFanSpan),
                sweepAngleDeg = totalFanSpan,
                cornerRadius = (cornerR * 1.45f).coerceAtLeast(8f * density)
            )
            slicePaint.color = colors.idle
            canvas.drawPath(solidPath, slicePaint)
            if (cust.bevelEnabled) {
                borderPaint.color = Color.argb((65 * l2p).toInt().coerceIn(0, 255), 255, 255, 255)
                borderPaint.strokeWidth = 1.15f * density
                canvas.drawPath(solidPath, borderPaint)
            }
        }

        val drawOrder = nodes.indices.sortedBy {
            when {
                it == hoveredLevel2Index -> 2
                nodes[it].isActive -> 1
                else -> 0
            }
        }
        drawOrder.forEach { idx ->
            val node = nodes[idx]
            val isHovered = idx == hoveredLevel2Index
            val isOn = node.isActive
            val selSpring = if (idx < l2SelectPos.size) l2SelectPos[idx] else if (isHovered) 1f else 0f
            val nudgeSpring = if (!isSolidMerged && idx < l2NudgePos.size) l2NudgePos[idx] else 0f
            val baseRelStart = startRel + idx * (perTile + gapDeg)
            val relCenter = baseRelStart + perTile / 2f + nudgeSpring

            val expandAng = 1.9f * selSpring.coerceAtLeast(-0.15f)
            val sweep = perTile + expandAng * 2f
            val relStart = relCenter - sweep / 2f
            val canvasStart = relToCanvasAngle(relStart, sweep)

            val neighborRecoil = if (!isSolidMerged && !isHovered) {
                (abs(nudgeSpring) / 2.7f).coerceIn(0f, 1.4f) * 1.6f * density
            } else 0f
            val effInner = animInnerR - 2.0f * density * selSpring
            val effOuter = animOuterR + 9.5f * density * selSpring - neighborRecoil

            if (!isSolidMerged || isHovered || isOn) {
                val isEdgeAtStart = (isRightEdge && idx == nodes.lastIndex) || (!isRightEdge && idx == 0)
                val isEdgeAtEnd = (isRightEdge && idx == 0) || (!isRightEdge && idx == nodes.lastIndex)
                val path = buildRoundedAnnularSector(
                    cx = anchorX,
                    cy = anchorY,
                    innerR = effInner,
                    outerR = effOuter,
                    startAngleDeg = canvasStart,
                    sweepAngleDeg = sweep,
                    cornerRadius = cornerR,
                    startEdgeCornerRadius = if (isEdgeAtStart) edgeCornerR else cornerR,
                    endEdgeCornerRadius = if (isEdgeAtEnd) edgeCornerR else cornerR
                )

                slicePaint.color = when {
                    isHovered -> colors.active
                    isOn -> colors.toggled
                    else -> colors.idle
                }
                canvas.drawPath(path, slicePaint)
                if (cust.bevelEnabled) {
                    borderPaint.color = Color.argb((65 * l2p).toInt().coerceIn(0, 255), 255, 255, 255)
                    borderPaint.strokeWidth = 1.15f * density
                    canvas.drawPath(path, borderPaint)
                }
            }

            val midR = centroidRadius(effInner, effOuter, sweep)
            val rad = Math.toRadians(relToCanvasCenterAngle(relCenter).toDouble())
            val ix = anchorX + cos(rad).toFloat() * midR
            val iy = anchorY + sin(rad).toFloat() * midR
            val tint = when {
                isHovered -> colors.onActive
                isOn -> colors.onToggled
                else -> colors.onIdle
            }
            val iconSize = cust.iconSizeDp * density * computePieIconScale() * (0.88f + 0.16f * selSpring.coerceAtLeast(-0.1f))
            PieCanvasIcons.drawRadialModuleIcon(context, canvas, node, ix, iy, iconSize, tint)
        }
    }

    private fun drawNowPlayingSeekBar(
        canvas: Canvas,
        mainOuterR: Float,
        colors: PieMenuGeometry.PieResolvedColors,
        rp: Float,
        cust: ThemeCustomization
    ) {
        val inPlace = config.settings.inPlaceSubRings
        val seekInnerR = if (inPlace) {
            mainOuterR + 10f * density - (1f - rp) * 10f * density
        } else {
            mainOuterR + 95f * density - (1f - rp) * 12f * density
        }
        val seekOuterR = seekInnerR + 36f * density
        val midR = (seekInnerR + seekOuterR) * 0.5f
        val seekCenter = if (inPlace) 0f else focusedSliceCenterRel.coerceIn(-40f, 40f)
        val halfSpan = 42f
        val startRel = seekCenter - halfSpan
        val sweep = halfSpan * 2f
        val canvasStart = relToCanvasAngle(startRel, sweep)

        // Pill-capped outer seek track
        val trackPath = buildSliderSegmentPath(
            cx = anchorX,
            cy = anchorY,
            innerR = seekInnerR,
            outerR = seekOuterR,
            fromDeg = canvasStart,
            toDeg = canvasStart + sweep,
            pillAtFrom = true,
            pillAtTo = true
        )
        PieMenuGeometry.applyShadow(sliderTrackPaint, cust.shadowPercent, cust.shadowSoftnessPercent, density, rp)
        sliderTrackPaint.color = colors.idle
        canvas.drawPath(trackPath, sliderTrackPaint)
        if (cust.bevelEnabled) {
            borderPaint.color = Color.argb((65 * rp).toInt().coerceIn(0, 255), 255, 255, 255)
            borderPaint.strokeWidth = 1.15f * density
            canvas.drawPath(trackPath, borderPaint)
        }

        val snap = focusedNowPlaying
        val isPlaying = snap?.isPlaying == true
        if (!isSeekingNowPlaying && snap != null && isPlaying && snap.durationMs > 0L) {
            nowPlayingSeekFraction = snap.liveProgressFraction()
        }

        // Track inner rail + wavy or straight progress arc from bottom (+halfSpan) to current fraction
        val trackMarginDeg = 10f
        val fracStartRel = seekCenter + halfSpan - trackMarginDeg // bottom = 0%
        val fracEndRel = seekCenter - halfSpan + trackMarginDeg   // top = 100%
        val curRel = fracStartRel + (fracEndRel - fracStartRel) * nowPlayingSeekFraction

        // Unfilled subtle rail
        val railPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.onIdle
            alpha = (75 * rp).toInt().coerceIn(0, 255)
            style = Paint.Style.STROKE
            strokeWidth = 3.2f * density
            strokeCap = Paint.Cap.ROUND
        }
        val railPath = Path()
        val steps = 36
        for (i in 0..steps) {
            val t = i.toFloat() / steps
            val rel = fracStartRel + (fracEndRel - fracStartRel) * t
            val rad = Math.toRadians(relToCanvasCenterAngle(rel).toDouble())
            val px = anchorX + cos(rad).toFloat() * midR
            val py = anchorY + sin(rad).toFloat() * midR
            if (i == 0) railPath.moveTo(px, py) else railPath.lineTo(px, py)
        }
        canvas.drawPath(railPath, railPaint)

        // Filled progress arc (Animated wavy sine wave or Straight, matching Sensu's Now Playing!)
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.active
            style = Paint.Style.STROKE
            strokeWidth = 3.8f * density
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val isWavy = config.nowPlaying.seekStyle == NowPlayingSeekStyle.WAVY
        val wavePhase = if (isPlaying) (SystemClock.uptimeMillis() / 1000.0) * 5.0 else 0.0
        val fillSteps = (48 * nowPlayingSeekFraction).toInt().coerceAtLeast(2)
        val fillPath = Path()
        for (i in 0..fillSteps) {
            val t = i.toFloat() / fillSteps
            val rel = fracStartRel + (curRel - fracStartRel) * t
            val waveOffset = if (isWavy) {
                val env = sin(t * Math.PI).toFloat()
                val amp = if (isPlaying) 4.2f * density else 1.5f * density
                sin(t * nowPlayingSeekFraction * 24.0 - wavePhase).toFloat() * amp * env
            } else 0f
            val r = midR + waveOffset
            val rad = Math.toRadians(relToCanvasCenterAngle(rel).toDouble())
            val px = anchorX + cos(rad).toFloat() * r
            val py = anchorY + sin(rad).toFloat() * r
            if (i == 0) fillPath.moveTo(px, py) else fillPath.lineTo(px, py)
        }
        canvas.drawPath(fillPath, fillPaint)

        // Crisp radial thumb tick at current seek position
        val curRad = Math.toRadians(relToCanvasCenterAngle(curRel).toDouble())
        val tickHalf = (if (isSeekingNowPlaying) 13f else 10f) * density
        thumbPaint.color = colors.active
        thumbPaint.strokeWidth = 3.6f * density
        canvas.drawLine(
            anchorX + cos(curRad).toFloat() * (midR - tickHalf),
            anchorY + sin(curRad).toFloat() * (midR - tickHalf),
            anchorX + cos(curRad).toFloat() * (midR + tickHalf),
            anchorY + sin(curRad).toFloat() * (midR + tickHalf),
            thumbPaint
        )

        // Bottom elapsed time & top duration labels (updating live while playing or scrubbing!)
        if (snap != null && snap.durationMs > 0L) {
            val posMs = if (isSeekingNowPlaying) {
                (snap.durationMs * nowPlayingSeekFraction).toLong()
            } else {
                snap.livePositionMs()
            }
            val posTxt = ModuleDataProvider.formatDurationMs(posMs)
            val durTxt = ModuleDataProvider.formatDurationMs(snap.durationMs)
            textPaint.color = colors.onIdle
            textPaint.alpha = (210 * rp).toInt().coerceIn(0, 255)
            textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            textPaint.textSize = 10f * density

            val topRad = Math.toRadians(relToCanvasCenterAngle(seekCenter - halfSpan + 3.5f).toDouble())
            canvas.drawText(
                durTxt,
                anchorX + cos(topRad).toFloat() * midR,
                anchorY + sin(topRad).toFloat() * midR + 3.5f * density,
                textPaint
            )
            val botRad = Math.toRadians(relToCanvasCenterAngle(seekCenter + halfSpan - 3.5f).toDouble())
            canvas.drawText(
                posTxt,
                anchorX + cos(botRad).toFloat() * midR,
                anchorY + sin(botRad).toFloat() * midR + 3.5f * density,
                textPaint
            )
        }

        // Keep wave animation ticking at 60-120Hz ONLY for WAVY style; use a 500ms timer for STRAIGHT timestamps
        if (isPlaying && rp > 0.02f && isAttachedToWindow) {
            if (config.nowPlaying.seekStyle == NowPlayingSeekStyle.WAVY) {
                postInvalidateOnAnimation()
            } else if (!straightSeekTickPending) {
                straightSeekTickPending = true
                postDelayed(straightSeekTickRunnable, 500L)
            }
        }
    }

    private fun drawFocusedSubRing(
        canvas: Canvas,
        ring: CustomRing,
        mainOuterR: Float,
        colors: PieMenuGeometry.PieResolvedColors,
        rp: Float,
        cust: ThemeCustomization,
        isSolidMerged: Boolean
    ) {
        val animInnerR: Float
        val animOuterR: Float
        if (config.settings.inPlaceSubRings) {
            val mainInnerR = computeInnerRadiusPx(mainOuterR)
            animInnerR = mainInnerR + (1f - rp) * 12f * density
            animOuterR = mainOuterR - (1f - rp) * 10f * density
        } else {
            val baseInnerR = mainOuterR + 23f * density
            val tileDepth = 60f * density
            animInnerR = baseInnerR - (1f - rp) * 16f * density
            animOuterR = animInnerR + tileDepth * (0.75f + 0.25f * rp)
        }

        val (startRel, perTile, gapDeg) = computeFanLayout(ring)
        val cornerR = (cust.cornerRadiusDp.coerceAtMost(24) * density).coerceAtLeast(4f * density)
        val edgeCornerR = cornerR * 1.45f
        val totalFanSpan = ring.items.size * perTile + (ring.items.size - 1) * gapDeg

        PieMenuGeometry.applyShadow(slicePaint, cust.shadowPercent, cust.shadowSoftnessPercent, density, rp)

        if (isSolidMerged) {
            val solidPath = buildRoundedAnnularSector(
                cx = anchorX,
                cy = anchorY,
                innerR = animInnerR,
                outerR = animOuterR,
                startAngleDeg = relToCanvasAngle(startRel, totalFanSpan),
                sweepAngleDeg = totalFanSpan,
                cornerRadius = (cornerR * 1.45f).coerceAtLeast(8f * density)
            )
            slicePaint.color = colors.idle
            canvas.drawPath(solidPath, slicePaint)
            if (cust.bevelEnabled) {
                borderPaint.color = Color.argb((65 * rp).toInt().coerceIn(0, 255), 255, 255, 255)
                borderPaint.strokeWidth = 1.15f * density
                canvas.drawPath(solidPath, borderPaint)
            }
        }

        // Draw non-hovered tiles first, then active/on tiles, then hovered tile EXPANDED on top
        val drawOrder = ring.items.indices.sortedBy {
            when {
                it == hoveredRingIndex -> 2
                ring.items[it].id in activeSliceIds -> 1
                else -> 0
            }
        }
        drawOrder.forEach { idx ->
            val item = ring.items[idx]
            val isHovered = idx == hoveredRingIndex
            val isOn = item.id in activeSliceIds
            val selSpring = if (idx < subSelectPos.size) subSelectPos[idx] else if (isHovered) 1f else 0f
            val nudgeSpring = if (!isSolidMerged && idx < subNudgePos.size) subNudgePos[idx] else 0f
            val baseRelStart = startRel + idx * (perTile + gapDeg)
            val relCenter = baseRelStart + perTile / 2f + nudgeSpring

            val expandAng = 1.9f * selSpring.coerceAtLeast(-0.15f)
            val sweep = perTile + expandAng * 2f
            val relStart = relCenter - sweep / 2f
            val canvasStart = relToCanvasAngle(relStart, sweep)

            val neighborRecoil = if (!isSolidMerged && !isHovered) {
                (abs(nudgeSpring) / 2.7f).coerceIn(0f, 1.4f) * 1.8f * density
            } else 0f
            val effInner = animInnerR - 2.0f * density * selSpring
            val effOuter = animOuterR + 10.5f * density * selSpring - neighborRecoil

            if (!isSolidMerged || isHovered || isOn) {
                val isEdgeAtStart = (isRightEdge && idx == ring.items.lastIndex) || (!isRightEdge && idx == 0)
                val isEdgeAtEnd = (isRightEdge && idx == 0) || (!isRightEdge && idx == ring.items.lastIndex)
                val path = buildRoundedAnnularSector(
                    cx = anchorX,
                    cy = anchorY,
                    innerR = effInner,
                    outerR = effOuter,
                    startAngleDeg = canvasStart,
                    sweepAngleDeg = sweep,
                    cornerRadius = cornerR,
                    startEdgeCornerRadius = if (isEdgeAtStart) edgeCornerR else cornerR,
                    endEdgeCornerRadius = if (isEdgeAtEnd) edgeCornerR else cornerR
                )

                slicePaint.color = when {
                    isHovered -> colors.active
                    isOn -> colors.toggled
                    else -> colors.idle
                }
                canvas.drawPath(path, slicePaint)
                if (cust.bevelEnabled) {
                    borderPaint.color = Color.argb((65 * rp).toInt().coerceIn(0, 255), 255, 255, 255)
                    borderPaint.strokeWidth = 1.15f * density
                    canvas.drawPath(path, borderPaint)
                }
            }

            val midR = centroidRadius(effInner, effOuter, sweep)
            val rad = Math.toRadians(relToCanvasCenterAngle(relCenter).toDouble())
            val ix = anchorX + cos(rad).toFloat() * midR
            val iy = anchorY + sin(rad).toFloat() * midR
            val tint = when {
                isHovered -> colors.onActive
                isOn -> colors.onToggled
                else -> colors.onIdle
            }
            val iconSize = cust.iconSizeDp * density * computePieIconScale() * (1.0f + 0.16f * selSpring.coerceAtLeast(-0.1f))
            PieCanvasIcons.drawSliceIcon(context, canvas, item, ix, iy, iconSize, tint)
        }
    }

    private fun drawOuterRing(
        canvas: Canvas,
        ring: CustomRing,
        mainOuterR: Float,
        colors: PieMenuGeometry.PieResolvedColors,
        alphaMul: Float,
        emergeProgress: Float,
        cust: ThemeCustomization,
        isSolidMerged: Boolean
    ) {
        val (targetInnerR, targetOuterR) = computeOuterRingRadii(mainOuterR)
        val depth = targetOuterR - targetInnerR
        val hiddenInnerR = (mainOuterR - depth * 0.85f).coerceAtLeast(10f * density)
        val curInnerR = hiddenInnerR + (targetInnerR - hiddenInnerR) * emergeProgress
        val curOuterR = curInnerR + depth * (0.7f + 0.3f * emergeProgress)

        val totalSpan = computeTotalSpanDeg()
        val gapDeg = if (isSolidMerged) 0f else PieMenuGeometry.computeSliceGapDeg(false, cust.sliceGapDp).coerceAtMost(4.5f)
        val perSweep = ((totalSpan / ring.items.size) - gapDeg).coerceAtLeast(8f)
        val startRel = -totalSpan / 2f
        val cornerR = (cust.cornerRadiusDp.coerceAtMost(24) * density).coerceAtLeast(4f * density)
        val edgeCornerR = cornerR * 1.45f
        val iconSize = (cust.iconSizeDp * 0.86f * density * computePieIconScale()) * (0.4f + 0.6f * emergeProgress)

        PieMenuGeometry.applyShadow(slicePaint, cust.shadowPercent, cust.shadowSoftnessPercent, density, alphaMul)

        if (isSolidMerged) {
            val solidPath = buildRoundedAnnularSector(
                cx = anchorX,
                cy = anchorY,
                innerR = curInnerR,
                outerR = curOuterR,
                startAngleDeg = relToCanvasAngle(startRel, totalSpan),
                sweepAngleDeg = totalSpan,
                cornerRadius = (cornerR * 1.45f).coerceAtLeast(8f * density)
            )
            slicePaint.color = colors.idle
            canvas.drawPath(solidPath, slicePaint)
            if (cust.bevelEnabled) {
                borderPaint.color = Color.argb((65 * alphaMul).toInt().coerceIn(0, 255), 255, 255, 255)
                borderPaint.strokeWidth = 1.15f * density
                canvas.drawPath(solidPath, borderPaint)
            }
        }

        val drawOrder = ring.items.indices.sortedBy {
            when {
                it == hoveredOuterRingIndex -> 2
                ring.items[it].id in activeSliceIds -> 1
                else -> 0
            }
        }
        drawOrder.forEach { idx ->
            val item = ring.items[idx]
            val isHovered = idx == hoveredOuterRingIndex
            val isOn = item.id in activeSliceIds
            val relStart = startRel + idx * (perSweep + gapDeg) + gapDeg / 2f
            val relCenter = relStart + perSweep / 2f
            val expandAng = if (isHovered) 1.5f else 0f
            val effSweep = perSweep + expandAng * 2f
            val effStart = relStart - expandAng
            val effInner = if (isHovered) curInnerR - 2f * density else curInnerR
            val effOuter = if (isHovered) curOuterR + 6f * density else curOuterR

            if (!isSolidMerged || isHovered || isOn) {
                val isEdgeAtStart = (isRightEdge && idx == ring.items.lastIndex) || (!isRightEdge && idx == 0)
                val isEdgeAtEnd = (isRightEdge && idx == 0) || (!isRightEdge && idx == ring.items.lastIndex)
                val path = buildRoundedAnnularSector(
                    cx = anchorX,
                    cy = anchorY,
                    innerR = effInner,
                    outerR = effOuter,
                    startAngleDeg = relToCanvasAngle(effStart, effSweep),
                    sweepAngleDeg = effSweep,
                    cornerRadius = cornerR,
                    startEdgeCornerRadius = if (isEdgeAtStart) edgeCornerR else cornerR,
                    endEdgeCornerRadius = if (isEdgeAtEnd) edgeCornerR else cornerR
                )
                slicePaint.color = when {
                    isHovered -> colors.active
                    isOn -> colors.toggled
                    else -> colors.idle
                }
                canvas.drawPath(path, slicePaint)
                if (cust.bevelEnabled) {
                    borderPaint.color = Color.argb((65 * alphaMul).toInt().coerceIn(0, 255), 255, 255, 255)
                    borderPaint.strokeWidth = 1.15f * density
                    canvas.drawPath(path, borderPaint)
                }
            }

            val midR = (effInner + effOuter) * 0.5f
            val rad = Math.toRadians(relToCanvasCenterAngle(relCenter).toDouble())
            val ix = anchorX + cos(rad).toFloat() * midR
            val iy = anchorY + sin(rad).toFloat() * midR
            val tint = when {
                isHovered -> colors.onActive
                isOn -> colors.onToggled
                else -> colors.onIdle
            }
            PieCanvasIcons.drawSliceIcon(context, canvas, item, ix, iy, iconSize, tint)
        }
    }

    private fun drawOuterSliders(
        canvas: Canvas,
        mainOuterR: Float,
        parentAlphaMul: Float,
        emergeProgress: Float = 1f,
        cust: ThemeCustomization,
        theme: PieThemeId
    ) {
        val bandThicknessPx = cust.sliderBandThicknessDp.coerceIn(24, 56) * density
        val targetInnerR = computeSliderBaseInnerR(mainOuterR)
        val hiddenInnerR = (targetInnerR - bandThicknessPx * 1.15f).coerceAtLeast(10f * density)
        val fullSpan = computeTotalSpanDeg()

        val layouts = PieMenuGeometry.computeSliderBandLayouts(
            top = config.topSlider,
            middle = config.middleSlider,
            bottom = config.bottomSlider,
            fillLeftToRight = false
        )
        val midIdx = (layouts.size - 1) / 2f

        layouts.forEachIndexed { idx, band ->
            val bandP = when (cust.motionStyle) {
                PieMotionStyle.RIPPLE -> {
                    val dist = if (layouts.size > 1) abs(idx - midIdx) / midIdx.coerceAtLeast(1f) else 0f
                    ((emergeProgress - dist * 0.28f) / 0.72f).coerceIn(0f, 1f)
                }
                PieMotionStyle.CASCADE -> {
                    val order = if (layouts.size > 1) idx.toFloat() / (layouts.size - 1) else 0f
                    ((emergeProgress - order * 0.34f) / 0.66f).coerceIn(0f, 1f)
                }
                PieMotionStyle.FLIP -> {
                    val order = if (layouts.size > 1) idx.toFloat() / (layouts.size - 1) else 0f
                    ((emergeProgress - order * 0.22f) / 0.78f).coerceIn(0f, 1f)
                }
                else -> emergeProgress
            }
            if (bandP <= 0.01f) return@forEachIndexed

            val bandAlpha = parentAlphaMul * when (cust.motionStyle) {
                PieMotionStyle.FADE -> 1f // parentAlphaMul already carries fade p
                PieMotionStyle.FAN, PieMotionStyle.SWEEP -> (bandP / 0.30f).coerceIn(0f, 1f)
                PieMotionStyle.SCALE -> (bandP / 0.40f).coerceIn(0f, 1f)
                PieMotionStyle.FLIP -> (bandP / 0.35f).coerceIn(0f, 1f)
                PieMotionStyle.RIPPLE, PieMotionStyle.CASCADE, PieMotionStyle.GATHER -> bandP
            }
            if (bandAlpha <= 0.01f) return@forEachIndexed

            val bandColors = PieMenuGeometry.resolvePieColors(
                style = cust.colorStyle,
                accentColor = accentColor,
                onAccentColor = onAccentColor,
                surfaceColor = surfaceColor,
                onSurfaceColor = onSurfaceColor,
                idleAlphaMul = bandAlpha,
                activeAlphaMul = bandAlpha,
                theme = theme
            )

            val (sliderInnerR, sliderOuterR) = when (cust.motionStyle) {
                PieMotionStyle.FADE -> targetInnerR to (targetInnerR + bandThicknessPx)
                PieMotionStyle.SCALE -> {
                    val thick = bandThicknessPx * (0.35f + 0.65f * bandP)
                    targetInnerR to (targetInnerR + thick)
                }
                PieMotionStyle.GATHER -> {
                    val offset = (1f - bandP) * 34f * density
                    (targetInnerR + offset) to (targetInnerR + offset + bandThicknessPx)
                }
                else -> {
                    val curInner = hiddenInnerR + (targetInnerR - hiddenInnerR) * bandP
                    val curOuter = curInner + bandThicknessPx * (0.65f + 0.35f * bandP)
                    curInner to curOuter
                }
            }

            val (animStartRel, animEndRel) = when (cust.motionStyle) {
                PieMotionStyle.FAN -> {
                    val frac = 0.20f + 0.80f * bandP
                    (band.startRel * frac) to (band.endRel * frac)
                }
                PieMotionStyle.SWEEP -> {
                    val anchor = -fullSpan / 2f
                    val frac = 0.12f + 0.88f * bandP
                    (anchor + (band.startRel - anchor) * frac) to (anchor + (band.endRel - anchor) * frac)
                }
                PieMotionStyle.FLIP -> {
                    val mid = (band.startRel + band.endRel) * 0.5f
                    val half = (band.endRel - band.startRel) * 0.5f * (0.15f + 0.85f * bandP)
                    (mid - half) to (mid + half)
                }
                else -> band.startRel to band.endRel
            }

            sliderTrackPaint.color = bandColors.idle
            sliderFillPaint.color = bandColors.active
            thumbPaint.color = bandColors.active
            thumbPaint.strokeWidth = 3.4f * density
            dotPaint.color = bandColors.active

            val sliderBevel: Paint? = if (cust.bevelEnabled) {
                borderPaint.apply {
                    shader = null
                    color = Color.argb((65 * bandAlpha).toInt().coerceIn(0, 255), 255, 255, 255)
                    strokeWidth = 1.15f * density
                }
            } else null

            val value = when (band.slot) {
                PieMenuGeometry.SliderBandSlot.TOP -> topSliderValue
                PieMenuGeometry.SliderBandSlot.MIDDLE -> middleSliderValue
                PieMenuGeometry.SliderBandSlot.BOTTOM -> bottomSliderValue
            }
            PieMenuGeometry.drawSingleCurvedSlider(
                canvas = canvas,
                cx = anchorX,
                cy = anchorY,
                innerR = sliderInnerR,
                outerR = sliderOuterR,
                kind = band.kind,
                fraction = value,
                startRel = animStartRel,
                endRel = animEndRel,
                unitPx = density,
                fillPaint = sliderFillPaint,
                trackPaint = sliderTrackPaint,
                thumbPaint = thumbPaint,
                dotPaint = dotPaint,
                bevelPaint = sliderBevel,
                activeIconTint = bandColors.onActive,
                idleIconTint = bandColors.onIdle,
                relToCanvasCenter = ::relToCanvasCenterAngle
            )
        }
        sliderFillPaint.shader = null
        sliderTrackPaint.shader = null
        thumbPaint.shader = null
        borderPaint.shader = null
    }

    private fun drawSingleCurvedSlider(
        canvas: Canvas,
        innerR: Float,
        outerR: Float,
        kind: SliderKind,
        fraction: Float,
        startRel: Float,
        endRel: Float,
        activeIconTint: Int,
        idleIconTint: Int
    ) {
        val midR = (innerR + outerR) * 0.5f
        val thickness = outerR - innerR
        val capHalfDeg = Math.toDegrees((thickness * 0.5 / midR.coerceAtLeast(1f))).toFloat()

        val cStartRaw = relToCanvasCenterAngle(startRel)
        val cEndRaw = relToCanvasCenterAngle(endRel)
        val rawSweep = cEndRaw - cStartRaw
        val dir = if (rawSweep >= 0f) 1f else -1f
        val rawAbsSpan = abs(rawSweep).coerceAtLeast(1f)

        // Inset pill centers by capHalfDeg so full pill caps stay strictly inside [startRel, endRel]
        val cStart = cStartRaw + dir * capHalfDeg
        val cEnd = cEndRaw - dir * capHalfDeg
        val clampedFrac = fraction.coerceIn(0f, 1f)

        // Zero value sits at cStartRaw (past the icon!), so at 0% the entire bar is fully dark
        val splitCanvas = cStartRaw + dir * (rawAbsSpan * clampedFrac)
        val gapHalfDeg = 1.8f

        // Start softening the edge roundness earlier and transition more gradually past the icon
        val iconPassSpan = (capHalfDeg * 3.8f).coerceAtMost(rawAbsSpan * 0.55f)
        val fillDistFromRawStart = abs(splitCanvas - cStartRaw)
        val iconProgress = (fillDistFromRawStart / iconPassSpan.coerceAtLeast(1f)).coerceIn(0f, 1f)
        val easedRoundProgress = iconProgress * iconProgress * (3f - 2f * iconProgress)

        val fillEndCanvas = splitCanvas - dir * gapHalfDeg
        val fillSweep = (fillEndCanvas - cStartRaw) * dir
        if (fillSweep > 1.2f) {
            if (iconProgress >= 0.99f) {
                val fillPath = buildSliderSegmentPath(
                    cx = anchorX,
                    cy = anchorY,
                    innerR = innerR,
                    outerR = outerR,
                    fromDeg = cStart,
                    toDeg = fillEndCanvas,
                    pillAtFrom = true,
                    pillAtTo = false
                )
                canvas.drawPath(fillPath, sliderFillPaint)
            } else {
                // Smoothly soften the end-cap roundness near the icon using smoothstep easing
                val edgeCornerR = thickness * (0.14f + 0.34f * easedRoundProgress)
                val innerCornerR = 4.5f * density
                val isStartAtA0 = dir > 0f
                val fillPath = buildRoundedAnnularSector(
                    cx = anchorX,
                    cy = anchorY,
                    innerR = innerR,
                    outerR = outerR,
                    startAngleDeg = minOf(cStartRaw, fillEndCanvas),
                    sweepAngleDeg = abs(fillEndCanvas - cStartRaw),
                    cornerRadius = innerCornerR,
                    startEdgeCornerRadius = if (isStartAtA0) edgeCornerR else innerCornerR,
                    endEdgeCornerRadius = if (isStartAtA0) innerCornerR else edgeCornerR
                )
                canvas.drawPath(fillPath, sliderFillPaint)
            }
        }

        val emptyStartCanvas = splitCanvas + dir * gapHalfDeg
        val emptySweep = (cEndRaw - emptyStartCanvas) * dir
        if (emptySweep > 1.2f) {
            val emptyDistFromRawEnd = abs(cEndRaw - splitCanvas)
            val emptyEndProgress = (emptyDistFromRawEnd / iconPassSpan.coerceAtLeast(1f)).coerceIn(0f, 1f)
            val easedEmptyRound = emptyEndProgress * emptyEndProgress * (3f - 2f * emptyEndProgress)

            if (emptyEndProgress >= 0.99f) {
                val emptyPath = buildSliderSegmentPath(
                    cx = anchorX,
                    cy = anchorY,
                    innerR = innerR,
                    outerR = outerR,
                    fromDeg = emptyStartCanvas,
                    toDeg = cEnd,
                    pillAtFrom = false,
                    pillAtTo = true
                )
                canvas.drawPath(emptyPath, sliderTrackPaint)
            } else {
                val edgeCornerR = thickness * (0.14f + 0.34f * easedEmptyRound)
                val innerCornerR = 4.5f * density
                val isEndAtA0 = dir < 0f
                val emptyPath = buildRoundedAnnularSector(
                    cx = anchorX,
                    cy = anchorY,
                    innerR = innerR,
                    outerR = outerR,
                    startAngleDeg = minOf(emptyStartCanvas, cEndRaw),
                    sweepAngleDeg = abs(cEndRaw - emptyStartCanvas),
                    cornerRadius = innerCornerR,
                    startEdgeCornerRadius = if (isEndAtA0) edgeCornerR else innerCornerR,
                    endEdgeCornerRadius = if (isEndAtA0) innerCornerR else edgeCornerR
                )
                canvas.drawPath(emptyPath, sliderTrackPaint)
            }

            if (emptySweep > capHalfDeg * 1.15f) {
                val endRad = Math.toRadians(cEnd.toDouble())
                canvas.drawCircle(
                    anchorX + cos(endRad).toFloat() * midR,
                    anchorY + sin(endRad).toFloat() * midR,
                    2.5f * density,
                    dotPaint
                )
            }
        }

        // Thumb tick sits right at splitCanvas (exact outer edge cStartRaw at 0%, cEndRaw at 100%)
        val tickAngle = splitCanvas
        val divRad = Math.toRadians(tickAngle.toDouble())
        val tickInner = innerR - 5.5f * density
        val tickOuter = outerR + 5.5f * density
        canvas.drawLine(
            anchorX + cos(divRad).toFloat() * tickInner,
            anchorY + sin(divRad).toFloat() * tickInner,
            anchorX + cos(divRad).toFloat() * tickOuter,
            anchorY + sin(divRad).toFloat() * tickOuter,
            thumbPaint
        )

        // Icon switches cleanly between light-on-dark and dark-on-accent depending on whether fill covers it
        val iconRad = Math.toRadians(cStart.toDouble())
        val ix = anchorX + cos(iconRad).toFloat() * midR
        val iy = anchorY + sin(iconRad).toFloat() * midR
        val iconTint = if (fillDistFromRawStart >= capHalfDeg * 1.15f) activeIconTint else idleIconTint
        PieCanvasIcons.drawSliderIcon(canvas, kind, ix, iy, 20f * density, iconTint)
    }

    private fun buildSliderSegmentPath(
        cx: Float,
        cy: Float,
        innerR: Float,
        outerR: Float,
        fromDeg: Float,
        toDeg: Float,
        pillAtFrom: Boolean,
        pillAtTo: Boolean
    ): Path {
        val a0: Float
        val a1: Float
        val roundStart: Boolean
        val roundEnd: Boolean
        if (toDeg >= fromDeg) {
            a0 = fromDeg
            a1 = toDeg
            roundStart = pillAtFrom
            roundEnd = pillAtTo
        } else {
            a0 = toDeg
            a1 = fromDeg
            roundStart = pillAtTo
            roundEnd = pillAtFrom
        }

        val sweep = (a1 - a0).coerceAtLeast(0.5f)
        val midR = (innerR + outerR) * 0.5f
        val pillR = (outerR - innerR) * 0.5f
        val flatCorner = (3.5f * density).coerceAtMost(pillR * 0.45f)
        val flatOuterOff = Math.toDegrees((flatCorner / outerR).toDouble()).toFloat().coerceAtMost(sweep * 0.35f)
        val flatInnerOff = Math.toDegrees((flatCorner / innerR).toDouble()).toFloat().coerceAtMost(sweep * 0.35f)

        val outerRect = RectF(cx - outerR, cy - outerR, cx + outerR, cy + outerR)
        val innerRect = RectF(cx - innerR, cy - innerR, cx + innerR, cy + innerR)

        fun pt(r: Float, deg: Float): Pair<Float, Float> {
            val rad = Math.toRadians(deg.toDouble())
            return (cx + cos(rad).toFloat() * r) to (cy + sin(rad).toFloat() * r)
        }

        val path = Path()
        val outerStart = if (roundStart) a0 else a0 + flatOuterOff
        val outerEnd = if (roundEnd) a1 else a1 - flatOuterOff
        val innerStart = if (roundStart) a0 else a0 + flatInnerOff
        val innerEnd = if (roundEnd) a1 else a1 - flatInnerOff

        val (osX, osY) = pt(outerR, outerStart)
        path.moveTo(osX, osY)

        if (outerEnd > outerStart) {
            path.arcTo(outerRect, outerStart, outerEnd - outerStart, false)
        }

        if (roundEnd) {
            val (cX, cY) = pt(midR, a1)
            val capRect = RectF(cX - pillR, cY - pillR, cX + pillR, cY + pillR)
            path.arcTo(capRect, a1, 180f, false)
        } else {
            val (oCtrlX, oCtrlY) = pt(outerR, a1)
            val (oInX, oInY) = pt(outerR - flatCorner, a1)
            val (iOutX, iOutY) = pt(innerR + flatCorner, a1)
            val (iCtrlX, iCtrlY) = pt(innerR, a1)
            val (iEndX, iEndY) = pt(innerR, innerEnd)
            path.quadTo(oCtrlX, oCtrlY, oInX, oInY)
            path.lineTo(iOutX, iOutY)
            path.quadTo(iCtrlX, iCtrlY, iEndX, iEndY)
        }

        if (innerEnd > innerStart) {
            path.arcTo(innerRect, innerEnd, -(innerEnd - innerStart), false)
        }

        if (roundStart) {
            val (cX, cY) = pt(midR, a0)
            val capRect = RectF(cX - pillR, cY - pillR, cX + pillR, cY + pillR)
            path.arcTo(capRect, a0 + 180f, 180f, false)
        } else {
            val (iCtrlX, iCtrlY) = pt(innerR, a0)
            val (iOutX, iOutY) = pt(innerR + flatCorner, a0)
            val (oInX, oInY) = pt(outerR - flatCorner, a0)
            val (oCtrlX, oCtrlY) = pt(outerR, a0)
            path.quadTo(iCtrlX, iCtrlY, iOutX, iOutY)
            path.lineTo(oInX, oInY)
            path.quadTo(oCtrlX, oCtrlY, osX, osY)
        }

        path.close()
        return path
    }

    private fun drawCenterHub(
        canvas: Canvas,
        hubR: Float,
        colors: PieMenuGeometry.PieResolvedColors,
        alphaMul: Float,
        cust: ThemeCustomization,
        centerLabel: String? = null,
        backParentName: String? = null
    ) {
        val r = hubR.coerceAtLeast(36f * density)
        hubPaint.color = colors.idle
        canvas.drawCircle(anchorX, anchorY, r, hubPaint)
        if (cust.bevelEnabled) {
            borderPaint.color = Color.argb((65 * alphaMul).toInt().coerceIn(0, 255), 255, 255, 255)
            borderPaint.strokeWidth = 1.15f * density
            canvas.drawCircle(anchorX, anchorY, r, borderPaint)
        }

        val textOffsetX = if (isRightEdge) -r * 0.48f else r * 0.48f
        val tx = anchorX + textOffsetX

        // When "Show label in center" is enabled and an item is active, show its label in place of the default center info
        if (!centerLabel.isNullOrBlank()) {
            PieMenuGeometry.drawCenterHubLabel(
                canvas = canvas,
                textPaint = textPaint,
                label = centerLabel,
                cy = anchorY,
                hubR = r,
                tx = tx,
                isBottomEdge = false,
                maxTextWidth = r * 0.84f,
                color = colors.onIdle,
                alphaMul = alphaMul,
                minTextSizePx = 10.5f * density,
                maxTextSizePx = 19.5f * density,
                allowTwoLines = true
            )
            return
        }

        // When an in-place sub-ring/module is open, show a crisp back indicator in the center hub
        if (!backParentName.isNullOrBlank()) {
            val primarySize = (r * 0.26f).coerceIn(13f * density, 18f * density)
            val secondarySize = (r * 0.165f).coerceIn(9.5f * density, 12.5f * density)

            textPaint.color = colors.onIdle
            textPaint.alpha = (255 * alphaMul).toInt().coerceIn(0, 255)
            textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textPaint.textSize = primarySize
            canvas.drawText("← Back", tx, anchorY + 1f * density, textPaint)

            textPaint.alpha = (185 * alphaMul).toInt().coerceIn(0, 255)
            textPaint.typeface = Typeface.DEFAULT
            textPaint.textSize = secondarySize
            val maxW = r * 0.84f
            ellipsizeTextPaint.set(textPaint)
            val clipped = TextUtils.ellipsize(backParentName, ellipsizeTextPaint, maxW, TextUtils.TruncateAt.END).toString()
            canvas.drawText(clipped, tx, anchorY + 17f * density, textPaint)
            return
        }

        val mode = config.look.centerMode
        if (mode == PieCenterMode.EMPTY) return

        val primaryText = cachedCenterPrimary
        val secondaryText = cachedCenterSecondary
        if (primaryText.isEmpty() && secondaryText.isEmpty()) return

        val primarySize = (r * 0.285f).coerceIn(16f * density, 21f * density)
        val secondarySize = (r * 0.175f).coerceIn(10.5f * density, 13f * density)

        textPaint.color = colors.onIdle
        textPaint.alpha = (255 * alphaMul).toInt()
        textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textPaint.textSize = primarySize
        canvas.drawText(primaryText, tx, anchorY + 1f * density, textPaint)

        textPaint.alpha = (185 * alphaMul).toInt()
        textPaint.typeface = Typeface.DEFAULT
        textPaint.textSize = secondarySize
        canvas.drawText(secondaryText, tx, anchorY + 18f * density, textPaint)
    }

    private fun drawTooltipPill(
        canvas: Canvas,
        label: String,
        outerR: Float,
        alphaMul: Float
    ) {
        textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textPaint.textSize = 16f * density
        val textW = textPaint.measureText(label)
        val padH = 22f * density
        val pillW = textW + padH * 2f
        val pillH = 42f * density

        val cx: Float
        val cy: Float
        if (hasFocusedOverlay) {
            // Position cleanly above the focused sub-ring / module wedge & fan (matching Sensu!)
            val ringCenterRad = Math.toRadians(relToCanvasCenterAngle(focusedSliceCenterRel).toDouble())
            val midFanX = anchorX + cos(ringCenterRad).toFloat() * (outerR * 0.85f)
            val midFanY = anchorY + sin(ringCenterRad).toFloat() * (outerR * 0.85f)
            cx = midFanX.coerceIn(pillW / 2f + 16f * density, (width - pillW / 2f - 16f * density).coerceAtLeast(pillW / 2f + 16f * density))
            cy = (midFanY - 122f * density).coerceAtLeast(pillH + 28f * density)
        } else {
            cx = if (isRightEdge) (anchorX - outerR * 0.72f).coerceAtLeast(pillW / 2f + 16f * density)
            else (anchorX + outerR * 0.72f).coerceAtMost(width - pillW / 2f - 16f * density)
            cy = (anchorY - outerR - (if (hasAnySlider()) 76f else 34f) * density).coerceAtLeast(pillH + 28f * density)
        }

        val rect = RectF(cx - pillW / 2f, cy - pillH / 2f, cx + pillW / 2f, cy + pillH / 2f)
        pillPaint.color = Color.argb((255 * alphaMul).toInt(), 255, 252, 250)
        canvas.drawRoundRect(rect, pillH / 2f, pillH / 2f, pillPaint)
        textPaint.color = Color.argb((255 * alphaMul).toInt(), 30, 18, 14)
        canvas.drawText(label, cx, cy + 5.5f * density, textPaint)
    }

    private fun resolveTooltipText(): String? {
        activeSlider?.let { slot ->
            val kind = when (slot) {
                SliderSlot.TOP -> config.topSlider
                SliderSlot.MIDDLE -> config.middleSlider
                SliderSlot.BOTTOM -> config.bottomSlider
            }
            val value = when (slot) {
                SliderSlot.TOP -> topSliderValue
                SliderSlot.MIDDLE -> middleSliderValue
                SliderSlot.BOTTOM -> bottomSliderValue
            }
            if (kind == SliderKind.BRIGHTNESS && !Settings.System.canWrite(context) && !SheveryBridge.status.value.isReady) {
                return "Allow brightness access"
            }
            return "${kind.label} · ${(value * 100).toInt()}%"
        }
        val mod = focusedModule
        if (mod != null) {
            if (isSeekingNowPlaying) {
                val dur = focusedNowPlaying?.durationMs ?: 0L
                return if (dur > 0L) {
                    val cur = (dur * nowPlayingSeekFraction).toLong()
                    "${ModuleDataProvider.formatDurationMs(cur)} / ${ModuleDataProvider.formatDurationMs(dur)}"
                } else {
                    "Seek · ${(nowPlayingSeekFraction * 100).toInt()}%"
                }
            }
            if (focusedLevel2Nodes.isNotEmpty() && hoveredLevel2Index in focusedLevel2Nodes.indices) {
                return focusedLevel2Nodes[hoveredLevel2Index].label
            }
            if (hoveredModuleIndex in focusedModuleNodes.indices) {
                return focusedModuleNodes[hoveredModuleIndex].label
            }
            return when (mod) {
                ModuleType.NOW_PLAYING -> focusedNowPlaying?.title?.takeIf { it.isNotBlank() } ?: mod.title
                ModuleType.MODES -> prefetchedActiveMode?.label ?: mod.title
                else -> mod.title
            }
        }
        val ring = focusedRing
        if (ring != null) {
            return if (hoveredRingIndex in ring.items.indices) {
                ring.items[hoveredRingIndex].label
            } else {
                ring.name
            }
        }
        val activeOuterRing = resolveActiveOuterRing()
        if (activeOuterRing != null && hoveredOuterRingIndex in activeOuterRing.items.indices) {
            return activeOuterRing.items[hoveredOuterRingIndex].label
        }
        if (hoveredSliceIndex in visibleSlicesCache.indices) {
            val slice = visibleSlicesCache[hoveredSliceIndex]
            if (isHoldActionActive && slice.hold != null) {
                return slice.hold.label
            }
            if (slice.kind == SliceKind.MODULE && slice.module == ModuleType.MODES) {
                val activeLabel = prefetchedActiveMode?.label
                if (!activeLabel.isNullOrBlank()) return "$activeLabel ›"
            }
            return if (slice.kind == SliceKind.RING || slice.kind == SliceKind.MODULE) "${slice.label} ›" else slice.label
        }
        return null
    }

    private fun resolveSliceIdleColor(theme: PieThemeId, style: PieColorStyle, alphaMul: Float): Int =
        PieMenuGeometry.resolvePieColors(
            style = style,
            accentColor = accentColor,
            onAccentColor = onAccentColor,
            surfaceColor = surfaceColor,
            onSurfaceColor = onSurfaceColor,
            idleAlphaMul = alphaMul,
            activeAlphaMul = alphaMul
        ).idle

    private fun resolveSliceActiveColor(style: PieColorStyle, alphaMul: Float): Int =
        PieMenuGeometry.resolvePieColors(
            style = style,
            accentColor = accentColor,
            onAccentColor = onAccentColor,
            surfaceColor = surfaceColor,
            onSurfaceColor = onSurfaceColor,
            idleAlphaMul = alphaMul,
            activeAlphaMul = alphaMul
        ).active

    private fun centroidRadius(innerR: Float, outerR: Float, sweepDeg: Float): Float {
        val denom = (outerR * outerR - innerR * innerR).coerceAtLeast(1f)
        val radialCentroid = (2f / 3f) * (outerR * outerR * outerR - innerR * innerR * innerR) / denom
        val halfRad = Math.toRadians((sweepDeg * 0.5).coerceAtLeast(0.5))
        val angularFactor = (sin(halfRad) / halfRad).toFloat()
        return radialCentroid * angularFactor
    }

    private fun relToCanvasCenterAngle(relDeg: Float): Float =
        if (isRightEdge) 180f - relDeg else relDeg

    private fun relToCanvasAngle(relStartDeg: Float, sweepDeg: Float): Float =
        if (isRightEdge) 180f - (relStartDeg + sweepDeg) else relStartDeg

    private fun buildRoundedAnnularSector(
        cx: Float,
        cy: Float,
        innerR: Float,
        outerR: Float,
        startAngleDeg: Float,
        sweepAngleDeg: Float,
        cornerRadius: Float,
        startEdgeCornerRadius: Float = cornerRadius,
        endEdgeCornerRadius: Float = cornerRadius
    ): Path {
        val path = Path()
        val radialThickness = (outerR - innerR).coerceAtLeast(4f)
        val sweepRad = Math.toRadians(sweepAngleDeg.toDouble()).toFloat()
        val outerArcLen = (outerR * sweepRad).coerceAtLeast(4f)
        val innerArcLen = (innerR * sweepRad).coerceAtLeast(4f)

        val maxOuterCorner = min(radialThickness * 0.56f, outerArcLen * 0.52f).coerceAtLeast(1.5f)
        val maxInnerCorner = min(radialThickness * 0.44f, innerArcLen * 0.46f).coerceAtLeast(1.5f)

        var outerCr0 = startEdgeCornerRadius.coerceIn(1.5f, maxOuterCorner)
        var innerCr0 = startEdgeCornerRadius.coerceIn(1.5f, maxInnerCorner)
        if (outerCr0 + innerCr0 > radialThickness * 0.94f) {
            val scale = (radialThickness * 0.94f) / (outerCr0 + innerCr0)
            outerCr0 *= scale
            innerCr0 *= scale
        }

        var outerCr1 = endEdgeCornerRadius.coerceIn(1.5f, maxOuterCorner)
        var innerCr1 = endEdgeCornerRadius.coerceIn(1.5f, maxInnerCorner)
        if (outerCr1 + innerCr1 > radialThickness * 0.94f) {
            val scale = (radialThickness * 0.94f) / (outerCr1 + innerCr1)
            outerCr1 *= scale
            innerCr1 *= scale
        }

        var outerAngOff0 = Math.toDegrees((outerCr0 / outerR.coerceAtLeast(1f)).toDouble()).toFloat()
        var outerAngOff1 = Math.toDegrees((outerCr1 / outerR.coerceAtLeast(1f)).toDouble()).toFloat()
        if (outerAngOff0 + outerAngOff1 > sweepAngleDeg * 0.92f) {
            val scale = (sweepAngleDeg * 0.92f) / (outerAngOff0 + outerAngOff1).coerceAtLeast(0.01f)
            outerAngOff0 *= scale
            outerAngOff1 *= scale
        }

        var innerAngOff0 = Math.toDegrees((innerCr0 / innerR.coerceAtLeast(1f)).toDouble()).toFloat()
        var innerAngOff1 = Math.toDegrees((innerCr1 / innerR.coerceAtLeast(1f)).toDouble()).toFloat()
        if (innerAngOff0 + innerAngOff1 > sweepAngleDeg * 0.92f) {
            val scale = (sweepAngleDeg * 0.92f) / (innerAngOff0 + innerAngOff1).coerceAtLeast(0.01f)
            innerAngOff0 *= scale
            innerAngOff1 *= scale
        }

        val a0 = startAngleDeg
        val a1 = startAngleDeg + sweepAngleDeg

        fun pt(r: Float, deg: Float): Pair<Float, Float> {
            val rad = Math.toRadians(deg.toDouble())
            return (cx + cos(rad).toFloat() * r) to (cy + sin(rad).toFloat() * r)
        }

        val outerRect = RectF(cx - outerR, cy - outerR, cx + outerR, cy + outerR)
        val innerRect = RectF(cx - innerR, cy - innerR, cx + innerR, cy + innerR)

        val (sx, sy) = pt(innerR + innerCr0, a0)
        val (o0BeforeX, o0BeforeY) = pt(outerR - outerCr0, a0)
        val (o0CtrlX, o0CtrlY) = pt(outerR, a0)
        val (o0AfterX, o0AfterY) = pt(outerR, a0 + outerAngOff0)

        val (o1CtrlX, o1CtrlY) = pt(outerR, a1)
        val (o1AfterX, o1AfterY) = pt(outerR - outerCr1, a1)

        val (i1BeforeX, i1BeforeY) = pt(innerR + innerCr1, a1)
        val (i1CtrlX, i1CtrlY) = pt(innerR, a1)
        val (i1AfterX, i1AfterY) = pt(innerR, a1 - innerAngOff1)

        val (i0CtrlX, i0CtrlY) = pt(innerR, a0)

        path.moveTo(sx, sy)
        path.lineTo(o0BeforeX, o0BeforeY)
        path.quadTo(o0CtrlX, o0CtrlY, o0AfterX, o0AfterY)
        path.arcTo(outerRect, a0 + outerAngOff0, (sweepAngleDeg - outerAngOff0 - outerAngOff1).coerceAtLeast(0.5f), false)
        path.quadTo(o1CtrlX, o1CtrlY, o1AfterX, o1AfterY)
        path.lineTo(i1BeforeX, i1BeforeY)
        path.quadTo(i1CtrlX, i1CtrlY, i1AfterX, i1AfterY)
        path.arcTo(innerRect, a1 - innerAngOff1, -(sweepAngleDeg - innerAngOff0 - innerAngOff1).coerceAtLeast(0.5f), false)
        path.quadTo(i0CtrlX, i0CtrlY, sx, sy)
        path.close()
        return path
    }

    private fun readBatteryPercent(): Int {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val cap = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: Int.MIN_VALUE
        if (cap in 0..100) return cap
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        return if (level >= 0 && scale > 0) (level * 100 / scale) else 100
    }

    private var lastHapticMs = 0L

    private fun performTickHaptic(stronger: Boolean = false) {
        val now = SystemClock.uptimeMillis()
        if (now - lastHapticMs < 35L) return
        lastHapticMs = now

        if (config.settings.hapticFeedback && cachedSystemHapticEnabled) {
            val strength = config.settings.hapticStrength
            val vibrator = cachedVibrator

            var vibrated = false
            if (vibrator != null && vibrator.hasVibrator()) {
                val effect: VibrationEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val scale = when (strength) {
                        HapticStrength.LIGHT -> if (stronger) 0.62f else 0.48f
                        HapticStrength.MEDIUM -> if (stronger) 0.95f else 0.82f
                        HapticStrength.STRONG -> 1.0f
                    }
                    if (cachedSupportsClickPrimitive) {
                        VibrationEffect.startComposition()
                            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, scale)
                            .compose()
                    } else {
                        val dur = when (strength) {
                            HapticStrength.LIGHT -> if (stronger) 8L else 6L
                            HapticStrength.MEDIUM -> if (stronger) 11L else 9L
                            HapticStrength.STRONG -> if (stronger) 14L else 12L
                        }
                        val amp = when (strength) {
                            HapticStrength.LIGHT -> if (stronger) 140 else 110
                            HapticStrength.MEDIUM -> if (stronger) 235 else 210
                            HapticStrength.STRONG -> 255
                        }
                        VibrationEffect.createOneShot(dur, amp)
                    }
                } else {
                    VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
                }

                runCatching {
                    val attrs = cachedTouchVibrationAttrs
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && attrs != null) {
                        vibrator.vibrate(effect, attrs)
                    } else {
                        vibrator.vibrate(effect)
                    }
                    vibrated = true
                }
            }

            if (!vibrated) {
                performHapticFeedback(
                    if (stronger) HapticFeedbackConstants.CONTEXT_CLICK else HapticFeedbackConstants.CLOCK_TICK
                )
            }
        }

        val soundMode = config.look.soundMode
        if (soundMode != PieSoundMode.OFF) {
            val am = cachedAudioManager
            when (soundMode) {
                PieSoundMode.CLICK, PieSoundMode.KEYS -> playSoundEffect(SoundEffectConstants.CLICK)
                PieSoundMode.TILE -> am?.playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD, 0.45f)
                PieSoundMode.PEBBLE -> am?.playSoundEffect(AudioManager.FX_KEY_CLICK, 0.30f)
                PieSoundMode.GLASS -> am?.playSoundEffect(AudioManager.FX_FOCUS_NAVIGATION_UP, 0.40f)
                PieSoundMode.NOIR -> am?.playSoundEffect(AudioManager.FX_KEYPRESS_DELETE, 0.35f)
                PieSoundMode.WOOD -> am?.playSoundEffect(AudioManager.FX_KEYPRESS_SPACEBAR, 0.45f)
                PieSoundMode.CLAY -> am?.playSoundEffect(AudioManager.FX_KEYPRESS_RETURN, 0.35f)
                PieSoundMode.MATERIAL -> am?.playSoundEffect(AudioManager.FX_KEY_CLICK, 0.45f)
                PieSoundMode.SOFT -> am?.playSoundEffect(AudioManager.FX_KEY_CLICK, 0.35f)
                PieSoundMode.OFF -> Unit
            }
        }
    }

    private fun isSystemHapticEnabled(): Boolean {
        return runCatching {
            Settings.System.getInt(
                context.contentResolver,
                Settings.System.HAPTIC_FEEDBACK_ENABLED,
                1
            ) != 0
        }.getOrDefault(true)
    }

    companion object {
        private const val BRIGHTNESS_PROMPT_COOLDOWN_MS = 15_000L
        private var lastBrightnessPromptMs = 0L
    }
}
