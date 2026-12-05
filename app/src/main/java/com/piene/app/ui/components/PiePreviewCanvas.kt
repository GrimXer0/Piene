package com.piene.app.ui.components

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.os.BatteryManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.piene.app.engine.ActionExecutor
import com.piene.app.engine.AppAndShortcutRepository
import com.piene.app.engine.ModuleDataProvider
import com.piene.app.model.CustomRing
import com.piene.app.model.ModuleType
import com.piene.app.model.NowPlayingCoverMode
import com.piene.app.model.NowPlayingSeekStyle
import com.piene.app.model.NowPlayingSliceMode
import com.piene.app.model.PieneConfig
import com.piene.app.model.PieCenterMode
import com.piene.app.model.PieMotionStyle
import com.piene.app.model.PieThemeId
import com.piene.app.model.SliceKind
import com.piene.app.model.SliderKind
import com.piene.app.overlay.PieCanvasIcons
import com.piene.app.overlay.PieMenuGeometry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

enum class PiePreviewOrientation {
    RIGHT_EDGE,
    BOTTOM_EDGE
}

private enum class PreviewSliderSlot { TOP, MIDDLE, BOTTOM }

private sealed class PreviewExpansion {
    abstract val sliceIndex: Int
    abstract val title: String
    abstract val itemCount: Int

    data class Ring(
        override val sliceIndex: Int,
        val ring: CustomRing
    ) : PreviewExpansion() {
        override val title: String get() = ring.name
        override val itemCount: Int get() = ring.items.size
    }

    data class Module(
        override val sliceIndex: Int,
        val moduleType: ModuleType,
        override val title: String,
        val nodes: List<ModuleDataProvider.RadialModuleNode>,
        val nowPlaying: ModuleDataProvider.NowPlayingSnapshot? = null
    ) : PreviewExpansion() {
        override val itemCount: Int get() = nodes.size
    }
}

private data class ModulePreviewPayload(
    val nodes: List<ModuleDataProvider.RadialModuleNode>,
    val nowPlaying: ModuleDataProvider.NowPlayingSnapshot? = null
)

@Composable
fun PienePiePreviewCard(
    config: PieneConfig,
    highlightedIndex: Int,
    orientation: PiePreviewOrientation = PiePreviewOrientation.BOTTOM_EDGE,
    themeOverride: PieThemeId? = null,
    height: Dp = 230.dp,
    compact: Boolean = false,
    zoomToHighlighted: Boolean = false,
    interactive: Boolean = !compact && !zoomToHighlighted,
    autoExpandHighlighted: Boolean = !compact && !zoomToHighlighted,
    expandedSubIndexOverride: Int? = null,
    replayMotionKey: Any? = null,
    onSliceTap: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val accent = MaterialTheme.colorScheme.primary
    val onAccent = MaterialTheme.colorScheme.onPrimary
    val surface = MaterialTheme.colorScheme.surfaceContainerHigh
    val onSurface = MaterialTheme.colorScheme.onSurface
    val backdropTop = MaterialTheme.colorScheme.surfaceContainer
    val backdropBottom = MaterialTheme.colorScheme.surfaceContainerLowest

    val activeTheme = themeOverride ?: config.look.activeTheme
    val cust = when (activeTheme) {
        PieThemeId.EXPRESSIVE -> config.look.expressive
        PieThemeId.SOLID -> config.look.solid
        PieThemeId.NEURAL_EXPRESSIVE -> config.look.neuralExpressive
    }
    val isNeuralExpressive = activeTheme == PieThemeId.NEURAL_EXPRESSIVE
    val isDarkSurface = PieMenuGeometry.isDarkSurface(surface.toArgb())

    // Live interactive preview states (when user taps slices, outer ring, sliders, or expanded fan tiles)
    var localSliceHighlight by remember { mutableIntStateOf(highlightedIndex) }
    var highlightedOuterRingIdx by remember { mutableIntStateOf(-1) }
    var activeSliderSlot by remember { mutableStateOf<PreviewSliderSlot?>(null) }
    var userCollapsedSliceIdx by remember { mutableIntStateOf(-1) }
    var highlightedSubIdx by remember { mutableIntStateOf(0) }
    var isScrubbingPreviewSeek by remember { mutableStateOf(false) }
    var previewSeekFraction by remember { mutableFloatStateOf(0.42f) }
    var manualReplayTrigger by remember { mutableIntStateOf(0) }

    LaunchedEffect(highlightedIndex, config.slices.size) {
        localSliceHighlight = highlightedIndex
        userCollapsedSliceIdx = -1
        isScrubbingPreviewSeek = false
        if (highlightedIndex >= 0) {
            highlightedOuterRingIdx = -1
            activeSliderSlot = null
            highlightedSubIdx = 0
        }
    }

    val effectiveSliceIdx = if (onSliceTap != null) highlightedIndex else localSliceHighlight
    val safeSliceIdx = effectiveSliceIdx.takeIf { it in config.slices.indices } ?: -1
    val activeSlice = config.slices.getOrNull(safeSliceIdx)

    // Resolve real module nodes off the main thread whenever an expandable MODULE slice is active
    val activeModuleType = if (
        autoExpandHighlighted &&
        activeSlice != null &&
        activeSlice.kind == SliceKind.MODULE
    ) activeSlice.module else null

    val modulePayload by produceState<ModulePreviewPayload?>(
        initialValue = activeModuleType?.let { immediateModuleFallback(it) },
        key1 = activeModuleType,
        key2 = config.hiddenModeIds
    ) {
        if (activeModuleType == null) {
            value = null
            return@produceState
        }
        value = immediateModuleFallback(activeModuleType)
        value = withContext(Dispatchers.IO) {
            loadModulePreviewPayload(context, activeModuleType, config.hiddenModeIds)
        }
    }

    // Sync default highlighted sub-item & live seek fraction when switching expanded slice/module
    LaunchedEffect(safeSliceIdx, activeSlice?.id, modulePayload) {
        isScrubbingPreviewSeek = false
        val payload = modulePayload
        if (payload != null && activeSlice?.kind == SliceKind.MODULE) {
            val defaultIdx = payload.nodes.indexOfFirst { it.isHighlightedDefault }
            highlightedSubIdx = if (defaultIdx >= 0) defaultIdx else (payload.nodes.size / 2).coerceIn(0, (payload.nodes.size - 1).coerceAtLeast(0))
            val snap = payload.nowPlaying
            if (snap != null && snap.durationMs > 0L) {
                previewSeekFraction = snap.liveProgressFraction().coerceIn(0.05f, 0.95f)
            } else {
                previewSeekFraction = 0.42f
            }
        } else if (activeSlice?.kind == SliceKind.RING) {
            val ring = config.rings.firstOrNull { it.id == activeSlice.ringId }
            val count = ring?.items?.size ?: 0
            highlightedSubIdx = if (count > 0) (count / 2).coerceIn(0, count - 1) else 0
        }
    }

    // Automatically expand RING and MODULE slices whenever they are highlighted (unless user explicitly collapsed it)
    val activeExpansion: PreviewExpansion? = remember(
        autoExpandHighlighted,
        activeSliderSlot,
        highlightedOuterRingIdx,
        safeSliceIdx,
        userCollapsedSliceIdx,
        activeSlice,
        config.rings,
        modulePayload
    ) {
        if (!autoExpandHighlighted || activeSliderSlot != null || highlightedOuterRingIdx >= 0) return@remember null
        if (safeSliceIdx < 0 || userCollapsedSliceIdx == safeSliceIdx || activeSlice == null) return@remember null
        when (activeSlice.kind) {
            SliceKind.RING -> {
                val ring = config.rings.firstOrNull { it.id == activeSlice.ringId }
                    ?.takeIf { it.items.isNotEmpty() }
                ring?.let { PreviewExpansion.Ring(safeSliceIdx, it) }
            }
            SliceKind.MODULE -> {
                val mod = activeSlice.module ?: return@remember null
                val payload = modulePayload ?: immediateModuleFallback(mod)
                if (payload.nodes.isNotEmpty()) {
                    PreviewExpansion.Module(
                        sliceIndex = safeSliceIdx,
                        moduleType = mod,
                        title = activeSlice.label,
                        nodes = payload.nodes,
                        nowPlaying = payload.nowPlaying
                    )
                } else null
            }
            else -> null
        }
    }

    // Retain last expansion briefly during collapse animation so the fan glides out smoothly
    var renderedExpansion by remember { mutableStateOf<PreviewExpansion?>(null) }
    if (activeExpansion != null) {
        renderedExpansion = activeExpansion
    }

    val expansionProgress by animateFloatAsState(
        targetValue = if (activeExpansion != null) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "previewExpansionProgress"
    )
    if (activeExpansion == null && expansionProgress <= 0.01f && renderedExpansion != null) {
        renderedExpansion = null
    }

    val effectiveExpansion = activeExpansion ?: renderedExpansion
    val showNowPlayingSeek = (effectiveExpansion as? PreviewExpansion.Module)?.moduleType == ModuleType.NOW_PLAYING &&
        config.nowPlaying.seekStyle != NowPlayingSeekStyle.OFF

    // Gentle animated sine wave phase when Now Playing WAVY seek bar is visible
    val wavePhase = if (showNowPlayingSeek && config.nowPlaying.seekStyle == NowPlayingSeekStyle.WAVY && expansionProgress > 0.05f) {
        val infiniteTransition = rememberInfiniteTransition(label = "previewSeekWave")
        val phase by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1500, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "previewSeekWavePhase"
        )
        phase
    } else 0f

    val neuralPhase = if (isNeuralExpressive && !compact) {
        val infinite = rememberInfiniteTransition(label = "previewNeuralShimmer")
        val phase by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 9000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "previewNeuralPhase"
        )
        phase
    } else 0f

    val effectiveSubIdx = when {
        effectiveExpansion == null || effectiveExpansion.itemCount <= 0 -> -1
        isScrubbingPreviewSeek -> -1
        expandedSubIndexOverride != null -> expandedSubIndexOverride.coerceIn(0, effectiveExpansion.itemCount - 1)
        else -> highlightedSubIdx.coerceIn(0, effectiveExpansion.itemCount - 1)
    }

    // Smooth sub-tile selection pop spring
    val subSelectionAnim = remember { Animatable(1f) }
    LaunchedEffect(effectiveSubIdx, activeExpansion?.sliceIndex) {
        if (effectiveSubIdx >= 0 && activeExpansion != null && !compact) {
            subSelectionAnim.snapTo(0.25f)
            subSelectionAnim.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.60f,
                    stiffness = 460f
                )
            )
        } else {
            subSelectionAnim.snapTo(1f)
        }
    }

    // Initialize slider values from real system levels (with clear visual fallbacks if 0)
    var topSliderVal by remember(config.topSlider) {
        mutableFloatStateOf(readPreviewSliderFraction(context, config.topSlider, 0.64f))
    }
    var middleSliderVal by remember(config.middleSlider) {
        mutableFloatStateOf(readPreviewSliderFraction(context, config.middleSlider, 0.50f))
    }
    var bottomSliderVal by remember(config.bottomSlider) {
        mutableFloatStateOf(readPreviewSliderFraction(context, config.bottomSlider, 0.36f))
    }

    // Open choreography replay when motion style/speed changes or user taps center hub
    val openAnim = remember { Animatable(1f) }
    var initializedMotion by remember { mutableStateOf(false) }
    LaunchedEffect(cust.motionStyle, cust.motionSpeedPercent, replayMotionKey, manualReplayTrigger) {
        if (compact || zoomToHighlighted) {
            openAnim.snapTo(1f)
            return@LaunchedEffect
        }
        if (!initializedMotion) {
            initializedMotion = true
            openAnim.snapTo(1f)
            return@LaunchedEffect
        }
        val speedScale = (cust.motionSpeedPercent / 100f).coerceIn(0.4f, 2f)
        val durationMs = (280f / speedScale).toInt().coerceIn(110, 520)
        openAnim.snapTo(0.05f)
        openAnim.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = durationMs)
        )
    }

    // Smooth selection spring pop whenever active slice changes
    val selectionAnim = remember { Animatable(1f) }
    LaunchedEffect(safeSliceIdx) {
        if (safeSliceIdx >= 0 && !compact && !zoomToHighlighted) {
            selectionAnim.snapTo(0.25f)
            selectionAnim.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.58f,
                    stiffness = 460f
                )
            )
        } else {
            selectionAnim.snapTo(1f)
        }
    }

    val activeOuterRing = remember(config.outerRingEnabled, config.outerRingId, config.rings) {
        if (!config.outerRingEnabled) null
        else (config.rings.firstOrNull { it.id == config.outerRingId } ?: config.rings.firstOrNull())
            ?.takeIf { it.items.isNotEmpty() }
    }

    // Live tooltip text matching PieOverlayView.resolveTooltipText()
    val tooltipLabel: String? = when {
        compact || zoomToHighlighted -> null
        activeSliderSlot != null -> {
            val (kind, frac) = when (activeSliderSlot!!) {
                PreviewSliderSlot.TOP -> config.topSlider to topSliderVal
                PreviewSliderSlot.MIDDLE -> config.middleSlider to middleSliderVal
                PreviewSliderSlot.BOTTOM -> config.bottomSlider to bottomSliderVal
            }
            if (kind != SliderKind.OFF) "${kind.label} · ${(frac * 100).toInt()}%" else null
        }
        activeExpansion != null -> {
            when (activeExpansion) {
                is PreviewExpansion.Ring -> {
                    activeExpansion.ring.items.getOrNull(effectiveSubIdx)?.label ?: activeExpansion.ring.name
                }
                is PreviewExpansion.Module -> {
                    if (activeExpansion.moduleType == ModuleType.NOW_PLAYING && isScrubbingPreviewSeek) {
                        val totalMs = activeExpansion.nowPlaying?.durationMs?.takeIf { it > 0L } ?: 214_000L
                        val posMs = (totalMs * previewSeekFraction).toLong()
                        "${ModuleDataProvider.formatDurationMs(posMs)} / ${ModuleDataProvider.formatDurationMs(totalMs)}"
                    } else {
                        val subNode = activeExpansion.nodes.getOrNull(effectiveSubIdx)
                        when {
                            subNode != null -> subNode.label
                            activeExpansion.nowPlaying != null && activeExpansion.nowPlaying.title.isNotBlank() ->
                                activeExpansion.nowPlaying.title
                            else -> activeExpansion.title
                        }
                    }
                }
            }
        }
        activeOuterRing != null && highlightedOuterRingIdx in activeOuterRing.items.indices -> {
            activeOuterRing.items[highlightedOuterRingIdx].label
        }
        safeSliceIdx in config.slices.indices -> {
            val s = config.slices[safeSliceIdx]
            if (s.kind == SliceKind.RING || s.kind == SliceKind.MODULE) "${s.label} ›" else s.label
        }
        else -> null
    }

    val slicePaint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL } }
    val borderPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE } }
    val hubPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL } }
    val sliderFillPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL } }
    val sliderTrackPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL } }
    val thumbPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
    }
    val seekRailPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
    }
    val seekFillPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
    }
    val dotPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL } }
    val textPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER } }
    val dimPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL } }

    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val dateFormat = remember { SimpleDateFormat("d EEE", Locale.getDefault()) }
    val dayFormat = remember { SimpleDateFormat("EEE", Locale.getDefault()) }
    val monthDayFormat = remember { SimpleDateFormat("MMM d", Locale.getDefault()) }
    val batteryPercent = remember(config.look.centerMode) { readBatteryPercent(context) }

    val effectiveBackdropTop = if (isNeuralExpressive) {
        if (isDarkSurface) Color(0xFF101526) else Color(0xFFEDF1FF)
    } else backdropTop
    val effectiveBackdropBottom = if (isNeuralExpressive) {
        if (isDarkSurface) Color(0xFF090C18) else Color(0xFFE3E9FF)
    } else backdropBottom

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(if (compact) 16.dp else 24.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(effectiveBackdropTop, effectiveBackdropBottom)
                )
            )
            .testTag("pie_preview_card")
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(
                    config,
                    orientation,
                    interactive,
                    activeTheme,
                    activeExpansion,
                    safeSliceIdx,
                    userCollapsedSliceIdx,
                    showNowPlayingSeek,
                    onSliceTap
                ) {
                    if (!interactive) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val rpNow = if (activeExpansion != null) 1f else 0f
                        val metrics = computePreviewMetrics(
                            width = size.width.toFloat(),
                            height = size.height.toFloat(),
                            density = density,
                            config = config,
                            cust = cust,
                            orientation = orientation,
                            compact = compact,
                            zoomToHighlighted = zoomToHighlighted,
                            highlightedIndex = safeSliceIdx,
                            hasOuterRing = activeOuterRing != null,
                            expansionProgress = rpNow,
                            hasExpandedSeekBar = showNowPlayingSeek
                        )

                        fun polarAt(pos: Offset): Pair<Float, Float> {
                            val dx = pos.x - metrics.cx
                            val dy = pos.y - metrics.cy
                            val dist = hypot(dx, dy)
                            val relDeg = if (orientation == PiePreviewOrientation.RIGHT_EDGE) {
                                Math.toDegrees(atan2(dy.toDouble(), (-dx).toDouble())).toFloat()
                            } else {
                                Math.toDegrees(atan2(dx.toDouble(), (-dy).toDouble())).toFloat()
                            }
                            return dist to relDeg
                        }

                        val (downDist, downRel) = polarAt(down.position)
                        val openExp = activeExpansion

                        // A. Direct drag + tap scrubbing on Now Playing seek bar when expanded
                        if (openExp is PreviewExpansion.Module &&
                            openExp.moduleType == ModuleType.NOW_PLAYING &&
                            config.nowPlaying.seekStyle != NowPlayingSeekStyle.OFF
                        ) {
                            val seekInner = metrics.outerR + 92f * metrics.unitPx
                            val seekOuter = seekInner + 42f * metrics.unitPx
                            if (downDist in (seekInner - 6f * metrics.unitPx)..(seekOuter + 10f * metrics.unitPx)) {
                                val parentCenterRel = computeSliceCenterRel(config, activeTheme == PieThemeId.SOLID, openExp.sliceIndex)
                                val seekCenter = parentCenterRel.coerceIn(-40f, 40f)
                                val halfSpan = 42f
                                val trackMarginDeg = 10f
                                val fracStartRel = if (orientation == PiePreviewOrientation.BOTTOM_EDGE) {
                                    seekCenter - halfSpan + trackMarginDeg
                                } else {
                                    seekCenter + halfSpan - trackMarginDeg
                                }
                                val fracEndRel = if (orientation == PiePreviewOrientation.BOTTOM_EDGE) {
                                    seekCenter + halfSpan - trackMarginDeg
                                } else {
                                    seekCenter - halfSpan + trackMarginDeg
                                }
                                fun applySeek(rel: Float) {
                                    previewSeekFraction = ((rel - fracStartRel) / (fracEndRel - fracStartRel)).coerceIn(0.03f, 0.98f)
                                    isScrubbingPreviewSeek = true
                                }
                                down.consume()
                                applySeek(downRel)
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    change.consume()
                                    applySeek(polarAt(change.position).second)
                                }
                                return@awaitEachGesture
                            }
                        }

                        // B. Direct drag + tap scrubbing on curved outer sliders (1-band full-circle, 2-band, or 3-band)
                        if (openExp == null &&
                            metrics.hasSliders &&
                            downDist in (metrics.sliderInnerR - 8f * metrics.unitPx)..(metrics.sliderOuterR + 12f * metrics.unitPx)
                        ) {
                            val layouts = PieMenuGeometry.computeSliderBandLayouts(
                                top = config.topSlider,
                                middle = config.middleSlider,
                                bottom = config.bottomSlider,
                                fillLeftToRight = orientation == PiePreviewOrientation.BOTTOM_EDGE
                            )
                            val pickedBand = PieMenuGeometry.pickSliderBand(layouts, downRel)
                            if (pickedBand != null) {
                                val slot = when (pickedBand.slot) {
                                    PieMenuGeometry.SliderBandSlot.TOP -> PreviewSliderSlot.TOP
                                    PieMenuGeometry.SliderBandSlot.MIDDLE -> PreviewSliderSlot.MIDDLE
                                    PieMenuGeometry.SliderBandSlot.BOTTOM -> PreviewSliderSlot.BOTTOM
                                }
                                fun applySlider(rel: Float) {
                                    val span = (pickedBand.endRel - pickedBand.startRel).takeIf { abs(it) > 0.1f } ?: 1f
                                    val frac = ((rel - pickedBand.startRel) / span).coerceIn(0f, 1f)
                                    when (slot) {
                                        PreviewSliderSlot.TOP -> topSliderVal = frac
                                        PreviewSliderSlot.MIDDLE -> middleSliderVal = frac
                                        PreviewSliderSlot.BOTTOM -> bottomSliderVal = frac
                                    }
                                    activeSliderSlot = slot
                                    highlightedOuterRingIdx = -1
                                }
                                down.consume()
                                applySlider(downRel)
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    change.consume()
                                    applySlider(polarAt(change.position).second)
                                }
                                return@awaitEachGesture
                            }
                        }

                        // C. Non-slider touches: wait for clean tap so vertical scrolling is never intercepted
                        val up = waitForUpOrCancellation() ?: return@awaitEachGesture
                        val (dist, relDeg) = polarAt(up.position)

                        // 1. Tap center hub -> collapse expanded menu OR replay open motion animation
                        if (dist <= metrics.innerR * 0.92f) {
                            if (activeExpansion != null) {
                                userCollapsedSliceIdx = safeSliceIdx
                                isScrubbingPreviewSeek = false
                            } else {
                                manualReplayTrigger++
                            }
                            return@awaitEachGesture
                        }

                        // 2. If a Ring or Module is expanded, handle tapping its outer fan or collapsing
                        if (openExp != null) {
                            val parentCenterRel = computeSliceCenterRel(config, activeTheme == PieThemeId.SOLID, openExp.sliceIndex)
                            val fanInner = metrics.outerR + 14f * metrics.unitPx
                            val fanOuter = fanInner + 74f * metrics.unitPx
                            if (dist in fanInner..fanOuter) {
                                val (startRel, perTile, gapDeg) = computePreviewFanLayout(
                                    count = openExp.itemCount,
                                    centerRelInput = parentCenterRel,
                                    isSolidMerged = activeTheme == PieThemeId.SOLID,
                                    sliceGapDp = cust.sliceGapDp
                                )
                                val idx = ((relDeg - startRel) / (perTile + gapDeg)).toInt()
                                if (idx in 0 until openExp.itemCount) {
                                    highlightedSubIdx = idx
                                    isScrubbingPreviewSeek = false
                                    return@awaitEachGesture
                                }
                            }
                            // Tapping parent slice or empty backdrop collapses back to full pie
                            userCollapsedSliceIdx = safeSliceIdx
                            isScrubbingPreviewSeek = false
                            return@awaitEachGesture
                        }

                        // 3. Tap on Outer Ring buttons
                        if (activeOuterRing != null && dist in (metrics.outerRingInnerR - 4f * metrics.unitPx)..(metrics.outerRingOuterR + 6f * metrics.unitPx)) {
                            val totalSpan = PieMenuGeometry.computeTotalSpanDeg(config.slices.size, config.look.fillTheEdge)
                            val startRel = -totalSpan / 2f
                            val step = totalSpan / activeOuterRing.items.size
                            val idx = ((relDeg - startRel) / step).toInt()
                            if (idx in activeOuterRing.items.indices) {
                                highlightedOuterRingIdx = idx
                                activeSliderSlot = null
                                return@awaitEachGesture
                            }
                        }

                        // 4. Tap on Main Pie slices
                        if (config.slices.isNotEmpty() && dist in (metrics.innerR * 0.85f)..(metrics.outerR + 14f * metrics.unitPx)) {
                            val totalSpan = PieMenuGeometry.computeTotalSpanDeg(config.slices.size, config.look.fillTheEdge)
                            val startRel = -totalSpan / 2f
                            val step = totalSpan / config.slices.size
                            val idx = ((relDeg - startRel) / step).toInt()
                            if (idx in config.slices.indices) {
                                activeSliderSlot = null
                                highlightedOuterRingIdx = -1
                                isScrubbingPreviewSeek = false
                                // Selecting an expandable slice clears any prior manual collapse so it expands immediately
                                userCollapsedSliceIdx = -1
                                localSliceHighlight = idx
                                onSliceTap?.invoke(idx)
                            }
                        }
                    }
                }
        ) {
            val nc = drawContext.canvas.nativeCanvas
            val slices = config.slices
            val isSolidMerged = activeTheme == PieThemeId.SOLID
            val rp = expansionProgress.coerceIn(0f, 1f)

            val metrics = computePreviewMetrics(
                width = size.width,
                height = size.height,
                density = density,
                config = config,
                cust = cust,
                orientation = orientation,
                compact = compact,
                zoomToHighlighted = zoomToHighlighted,
                highlightedIndex = safeSliceIdx,
                hasOuterRing = activeOuterRing != null,
                expansionProgress = rp,
                hasExpandedSeekBar = showNowPlayingSeek
            )

            val rawP = openAnim.value.coerceAtLeast(0.01f)
            val p = rawP.coerceIn(0f, 1f)
            val mainVisAlpha = (1f - rp).coerceIn(0f, 1f)

            // Optional backdrop dim scrim (matches PieOverlayView exactly!)
            if (cust.dimPercent > 0 && !compact) {
                val dimAlpha = ((cust.dimPercent / 100f) * 210f * p).toInt().coerceIn(0, 210)
                if (dimAlpha > 0) {
                    dimPaint.color = AndroidColor.argb(dimAlpha, 8, 5, 4)
                    nc.drawRect(0f, 0f, size.width, size.height, dimPaint)
                }
            }

            val motionScale = when (cust.motionStyle) {
                PieMotionStyle.SCALE -> 0.65f + 0.35f * rawP
                PieMotionStyle.GATHER -> 1.12f - 0.12f * p
                PieMotionStyle.FAN -> 0.85f + 0.15f * rawP
                PieMotionStyle.FADE -> 1f
                else -> 0.90f + 0.10f * rawP
            }

            val unitPx = metrics.unitPx
            val outerR = metrics.outerR * motionScale
            val innerR = metrics.innerR * motionScale
            val cx = metrics.cx
            val cy = metrics.cy

            val baseAlphaMul = if (cust.motionStyle == PieMotionStyle.FADE) p else 1f
            val mainAlphaMul = baseAlphaMul * mainVisAlpha
            val fanP = (p / 0.78f).coerceIn(0f, 1f)
            val sliderP = ((p - 0.58f) / 0.42f).coerceIn(0f, 1f)

            // Subtle ambient tonal glow or signature Neural Expressive iridescent aura behind the pie
            if (isNeuralExpressive) {
                PieMenuGeometry.drawNeuralAuraBackdrop(
                    canvas = nc,
                    cx = cx,
                    cy = cy,
                    outerR = outerR,
                    style = cust.colorStyle,
                    isDark = isDarkSurface,
                    alphaMul = baseAlphaMul,
                    phaseDeg = neuralPhase
                )
            } else {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.10f),
                            Color.Transparent
                        ),
                        center = Offset(metrics.cx, metrics.cy),
                        radius = metrics.outerR * 1.85f
                    ),
                    radius = metrics.outerR * 1.85f,
                    center = Offset(metrics.cx, metrics.cy)
                )
            }

            val colors = PieMenuGeometry.resolvePieColors(
                style = cust.colorStyle,
                accentColor = accent.toArgb(),
                onAccentColor = onAccent.toArgb(),
                surfaceColor = surface.toArgb(),
                onSurfaceColor = onSurface.toArgb(),
                idleAlphaMul = mainAlphaMul,
                activeAlphaMul = baseAlphaMul,
                theme = activeTheme
            )

            val bevelPaintOrNull: Paint? = if (cust.bevelEnabled) {
                borderPaint.apply {
                    shader = null
                    color = AndroidColor.argb((72 * mainAlphaMul).toInt().coerceIn(0, 255), 255, 255, 255)
                    strokeWidth = (1.15f * unitPx).coerceAtLeast(0.8f)
                }
            } else null

            slicePaint.shader = null
            hubPaint.shader = null
            sliderFillPaint.shader = null
            sliderTrackPaint.shader = null
            PieMenuGeometry.applyShadow(slicePaint, cust.shadowPercent, cust.shadowSoftnessPercent, unitPx, baseAlphaMul)
            PieMenuGeometry.applyShadow(hubPaint, cust.shadowPercent, cust.shadowSoftnessPercent, unitPx, mainAlphaMul)
            PieMenuGeometry.applyShadow(sliderFillPaint, cust.shadowPercent, cust.shadowSoftnessPercent, unitPx, mainAlphaMul)
            PieMenuGeometry.applyShadow(sliderTrackPaint, cust.shadowPercent, cust.shadowSoftnessPercent, unitPx, mainAlphaMul)

            fun relToCanvasCenter(relDeg: Float): Float = when (orientation) {
                PiePreviewOrientation.RIGHT_EDGE -> 180f - relDeg
                PiePreviewOrientation.BOTTOM_EDGE -> 270f + relDeg
            }

            fun relToCanvasStart(relStart: Float, sweep: Float): Float = when (orientation) {
                PiePreviewOrientation.RIGHT_EDGE -> 180f - (relStart + sweep)
                PiePreviewOrientation.BOTTOM_EDGE -> 270f + relStart
            }

            // 1. Optional Outer Ring (drawn behind the main fan, matching PieOverlayView!)
            if (activeOuterRing != null && mainAlphaMul > 0.02f && sliderP > 0.01f) {
                val orAlpha = mainAlphaMul * sliderP
                val orColors = PieMenuGeometry.resolvePieColors(
                    style = cust.colorStyle,
                    accentColor = accent.toArgb(),
                    onAccentColor = onAccent.toArgb(),
                    surfaceColor = surface.toArgb(),
                    onSurfaceColor = onSurface.toArgb(),
                    idleAlphaMul = orAlpha,
                    activeAlphaMul = orAlpha,
                    theme = activeTheme
                )
                val targetInner = outerR + 12f * unitPx
                val depth = 52f * unitPx
                val hiddenInner = (outerR - depth * 0.85f).coerceAtLeast(6f * unitPx)
                val curInner = hiddenInner + (targetInner - hiddenInner) * sliderP
                val curOuter = curInner + depth * (0.7f + 0.3f * sliderP)

                val orSpan = PieMenuGeometry.computeTotalSpanDeg(slices.size, config.look.fillTheEdge)
                val orGap = if (isSolidMerged) 0f else PieMenuGeometry.computeSliceGapDeg(false, cust.sliceGapDp).coerceAtMost(4.5f)
                val orPerSweep = ((orSpan / activeOuterRing.items.size) - orGap).coerceAtLeast(8f)
                val orStartRel = -orSpan / 2f
                val orCornerR = (cust.cornerRadiusDp.coerceAtMost(24) * unitPx).coerceAtLeast(4f * unitPx)
                val orEdgeCornerR = orCornerR * 1.45f
                val orIconSize = (cust.iconSizeDp * 0.86f * unitPx) * (0.4f + 0.6f * sliderP)

                if (isSolidMerged) {
                    val solidPath = PieMenuGeometry.buildRoundedAnnularSector(
                        cx = cx,
                        cy = cy,
                        innerR = curInner,
                        outerR = curOuter,
                        startAngleDeg = relToCanvasStart(orStartRel, orSpan),
                        sweepAngleDeg = orSpan,
                        cornerRadius = (orCornerR * 1.45f).coerceAtLeast(6f * unitPx)
                    )
                    slicePaint.color = orColors.idle
                    nc.drawPath(solidPath, slicePaint)
                    if (bevelPaintOrNull != null) nc.drawPath(solidPath, bevelPaintOrNull)
                }

                val orOrder = activeOuterRing.items.indices.sortedBy { if (it == highlightedOuterRingIdx) 1 else 0 }
                orOrder.forEach { idx ->
                    val item = activeOuterRing.items[idx]
                    val isHovered = idx == highlightedOuterRingIdx
                    val relStart = orStartRel + idx * (orPerSweep + orGap) + orGap / 2f
                    val relCenter = relStart + orPerSweep / 2f
                    val expandAng = if (isHovered) 1.5f else 0f
                    val effSweep = orPerSweep + expandAng * 2f
                    val effStart = relStart - expandAng
                    val effInner = if (isHovered) curInner - 2f * unitPx else curInner
                    val effOuter = if (isHovered) curOuter + 6f * unitPx else curOuter

                    if (!isSolidMerged || isHovered) {
                        val isEdgeAtStart = (orientation == PiePreviewOrientation.RIGHT_EDGE && idx == activeOuterRing.items.lastIndex) ||
                            (orientation == PiePreviewOrientation.BOTTOM_EDGE && idx == 0)
                        val isEdgeAtEnd = (orientation == PiePreviewOrientation.RIGHT_EDGE && idx == 0) ||
                            (orientation == PiePreviewOrientation.BOTTOM_EDGE && idx == activeOuterRing.items.lastIndex)
                        val path = PieMenuGeometry.buildRoundedAnnularSector(
                            cx = cx,
                            cy = cy,
                            innerR = effInner,
                            outerR = effOuter,
                            startAngleDeg = relToCanvasStart(effStart, effSweep),
                            sweepAngleDeg = effSweep,
                            cornerRadius = orCornerR,
                            startEdgeCornerRadius = if (isEdgeAtStart) orEdgeCornerR else orCornerR,
                            endEdgeCornerRadius = if (isEdgeAtEnd) orEdgeCornerR else orCornerR
                        )
                        if (isNeuralExpressive) {
                            PieMenuGeometry.drawNeuralStyledPath(
                                canvas = nc,
                                path = path,
                                fillPaint = slicePaint,
                                strokePaint = borderPaint,
                                cx = cx,
                                cy = cy,
                                innerR = effInner,
                                outerR = effOuter,
                                isActive = isHovered,
                                style = cust.colorStyle,
                                isDark = isDarkSurface,
                                alphaMul = orAlpha,
                                phaseDeg = neuralPhase,
                                unitPx = unitPx,
                                bevelEnabled = cust.bevelEnabled,
                                shadowPercent = cust.shadowPercent,
                                shadowSoftnessPercent = cust.shadowSoftnessPercent
                            )
                        } else {
                            slicePaint.color = if (isHovered) orColors.active else orColors.idle
                            nc.drawPath(path, slicePaint)
                            if (bevelPaintOrNull != null) nc.drawPath(path, bevelPaintOrNull)
                        }
                    }

                    val midR = (effInner + effOuter) * 0.5f
                    val rad = Math.toRadians(relToCanvasCenter(relCenter).toDouble())
                    PieCanvasIcons.drawSliceIcon(
                        context = context,
                        canvas = nc,
                        slice = item,
                        cx = cx + cos(rad).toFloat() * midR,
                        cy = cy + sin(rad).toFloat() * midR,
                        sizePx = orIconSize,
                        tintColor = if (isHovered) orColors.onActive else orColors.onIdle
                    )
                }
            }

            // 2. Curved Outer Sliders (Upper, Middle, Lower — exact PieOverlayView pill geometry!)
            if (metrics.hasSliders && mainAlphaMul > 0.02f && sliderP > 0.01f) {
                val sAlpha = mainAlphaMul * sliderP
                val sColors = PieMenuGeometry.resolvePieColors(
                    style = cust.colorStyle,
                    accentColor = accent.toArgb(),
                    onAccentColor = onAccent.toArgb(),
                    surfaceColor = surface.toArgb(),
                    onSurfaceColor = onSurface.toArgb(),
                    idleAlphaMul = sAlpha,
                    activeAlphaMul = sAlpha,
                    theme = activeTheme
                )
                val bandPx = cust.sliderBandThicknessDp.coerceIn(24, 56) * unitPx
                val targetSliderInner = if (activeOuterRing != null) {
                    outerR + 74f * unitPx
                } else {
                    outerR + 14.5f * unitPx
                }
                val hiddenSliderInner = (targetSliderInner - bandPx * 1.15f).coerceAtLeast(8f * unitPx)
                val sliderInnerR = hiddenSliderInner + (targetSliderInner - hiddenSliderInner) * sliderP
                val sliderOuterR = sliderInnerR + bandPx * (0.65f + 0.35f * sliderP)

                sliderTrackPaint.color = sColors.idle
                sliderFillPaint.color = sColors.active
                thumbPaint.color = sColors.active
                thumbPaint.strokeWidth = (3.4f * unitPx).coerceAtLeast(1.8f)
                dotPaint.color = sColors.active

                val sliderBevel: Paint? = if (isNeuralExpressive) {
                    sliderFillPaint.shader = PieMenuGeometry.createNeuralActiveShader(cx, cy, cust.colorStyle, isDarkSurface, sAlpha, neuralPhase)
                    sliderTrackPaint.shader = PieMenuGeometry.createNeuralIdleShader(cx, cy, sliderInnerR, sliderOuterR, cust.colorStyle, isDarkSurface, sAlpha)
                    thumbPaint.shader = PieMenuGeometry.createNeuralActiveShader(cx, cy, cust.colorStyle, isDarkSurface, sAlpha, neuralPhase)
                    PieMenuGeometry.applyNeuralShadow(sliderFillPaint, cust.shadowPercent, cust.shadowSoftnessPercent, unitPx, isActive = true, isDark = isDarkSurface, alphaMul = sAlpha)
                    PieMenuGeometry.applyNeuralShadow(sliderTrackPaint, cust.shadowPercent, cust.shadowSoftnessPercent, unitPx, isActive = false, isDark = isDarkSurface, alphaMul = sAlpha)
                    borderPaint.apply {
                        shader = PieMenuGeometry.createNeuralRimShader(cx, cy, cust.colorStyle, isDarkSurface, isActive = false, alphaMul = sAlpha, phaseDeg = neuralPhase)
                        strokeWidth = (1.25f * unitPx).coerceAtLeast(0.9f)
                    }
                } else bevelPaintOrNull

                val sliderLayouts = PieMenuGeometry.computeSliderBandLayouts(
                    top = config.topSlider,
                    middle = config.middleSlider,
                    bottom = config.bottomSlider,
                    fillLeftToRight = orientation == PiePreviewOrientation.BOTTOM_EDGE
                )
                sliderLayouts.forEach { band ->
                    val frac = when (band.slot) {
                        PieMenuGeometry.SliderBandSlot.TOP -> topSliderVal
                        PieMenuGeometry.SliderBandSlot.MIDDLE -> middleSliderVal
                        PieMenuGeometry.SliderBandSlot.BOTTOM -> bottomSliderVal
                    }
                    PieMenuGeometry.drawSingleCurvedSlider(
                        canvas = nc,
                        cx = cx,
                        cy = cy,
                        innerR = sliderInnerR,
                        outerR = sliderOuterR,
                        kind = band.kind,
                        fraction = frac,
                        startRel = band.startRel,
                        endRel = band.endRel,
                        unitPx = unitPx,
                        fillPaint = sliderFillPaint,
                        trackPaint = sliderTrackPaint,
                        thumbPaint = thumbPaint,
                        dotPaint = dotPaint,
                        bevelPaint = sliderBevel,
                        activeIconTint = sColors.onActive,
                        idleIconTint = sColors.onIdle,
                        relToCanvasCenter = ::relToCanvasCenter
                    )
                }
                sliderFillPaint.shader = null
                sliderTrackPaint.shader = null
                thumbPaint.shader = null
                borderPaint.shader = null
            }

            // 3. Main Pie Slices (exact PieOverlayView rendering + motion choreography!)
            val activeIdx = if (effectiveExpansion != null && rp > 0.01f) effectiveExpansion.sliceIndex else safeSliceIdx
            val selSpring = selectionAnim.value
            val isExpandingNow = effectiveExpansion != null && rp > 0.01f

            if (slices.isNotEmpty()) {
                val fanFrac = when (cust.motionStyle) {
                    PieMotionStyle.FAN -> 0.14f + 0.86f * fanP
                    PieMotionStyle.SWEEP -> 0.20f + 0.80f * fanP
                    else -> 1f
                }
                val totalSpan = PieMenuGeometry.computeTotalSpanDeg(slices.size, config.look.fillTheEdge) * fanFrac
                val gapDeg = PieMenuGeometry.computeSliceGapDeg(isSolidMerged, cust.sliceGapDp)
                val sliceSweep = ((totalSpan / slices.size) - gapDeg).coerceAtLeast(6f)
                val startRel = -totalSpan / 2f
                val cornerR = cust.cornerRadiusDp * unitPx * (0.4f + 0.6f * fanP)
                val iconSizePx = cust.iconSizeDp * unitPx

                // Solid merged half-ring base
                if (isSolidMerged && mainAlphaMul > 0.02f && fanP > 0.02f) {
                    val baseInner = if (cust.motionStyle == PieMotionStyle.FAN) innerR * (0.45f + 0.55f * fanP) else innerR
                    val baseGrow = if (cust.motionStyle == PieMotionStyle.FAN) 0.38f + 0.62f * fanP else 1f
                    val baseOuter = baseInner + (outerR - innerR) * baseGrow
                    val solidPath = PieMenuGeometry.buildRoundedAnnularSector(
                        cx = cx,
                        cy = cy,
                        innerR = baseInner,
                        outerR = baseOuter,
                        startAngleDeg = relToCanvasStart(startRel, totalSpan),
                        sweepAngleDeg = totalSpan,
                        cornerRadius = cornerR * 1.7f
                    )
                    slicePaint.color = colors.idle
                    nc.drawPath(solidPath, slicePaint)
                    if (bevelPaintOrNull != null) nc.drawPath(solidPath, bevelPaintOrNull)
                }

                val drawOrder = slices.indices.sortedBy { if (it == activeIdx) 1 else 0 }
                val midIndex = (slices.size - 1) / 2f

                drawOrder.forEach { index ->
                    val slice = slices[index]
                    val isHighlighted = index == activeIdx && activeSliderSlot == null && highlightedOuterRingIdx < 0
                    if (!isHighlighted && mainAlphaMul <= 0.02f) return@forEach

                    val sliceP = when (cust.motionStyle) {
                        PieMotionStyle.RIPPLE -> {
                            val distFromMid = abs(index - midIndex) / midIndex.coerceAtLeast(1f)
                            ((fanP - distFromMid * 0.30f) / 0.70f).coerceIn(0f, 1f)
                        }
                        PieMotionStyle.CASCADE -> {
                            val order = index.toFloat() / (slices.size - 1).coerceAtLeast(1)
                            ((fanP - order * 0.35f) / 0.65f).coerceIn(0f, 1f)
                        }
                        PieMotionStyle.FLIP -> {
                            val order = index.toFloat() / (slices.size - 1).coerceAtLeast(1)
                            ((fanP - order * 0.22f) / 0.78f).coerceIn(0f, 1f)
                        }
                        else -> fanP
                    }
                    if (sliceP <= 0.02f) return@forEach

                    val itemSel = if (isHighlighted) selSpring else 0f
                    val neighborNudge = if (!isSolidMerged && activeIdx >= 0 && !isExpandingNow && !isHighlighted && activeSliderSlot == null && highlightedOuterRingIdx < 0) {
                        (if (index < activeIdx) -2.4f else 2.4f) * selSpring
                    } else 0f

                    val baseRelStart = startRel + index * (sliceSweep + gapDeg) + gapDeg / 2f
                    val relCenter = baseRelStart + sliceSweep / 2f + neighborNudge
                    val expandAng = when {
                        isHighlighted && isExpandingNow -> 1.9f * itemSel + 5.0f * rp
                        else -> 1.9f * itemSel
                    }
                    val flipScale = if (cust.motionStyle == PieMotionStyle.FLIP) (0.25f + 0.75f * sliceP) else 1f
                    val effSweep = (sliceSweep + expandAng * 2f) * flipScale
                    val relStart = relCenter - effSweep / 2f
                    val canvasStart = relToCanvasStart(relStart, effSweep)

                    val gatherOffset = if (cust.motionStyle == PieMotionStyle.GATHER) (1f - sliceP) * 24f * unitPx else 0f
                    val radialGrow = when (cust.motionStyle) {
                        PieMotionStyle.FAN -> 0.38f + 0.62f * sliceP
                        PieMotionStyle.RIPPLE, PieMotionStyle.CASCADE -> 0.72f + 0.28f * sliceP
                        else -> 1f
                    }

                    val activeInwardPull = 2.5f * unitPx * itemSel
                    val baseInner = when {
                        isHighlighted && isExpandingNow -> (innerR - 4f * unitPx * rp) + gatherOffset
                        cust.motionStyle == PieMotionStyle.FAN -> innerR * (0.45f + 0.55f * sliceP)
                        else -> innerR + gatherOffset
                    }
                    val effInnerR = (baseInner - activeInwardPull).coerceAtLeast(8f * unitPx)
                    val highlightOutward = when {
                        isHighlighted && isExpandingNow -> 11.5f * unitPx * itemSel + 4f * unitPx * rp
                        else -> 11.5f * unitPx * itemSel
                    }
                    val effOuterR = effInnerR + ((outerR + highlightOutward) - baseInner) * radialGrow

                    if (!isSolidMerged || isHighlighted) {
                        val edgeCornerR = cornerR * 2.0f
                        val isEdgeAtStart = when (orientation) {
                            PiePreviewOrientation.RIGHT_EDGE -> index == slices.lastIndex
                            PiePreviewOrientation.BOTTOM_EDGE -> index == 0
                        }
                        val isEdgeAtEnd = when (orientation) {
                            PiePreviewOrientation.RIGHT_EDGE -> index == 0
                            PiePreviewOrientation.BOTTOM_EDGE -> index == slices.lastIndex
                        }
                        val path = PieMenuGeometry.buildRoundedAnnularSector(
                            cx = cx,
                            cy = cy,
                            innerR = effInnerR,
                            outerR = effOuterR,
                            startAngleDeg = canvasStart,
                            sweepAngleDeg = effSweep,
                            cornerRadius = cornerR,
                            startEdgeCornerRadius = if (isEdgeAtStart) edgeCornerR else cornerR,
                            endEdgeCornerRadius = if (isEdgeAtEnd) edgeCornerR else cornerR
                        )
                        if (isNeuralExpressive) {
                            PieMenuGeometry.drawNeuralStyledPath(
                                canvas = nc,
                                path = path,
                                fillPaint = slicePaint,
                                strokePaint = borderPaint,
                                cx = cx,
                                cy = cy,
                                innerR = effInnerR,
                                outerR = effOuterR,
                                isActive = isHighlighted,
                                style = cust.colorStyle,
                                isDark = isDarkSurface,
                                alphaMul = if (isHighlighted) baseAlphaMul else mainAlphaMul,
                                phaseDeg = neuralPhase,
                                unitPx = unitPx,
                                bevelEnabled = cust.bevelEnabled,
                                shadowPercent = cust.shadowPercent,
                                shadowSoftnessPercent = cust.shadowSoftnessPercent
                            )
                        } else {
                            slicePaint.color = if (isHighlighted) colors.active else colors.idle
                            nc.drawPath(path, slicePaint)

                            if (cust.bevelEnabled) {
                                borderPaint.color = AndroidColor.argb(
                                    (72 * if (isHighlighted) 1f else mainAlphaMul).toInt().coerceIn(0, 255),
                                    255, 255, 255
                                )
                                borderPaint.strokeWidth = (1.15f * unitPx).coerceAtLeast(0.8f)
                                nc.drawPath(path, borderPaint)
                            }
                        }
                    }

                    val midR = PieMenuGeometry.centroidRadius(effInnerR, effOuterR, effSweep)
                    val canvasCenterDeg = relToCanvasCenter(relCenter)
                    val rad = Math.toRadians(canvasCenterDeg.toDouble())
                    val ix = cx + cos(rad).toFloat() * midR
                    val iy = cy + sin(rad).toFloat() * midR
                    val iconTint = if (isHighlighted) colors.onActive else colors.onIdle
                    val ringIconKey = if (slice.kind == SliceKind.RING) {
                        config.rings.firstOrNull { it.id == slice.ringId }?.iconKey
                    } else null
                    val effIconPx = (iconSizePx * (0.25f + 0.75f * sliceP) * (1f + 0.14f * itemSel))
                        .coerceAtLeast(if (compact) 7.dp.toPx() else 10.dp.toPx())

                    // Show album art on Now Playing slice when cover mode is enabled and artwork is available
                    val npMod = effectiveExpansion as? PreviewExpansion.Module
                    val npArt = if (
                        slice.kind == SliceKind.MODULE &&
                        slice.module == ModuleType.NOW_PLAYING &&
                        config.nowPlaying.sliceMode == NowPlayingSliceMode.COVER
                    ) npMod?.nowPlaying?.artwork else null

                    if (npArt != null) {
                        PieCanvasIcons.drawBitmapClippedRoundedRect(
                            canvas = nc,
                            bitmap = npArt,
                            cx = ix,
                            cy = iy,
                            size = effIconPx * 1.15f,
                            cornerRadius = 6f * unitPx,
                            alpha = (255 * if (isHighlighted) 1f else mainAlphaMul).toInt()
                        )
                    } else {
                        PieCanvasIcons.drawSliceIcon(
                            context = context,
                            canvas = nc,
                            slice = slice,
                            cx = ix,
                            cy = iy,
                            sizePx = effIconPx,
                            tintColor = iconTint,
                            ringIconKey = ringIconKey
                        )
                    }

                    // Crisp outward radial chevron on RING & MODULE slices when unexpanded (matching PieOverlayView!)
                    if ((slice.kind == SliceKind.RING || slice.kind == SliceKind.MODULE) && (!isExpandingNow || !isHighlighted)) {
                        val indR = effOuterR - 11f * unitPx
                        val chevAlpha = (205 * if (isHighlighted) (1f - rp) else mainAlphaMul).toInt().coerceIn(0, 255)
                        if (chevAlpha > 6) {
                            PieMenuGeometry.drawOutwardChevron(
                                canvas = nc,
                                cx = cx,
                                cy = cy,
                                radius = indR,
                                canvasDeg = canvasCenterDeg,
                                color = iconTint,
                                alpha = chevAlpha,
                                unitPx = unitPx
                            )
                        }
                    }
                }
            }

            // 4. Center Hub (shows Center of the pie by default; swaps to selected label when Show label in center is on!)
            val npExpanded = (effectiveExpansion as? PreviewExpansion.Module)
                ?.takeIf { it.moduleType == ModuleType.NOW_PLAYING }
            val showCenterAlbumArt = npExpanded != null &&
                config.nowPlaying.coverMode == NowPlayingCoverMode.IN_CENTER &&
                rp > 0.05f
            val activeHubLabel = if (config.look.showLabelInCenter && !showCenterAlbumArt) {
                tooltipLabel ?: if (compact) config.slices.getOrNull(safeSliceIdx)?.label else null
            } else null
            val showLabelInHub = !activeHubLabel.isNullOrBlank()
            val hubAlphaMul = if (showLabelInHub) maxOf(mainAlphaMul, rp * baseAlphaMul) else mainAlphaMul

            if (hubAlphaMul > 0.02f || showCenterAlbumArt) {
                val hubR = ((innerR - 6.5f * unitPx) * (0.4f + 0.6f * fanP)).coerceAtLeast(14f * unitPx)
                if (hubAlphaMul > 0.02f && !showCenterAlbumArt) {
                    val hubColors = if (showLabelInHub && rp > 0.02f) {
                        PieMenuGeometry.resolvePieColors(
                            style = cust.colorStyle,
                            accentColor = accent.toArgb(),
                            onAccentColor = onAccent.toArgb(),
                            surfaceColor = surface.toArgb(),
                            onSurfaceColor = onSurface.toArgb(),
                            idleAlphaMul = hubAlphaMul,
                            activeAlphaMul = hubAlphaMul,
                            theme = activeTheme
                        )
                    } else colors
                    if (isNeuralExpressive) {
                        PieMenuGeometry.drawNeuralStyledHub(
                            canvas = nc,
                            cx = cx,
                            cy = cy,
                            hubR = hubR,
                            hubPaint = hubPaint,
                            strokePaint = borderPaint,
                            style = cust.colorStyle,
                            isDark = isDarkSurface,
                            alphaMul = hubAlphaMul,
                            phaseDeg = neuralPhase,
                            unitPx = unitPx,
                            bevelEnabled = cust.bevelEnabled,
                            shadowPercent = cust.shadowPercent,
                            shadowSoftnessPercent = cust.shadowSoftnessPercent
                        )
                    } else {
                        PieMenuGeometry.applyShadow(hubPaint, cust.shadowPercent, cust.shadowSoftnessPercent, unitPx, hubAlphaMul)
                        hubPaint.color = hubColors.idle
                        nc.drawCircle(cx, cy, hubR, hubPaint)
                        if (cust.bevelEnabled) {
                            borderPaint.color = AndroidColor.argb((72 * hubAlphaMul).toInt().coerceIn(0, 255), 255, 255, 255)
                            borderPaint.strokeWidth = (1.15f * unitPx).coerceAtLeast(0.8f)
                            nc.drawCircle(cx, cy, hubR, borderPaint)
                        }
                    }

                    if (showLabelInHub) {
                        val isBottom = orientation == PiePreviewOrientation.BOTTOM_EDGE
                        val tx = if (isBottom) cx else cx - hubR * 0.48f
                        PieMenuGeometry.drawCenterHubLabel(
                            canvas = nc,
                            textPaint = textPaint,
                            label = activeHubLabel!!,
                            cy = cy,
                            hubR = hubR,
                            tx = tx,
                            isBottomEdge = isBottom,
                            maxTextWidth = if (isBottom) hubR * 1.46f else hubR * 0.84f,
                            color = hubColors.onIdle,
                            alphaMul = hubAlphaMul * fanP,
                            minTextSizePx = if (compact) 6.dp.toPx() else 7.5.dp.toPx(),
                            maxTextSizePx = if (compact) 11.dp.toPx() else 17.dp.toPx(),
                            allowTwoLines = !compact && hubR >= 20.dp.toPx()
                        )
                    } else if (config.look.centerMode != PieCenterMode.EMPTY) {
                        val now = Date()
                        val (primaryTxt, secondaryTxt) = when (config.look.centerMode) {
                            PieCenterMode.CLOCK -> timeFormat.format(now) to dateFormat.format(now)
                            PieCenterMode.DATE_BATTERY -> "$batteryPercent%" to dateFormat.format(now)
                            PieCenterMode.DATE -> dayFormat.format(now) to monthDayFormat.format(now)
                            PieCenterMode.EMPTY -> "" to ""
                        }

                        val primarySize = (hubR * 0.295f).coerceIn(7.dp.toPx(), 19.dp.toPx())
                        val secondarySize = (hubR * 0.185f).coerceIn(5.5.dp.toPx(), 12.dp.toPx())
                        val showSecondary = !compact && hubR >= 22.dp.toPx()

                        val tx = if (orientation == PiePreviewOrientation.RIGHT_EDGE) cx - hubR * 0.48f else cx
                        val primaryY = if (orientation == PiePreviewOrientation.RIGHT_EDGE) {
                            if (showSecondary) cy + primarySize * 0.05f else cy + primarySize * 0.35f
                        } else {
                            if (showSecondary) cy - hubR * 0.46f else cy - hubR * 0.32f
                        }
                        val secondaryY = primaryY + primarySize * 0.92f

                        textPaint.color = hubColors.onIdle
                        textPaint.alpha = (255 * hubAlphaMul * fanP).toInt().coerceIn(0, 255)
                        textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                        textPaint.textSize = primarySize
                        nc.drawText(primaryTxt, tx, primaryY, textPaint)

                        if (showSecondary) {
                            textPaint.alpha = (185 * hubAlphaMul * fanP).toInt().coerceIn(0, 255)
                            textPaint.typeface = Typeface.DEFAULT
                            textPaint.textSize = secondarySize
                            nc.drawText(secondaryTxt, tx, secondaryY, textPaint)
                        }
                    }
                }

                // Now Playing expanded center cover badge when Cover = In the center
                if (showCenterAlbumArt) {
                    val coverR = (innerR - 4f * unitPx).coerceAtLeast(16f * unitPx)
                    val art = npExpanded?.nowPlaying?.artwork
                    if (art != null) {
                        PieCanvasIcons.drawBitmapClippedCircle(
                            canvas = nc,
                            bitmap = art,
                            cx = cx,
                            cy = cy,
                            radius = coverR,
                            alpha = (255 * rp).toInt().coerceIn(0, 255)
                        )
                    } else {
                        val coverColors = PieMenuGeometry.resolvePieColors(
                            style = cust.colorStyle,
                            accentColor = accent.toArgb(),
                            onAccentColor = onAccent.toArgb(),
                            surfaceColor = surface.toArgb(),
                            onSurfaceColor = onSurface.toArgb(),
                            idleAlphaMul = rp,
                            activeAlphaMul = rp,
                            theme = activeTheme
                        )
                        if (isNeuralExpressive) {
                            PieMenuGeometry.drawNeuralStyledHub(
                                canvas = nc,
                                cx = cx,
                                cy = cy,
                                hubR = coverR,
                                hubPaint = hubPaint,
                                strokePaint = borderPaint,
                                style = cust.colorStyle,
                                isDark = isDarkSurface,
                                alphaMul = rp,
                                phaseDeg = neuralPhase,
                                unitPx = unitPx,
                                bevelEnabled = cust.bevelEnabled,
                                shadowPercent = cust.shadowPercent,
                                shadowSoftnessPercent = cust.shadowSoftnessPercent
                            )
                        } else {
                            hubPaint.color = coverColors.idle
                            nc.drawCircle(cx, cy, coverR, hubPaint)
                        }
                        val iconCx = if (orientation == PiePreviewOrientation.RIGHT_EDGE) cx - coverR * 0.46f else cx
                        val iconCy = if (orientation == PiePreviewOrientation.RIGHT_EDGE) cy else cy - coverR * 0.46f
                        PieCanvasIcons.drawMaterialIcon(
                            canvas = nc,
                            vector = PieneIcons.Disc,
                            cx = iconCx,
                            cy = iconCy,
                            sizePx = (coverR * 0.56f).coerceIn(12.dp.toPx(), 26.dp.toPx()),
                            tintColor = coverColors.onIdle
                        )
                    }
                }
            }

            // 5. Expanded Outer Fan for RING & MODULE slices (exact PieOverlayView look & feel!)
            if (effectiveExpansion != null && rp > 0.01f && effectiveExpansion.itemCount > 0) {
                val fanColors = PieMenuGeometry.resolvePieColors(
                    style = cust.colorStyle,
                    accentColor = accent.toArgb(),
                    onAccentColor = onAccent.toArgb(),
                    surfaceColor = surface.toArgb(),
                    onSurfaceColor = onSurface.toArgb(),
                    idleAlphaMul = rp,
                    activeAlphaMul = rp,
                    theme = activeTheme
                )
                PieMenuGeometry.applyShadow(slicePaint, cust.shadowPercent, cust.shadowSoftnessPercent, unitPx, rp)
                val baseInner = outerR + 20f * unitPx
                val tileDepth = 56f * unitPx
                val animInner = baseInner - (1f - rp) * 14f * unitPx
                val animOuter = animInner + tileDepth * (0.75f + 0.25f * rp)
                val parentCenterRel = computeSliceCenterRel(config, isSolidMerged, effectiveExpansion.sliceIndex)
                val (fanStartRel, perTile, fanGap) = computePreviewFanLayout(
                    count = effectiveExpansion.itemCount,
                    centerRelInput = parentCenterRel,
                    isSolidMerged = isSolidMerged,
                    sliceGapDp = cust.sliceGapDp
                )
                val fanCornerR = (cust.cornerRadiusDp.coerceAtMost(24) * unitPx).coerceAtLeast(4f * unitPx)
                val fanEdgeCornerR = fanCornerR * 1.45f
                val totalFanSpan = effectiveExpansion.itemCount * perTile + (effectiveExpansion.itemCount - 1) * fanGap
                val subSpring = subSelectionAnim.value

                if (isSolidMerged) {
                    val solidPath = PieMenuGeometry.buildRoundedAnnularSector(
                        cx = cx,
                        cy = cy,
                        innerR = animInner,
                        outerR = animOuter,
                        startAngleDeg = relToCanvasStart(fanStartRel, totalFanSpan),
                        sweepAngleDeg = totalFanSpan,
                        cornerRadius = (fanCornerR * 1.45f).coerceAtLeast(6f * unitPx)
                    )
                    slicePaint.color = fanColors.idle
                    nc.drawPath(solidPath, slicePaint)
                    if (cust.bevelEnabled) {
                        borderPaint.color = AndroidColor.argb((72 * rp).toInt().coerceIn(0, 255), 255, 255, 255)
                        borderPaint.strokeWidth = (1.15f * unitPx).coerceAtLeast(0.8f)
                        nc.drawPath(solidPath, borderPaint)
                    }
                }

                val subOrder = (0 until effectiveExpansion.itemCount).sortedBy { if (it == effectiveSubIdx) 1 else 0 }
                subOrder.forEach { idx ->
                    val isSubActive = idx == effectiveSubIdx
                    val subItemSpring = if (isSubActive) subSpring else 0f
                    val subNudge = if (!isSolidMerged && effectiveSubIdx >= 0 && !isSubActive) {
                        (if (idx < effectiveSubIdx) -2.0f else 2.0f) * subSpring
                    } else 0f
                    val baseStart = fanStartRel + idx * (perTile + fanGap)
                    val relCenter = baseStart + perTile / 2f + subNudge
                    val sweep = perTile + 3.4f * subItemSpring
                    val effInner = animInner - 2.0f * unitPx * subItemSpring
                    val effOuter = animOuter + 9.0f * unitPx * subItemSpring

                    if (!isSolidMerged || isSubActive) {
                        val lastIdx = effectiveExpansion.itemCount - 1
                        val isEdgeAtStart = (orientation == PiePreviewOrientation.RIGHT_EDGE && idx == lastIdx) ||
                            (orientation == PiePreviewOrientation.BOTTOM_EDGE && idx == 0)
                        val isEdgeAtEnd = (orientation == PiePreviewOrientation.RIGHT_EDGE && idx == 0) ||
                            (orientation == PiePreviewOrientation.BOTTOM_EDGE && idx == lastIdx)
                        val path = PieMenuGeometry.buildRoundedAnnularSector(
                            cx = cx,
                            cy = cy,
                            innerR = effInner,
                            outerR = effOuter,
                            startAngleDeg = relToCanvasStart(relCenter - sweep / 2f, sweep),
                            sweepAngleDeg = sweep,
                            cornerRadius = fanCornerR,
                            startEdgeCornerRadius = if (isEdgeAtStart) fanEdgeCornerR else fanCornerR,
                            endEdgeCornerRadius = if (isEdgeAtEnd) fanEdgeCornerR else fanCornerR
                        )
                        if (isNeuralExpressive) {
                            PieMenuGeometry.drawNeuralStyledPath(
                                canvas = nc,
                                path = path,
                                fillPaint = slicePaint,
                                strokePaint = borderPaint,
                                cx = cx,
                                cy = cy,
                                innerR = effInner,
                                outerR = effOuter,
                                isActive = isSubActive,
                                style = cust.colorStyle,
                                isDark = isDarkSurface,
                                alphaMul = rp,
                                phaseDeg = neuralPhase,
                                unitPx = unitPx,
                                bevelEnabled = cust.bevelEnabled,
                                shadowPercent = cust.shadowPercent,
                                shadowSoftnessPercent = cust.shadowSoftnessPercent
                            )
                        } else {
                            slicePaint.color = if (isSubActive) fanColors.active else fanColors.idle
                            nc.drawPath(path, slicePaint)
                            if (cust.bevelEnabled) {
                                borderPaint.color = AndroidColor.argb((72 * rp).toInt().coerceIn(0, 255), 255, 255, 255)
                                borderPaint.strokeWidth = (1.15f * unitPx).coerceAtLeast(0.8f)
                                nc.drawPath(path, borderPaint)
                            }
                        }
                    }

                    val midR = PieMenuGeometry.centroidRadius(effInner, effOuter, sweep)
                    val canvasCenterDeg = relToCanvasCenter(relCenter)
                    val rad = Math.toRadians(canvasCenterDeg.toDouble())
                    val ix = cx + cos(rad).toFloat() * midR
                    val iy = cy + sin(rad).toFloat() * midR
                    val tint = if (isSubActive) fanColors.onActive else fanColors.onIdle
                    val iconPx = ((cust.iconSizeDp * 0.94f + 4f * subItemSpring) * unitPx).coerceAtLeast(11.dp.toPx())

                    when (effectiveExpansion) {
                        is PreviewExpansion.Ring -> {
                            PieCanvasIcons.drawSliceIcon(
                                context = context,
                                canvas = nc,
                                slice = effectiveExpansion.ring.items[idx],
                                cx = ix,
                                cy = iy,
                                sizePx = iconPx,
                                tintColor = tint
                            )
                        }
                        is PreviewExpansion.Module -> {
                            val node = effectiveExpansion.nodes[idx]
                            PieCanvasIcons.drawRadialModuleIcon(
                                context = context,
                                canvas = nc,
                                node = node,
                                cx = ix,
                                cy = iy,
                                sizePx = iconPx,
                                tintColor = tint
                            )
                            // Draw outward chevron on Level-1 nodes that have Level-2 sub-actions (e.g. Calendar events)
                            if (node.subNodes.isNotEmpty()) {
                                PieMenuGeometry.drawOutwardChevron(
                                    canvas = nc,
                                    cx = cx,
                                    cy = cy,
                                    radius = effOuter - 8.5f * unitPx,
                                    canvasDeg = canvasCenterDeg,
                                    color = tint,
                                    alpha = (210 * rp).toInt().coerceIn(0, 255),
                                    unitPx = unitPx
                                )
                            }
                        }
                    }
                }

                // 6. Now Playing curved outer Seek Bar (Wavy animated or Straight, matching PieOverlayView!)
                if (effectiveExpansion is PreviewExpansion.Module &&
                    effectiveExpansion.moduleType == ModuleType.NOW_PLAYING &&
                    config.nowPlaying.seekStyle != NowPlayingSeekStyle.OFF
                ) {
                    val seekInnerR = outerR + 95f * unitPx - (1f - rp) * 12f * unitPx
                    val seekOuterR = seekInnerR + 36f * unitPx
                    val seekMidR = (seekInnerR + seekOuterR) * 0.5f
                    val seekCenter = parentCenterRel.coerceIn(-40f, 40f)
                    val halfSpan = 42f
                    val seekStartRel = seekCenter - halfSpan
                    val seekSweep = halfSpan * 2f
                    val seekCanvasStart = relToCanvasStart(seekStartRel, seekSweep)

                    val trackPath = PieMenuGeometry.buildSliderSegmentPath(
                        cx = cx,
                        cy = cy,
                        innerR = seekInnerR,
                        outerR = seekOuterR,
                        fromDeg = seekCanvasStart,
                        toDeg = seekCanvasStart + seekSweep,
                        pillAtFrom = true,
                        pillAtTo = true,
                        unitPx = unitPx
                    )
                    if (isNeuralExpressive) {
                        PieMenuGeometry.drawNeuralStyledPath(
                            canvas = nc,
                            path = trackPath,
                            fillPaint = sliderTrackPaint,
                            strokePaint = borderPaint,
                            cx = cx,
                            cy = cy,
                            innerR = seekInnerR,
                            outerR = seekOuterR,
                            isActive = false,
                            style = cust.colorStyle,
                            isDark = isDarkSurface,
                            alphaMul = rp,
                            phaseDeg = neuralPhase,
                            unitPx = unitPx,
                            bevelEnabled = cust.bevelEnabled,
                            shadowPercent = cust.shadowPercent,
                            shadowSoftnessPercent = cust.shadowSoftnessPercent
                        )
                    } else {
                        PieMenuGeometry.applyShadow(sliderTrackPaint, cust.shadowPercent, cust.shadowSoftnessPercent, unitPx, rp)
                        sliderTrackPaint.color = fanColors.idle
                        nc.drawPath(trackPath, sliderTrackPaint)
                        if (cust.bevelEnabled) {
                            borderPaint.color = AndroidColor.argb((72 * rp).toInt().coerceIn(0, 255), 255, 255, 255)
                            borderPaint.strokeWidth = (1.15f * unitPx).coerceAtLeast(0.8f)
                            nc.drawPath(trackPath, borderPaint)
                        }
                    }

                    val trackMarginDeg = 10f
                    val fracStartRel = if (orientation == PiePreviewOrientation.BOTTOM_EDGE) {
                        seekCenter - halfSpan + trackMarginDeg // 0% (left)
                    } else {
                        seekCenter + halfSpan - trackMarginDeg // 0% (bottom)
                    }
                    val fracEndRel = if (orientation == PiePreviewOrientation.BOTTOM_EDGE) {
                        seekCenter + halfSpan - trackMarginDeg // 100% (right)
                    } else {
                        seekCenter - halfSpan + trackMarginDeg // 100% (top)
                    }
                    val clampedFrac = previewSeekFraction.coerceIn(0.04f, 0.96f)
                    val curRel = fracStartRel + (fracEndRel - fracStartRel) * clampedFrac

                    // Unfilled subtle rail
                    seekRailPaint.color = fanColors.onIdle
                    seekRailPaint.alpha = (75 * rp).toInt().coerceIn(0, 255)
                    seekRailPaint.strokeWidth = (3.1f * unitPx).coerceAtLeast(1.5f)
                    val railPath = Path()
                    val railSteps = 32
                    for (i in 0..railSteps) {
                        val t = i.toFloat() / railSteps
                        val rel = fracStartRel + (fracEndRel - fracStartRel) * t
                        val rad = Math.toRadians(relToCanvasCenter(rel).toDouble())
                        val px = cx + cos(rad).toFloat() * seekMidR
                        val py = cy + sin(rad).toFloat() * seekMidR
                        if (i == 0) railPath.moveTo(px, py) else railPath.lineTo(px, py)
                    }
                    nc.drawPath(railPath, seekRailPaint)

                    // Filled progress arc (Wavy sine wave or Straight line)
                    seekFillPaint.color = fanColors.active
                    seekFillPaint.shader = if (isNeuralExpressive) {
                        PieMenuGeometry.createNeuralActiveShader(cx, cy, cust.colorStyle, isDarkSurface, rp, neuralPhase)
                    } else null
                    seekFillPaint.strokeWidth = (3.7f * unitPx).coerceAtLeast(1.8f)
                    val isWavy = config.nowPlaying.seekStyle == NowPlayingSeekStyle.WAVY
                    val fillSteps = (44 * clampedFrac).toInt().coerceAtLeast(4)
                    val fillPath = Path()
                    for (i in 0..fillSteps) {
                        val t = i.toFloat() / fillSteps
                        val rel = fracStartRel + (curRel - fracStartRel) * t
                        val waveOffset = if (isWavy) {
                            val env = sin(t * PI).toFloat()
                            val amp = 3.8f * unitPx
                            sin(t * clampedFrac * 22.0 - wavePhase).toFloat() * amp * env
                        } else 0f
                        val r = seekMidR + waveOffset
                        val rad = Math.toRadians(relToCanvasCenter(rel).toDouble())
                        val px = cx + cos(rad).toFloat() * r
                        val py = cy + sin(rad).toFloat() * r
                        if (i == 0) fillPath.moveTo(px, py) else fillPath.lineTo(px, py)
                    }
                    nc.drawPath(fillPath, seekFillPaint)
                    seekFillPaint.shader = null

                    // Radial thumb tick at current seek position
                    val curRad = Math.toRadians(relToCanvasCenter(curRel).toDouble())
                    val tickHalf = (if (isScrubbingPreviewSeek) 12.5f else 9.5f) * unitPx
                    thumbPaint.color = fanColors.active
                    thumbPaint.shader = if (isNeuralExpressive) {
                        PieMenuGeometry.createNeuralActiveShader(cx, cy, cust.colorStyle, isDarkSurface, rp, neuralPhase)
                    } else null
                    thumbPaint.strokeWidth = (3.4f * unitPx).coerceAtLeast(1.8f)
                    nc.drawLine(
                        cx + cos(curRad).toFloat() * (seekMidR - tickHalf),
                        cy + sin(curRad).toFloat() * (seekMidR - tickHalf),
                        cx + cos(curRad).toFloat() * (seekMidR + tickHalf),
                        cy + sin(curRad).toFloat() * (seekMidR + tickHalf),
                        thumbPaint
                    )
                    thumbPaint.shader = null

                    // Elapsed / total time timestamps on the two ends of the seek pill
                    val totalMs = effectiveExpansion.nowPlaying?.durationMs?.takeIf { it > 0L } ?: 214_000L
                    val posMs = (totalMs * clampedFrac).toLong()
                    val posTxt = ModuleDataProvider.formatDurationMs(posMs)
                    val durTxt = ModuleDataProvider.formatDurationMs(totalMs)
                    textPaint.color = fanColors.onIdle
                    textPaint.alpha = (210 * rp).toInt().coerceIn(0, 255)
                    textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                    textPaint.textSize = (9.5f * unitPx).coerceIn(6.5.dp.toPx(), 11.dp.toPx())

                    val startLabelRel = if (orientation == PiePreviewOrientation.BOTTOM_EDGE) {
                        seekCenter - halfSpan + 3.8f
                    } else {
                        seekCenter + halfSpan - 3.8f
                    }
                    val endLabelRel = if (orientation == PiePreviewOrientation.BOTTOM_EDGE) {
                        seekCenter + halfSpan - 3.8f
                    } else {
                        seekCenter - halfSpan + 3.8f
                    }
                    val startRad = Math.toRadians(relToCanvasCenter(startLabelRel).toDouble())
                    nc.drawText(
                        posTxt,
                        cx + cos(startRad).toFloat() * seekMidR,
                        cy + sin(startRad).toFloat() * seekMidR + 3.2f * unitPx,
                        textPaint
                    )
                    val endRad = Math.toRadians(relToCanvasCenter(endLabelRel).toDouble())
                    nc.drawText(
                        durTxt,
                        cx + cos(endRad).toFloat() * seekMidR,
                        cy + sin(endRad).toFloat() * seekMidR + 3.2f * unitPx,
                        textPaint
                    )
                }
            }
        }

        // Crisp white floating tooltip pill matching PieOverlayView (hidden when Show label in center renders it in the hub)
        val hidePillForCenterLabel = config.look.showLabelInCenter && !(
            (activeExpansion as? PreviewExpansion.Module)?.moduleType == ModuleType.NOW_PLAYING &&
                config.nowPlaying.coverMode == NowPlayingCoverMode.IN_CENTER &&
                expansionProgress > 0.05f
            )
        if (!tooltipLabel.isNullOrBlank() && !hidePillForCenterLabel) {
            Box(
                modifier = Modifier
                    .align(
                        if (orientation == PiePreviewOrientation.RIGHT_EDGE) Alignment.TopStart
                        else Alignment.TopCenter
                    )
                    .padding(
                        top = if (orientation == PiePreviewOrientation.RIGHT_EDGE) 14.dp else 9.dp,
                        start = if (orientation == PiePreviewOrientation.RIGHT_EDGE) 14.dp else 0.dp
                    )
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xFFFFFCFA))
                    .padding(horizontal = 14.dp, vertical = 5.dp)
            ) {
                Text(
                    text = tooltipLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1E120E)
                )
            }
        }

        // Subtle one-tap collapse pill while an expandable slice is open in interactive previews
        AnimatedVisibility(
            visible = interactive && activeExpansion != null && expansionProgress > 0.35f,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(140)),
            modifier = Modifier
                .align(
                    if (orientation == PiePreviewOrientation.RIGHT_EDGE) Alignment.BottomStart
                    else Alignment.TopStart
                )
                .padding(
                    start = 12.dp,
                    top = if (orientation == PiePreviewOrientation.BOTTOM_EDGE) 8.dp else 0.dp,
                    bottom = if (orientation == PiePreviewOrientation.RIGHT_EDGE) 12.dp else 0.dp
                )
        ) {
            Row(
                modifier = Modifier
                    .defaultMinSize(minHeight = 32.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.90f))
                    .clickable {
                        userCollapsedSliceIdx = safeSliceIdx
                        isScrubbingPreviewSeek = false
                    }
                    .padding(horizontal = 11.dp, vertical = 5.dp)
                    .testTag("pie_preview_back_to_pie"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = PieneIcons.ArrowBack,
                    contentDescription = "Back to full pie",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "Full pie",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private data class PreviewMetrics(
    val cx: Float,
    val cy: Float,
    val unitPx: Float,
    val outerR: Float,
    val innerR: Float,
    val hasOuterRing: Boolean,
    val outerRingInnerR: Float,
    val outerRingOuterR: Float,
    val hasSliders: Boolean,
    val sliderInnerR: Float,
    val sliderOuterR: Float
)

private fun computePreviewMetrics(
    width: Float,
    height: Float,
    density: Float,
    config: PieneConfig,
    cust: com.piene.app.model.ThemeCustomization,
    orientation: PiePreviewOrientation,
    compact: Boolean,
    zoomToHighlighted: Boolean,
    highlightedIndex: Int,
    hasOuterRing: Boolean,
    expansionProgress: Float = 0f,
    hasExpandedSeekBar: Boolean = false
): PreviewMetrics {
    val outerRDp = config.look.pieSizeDp.coerceIn(150, 300).toFloat()
    val holeFrac = (cust.holePercent / 100f).coerceIn(0.28f, 0.56f)
    val hasSliders = config.topSlider != SliderKind.OFF ||
        config.middleSlider != SliderKind.OFF ||
        config.bottomSlider != SliderKind.OFF
    val bandThickDp = cust.sliderBandThicknessDp.coerceIn(24, 56).toFloat()
    val sliderGapDp = if (hasOuterRing) 10f else 14.5f

    val baseMaxExtentDp = when {
        hasSliders -> (if (hasOuterRing) outerRDp + 64f else outerRDp) + sliderGapDp + bandThickDp + 7f
        hasOuterRing -> outerRDp + 64f + 8f
        else -> outerRDp + 14f
    }
    val baseRefExtentDp = when {
        hasSliders -> (if (hasOuterRing) outerRDp + 64f else outerRDp) + sliderGapDp + 40f + 7f
        hasOuterRing -> outerRDp + 64f + 8f
        else -> outerRDp + 14f
    }

    // Smoothly reserve space for expanded radial fan + optional Now Playing seek bar so nothing clips
    val expandedTargetDp = if (hasExpandedSeekBar) outerRDp + 141f else outerRDp + 92f
    val rp = expansionProgress.coerceIn(0f, 1f)
    val maxExtentDp = baseMaxExtentDp + (maxOf(baseMaxExtentDp, expandedTargetDp) - baseMaxExtentDp) * rp
    val refExtentDp = baseRefExtentDp + (maxOf(baseRefExtentDp, expandedTargetDp) - baseRefExtentDp) * rp

    val topReserve = if (compact) 6f * density else 36f * density
    val maxRadiusPx = when (orientation) {
        PiePreviewOrientation.RIGHT_EDGE -> minOf(
            height * (if (compact) 0.46f else 0.475f),
            width * (if (compact) 0.88f else 0.88f)
        )
        PiePreviewOrientation.BOTTOM_EDGE -> minOf(
            (height - topReserve).coerceAtLeast(height * 0.68f),
            width * 0.475f
        )
    }.coerceAtLeast(24f)

    val sizeFrac = ((outerRDp - 150f) / 150f).coerceIn(0f, 1f)
    val baseFill = when {
        compact -> 0.92f
        orientation == PiePreviewOrientation.RIGHT_EDGE -> 0.80f + 0.18f * sizeFrac
        else -> 0.77f + 0.21f * sizeFrac
    }
    // Use generous fill when expanded so the fan tiles remain crisp and readable
    val targetFill = baseFill + (0.96f - baseFill) * rp

    val unitPx = if (zoomToHighlighted) {
        (height * 0.72f) / outerRDp
    } else {
        minOf(
            (maxRadiusPx * targetFill) / refExtentDp.coerceAtLeast(100f),
            (maxRadiusPx * 0.98f) / maxExtentDp.coerceAtLeast(100f)
        )
    }

    val outerR = outerRDp * unitPx
    val innerR = outerR * holeFrac
    val orInner = outerR + 12f * unitPx
    val orOuter = orInner + 52f * unitPx
    val sInner = (if (hasOuterRing) orOuter + 10f * unitPx else outerR + 14.5f * unitPx)
    val sOuter = sInner + bandThickDp * unitPx

    val (cx, cy) = if (zoomToHighlighted && highlightedIndex in config.slices.indices) {
        val totalSpan = PieMenuGeometry.computeTotalSpanDeg(config.slices.size, config.look.fillTheEdge)
        val startRel = -totalSpan / 2f
        val step = totalSpan / config.slices.size
        val relCenter = startRel + (highlightedIndex + 0.5f) * step
        val centerAngleDeg = if (orientation == PiePreviewOrientation.RIGHT_EDGE) 180f - relCenter else 270f + relCenter
        val rad = Math.toRadians(centerAngleDeg.toDouble())
        val midR = PieMenuGeometry.centroidRadius(innerR, outerR, step)
        val targetX = if (orientation == PiePreviewOrientation.RIGHT_EDGE) width * 0.62f else width * 0.50f
        val targetY = if (orientation == PiePreviewOrientation.RIGHT_EDGE) height * 0.50f else height * 0.58f
        (targetX - cos(rad).toFloat() * midR) to (targetY - sin(rad).toFloat() * midR)
    } else {
        when (orientation) {
            PiePreviewOrientation.RIGHT_EDGE -> width to (height * 0.50f)
            PiePreviewOrientation.BOTTOM_EDGE -> (width * 0.50f) to height
        }
    }

    return PreviewMetrics(
        cx = cx,
        cy = cy,
        unitPx = unitPx,
        outerR = outerR,
        innerR = innerR,
        hasOuterRing = hasOuterRing,
        outerRingInnerR = orInner,
        outerRingOuterR = orOuter,
        hasSliders = hasSliders,
        sliderInnerR = sInner,
        sliderOuterR = sOuter
    )
}

private fun immediateModuleFallback(module: ModuleType): ModulePreviewPayload = when (module) {
    ModuleType.NOW_PLAYING -> ModulePreviewPayload(
        nodes = listOf(
            ModuleDataProvider.RadialModuleNode("np_next", "Next track", ModuleDataProvider.RadialGlyph.NEXT) {},
            ModuleDataProvider.RadialModuleNode("np_play", "Play / Pause", ModuleDataProvider.RadialGlyph.PLAY, isHighlightedDefault = true) {},
            ModuleDataProvider.RadialModuleNode("np_prev", "Previous track", ModuleDataProvider.RadialGlyph.PREV) {}
        )
    )
    ModuleType.CALENDAR -> ModulePreviewPayload(
        nodes = listOf(
            ModuleDataProvider.RadialModuleNode("cal_new", "New event", ModuleDataProvider.RadialGlyph.PLUS) {},
            ModuleDataProvider.RadialModuleNode("cal_today", "Today's schedule", ModuleDataProvider.RadialGlyph.CALENDAR) {}
        )
    )
    ModuleType.RECENT_APPS -> ModulePreviewPayload(
        nodes = listOf(
            ModuleDataProvider.RadialModuleNode("rec_1", "Recent app", ModuleDataProvider.RadialGlyph.APP_ICON) {},
            ModuleDataProvider.RadialModuleNode("rec_2", "Recent app", ModuleDataProvider.RadialGlyph.APP_ICON) {},
            ModuleDataProvider.RadialModuleNode("rec_3", "Recent app", ModuleDataProvider.RadialGlyph.APP_ICON) {}
        )
    )
    ModuleType.CURRENT_APP -> ModulePreviewPayload(
        nodes = listOf(
            ModuleDataProvider.RadialModuleNode("cur_force", "Force stop", ModuleDataProvider.RadialGlyph.FORCE_STOP) {},
            ModuleDataProvider.RadialModuleNode("cur_info", "App info", ModuleDataProvider.RadialGlyph.APP_INFO) {},
            ModuleDataProvider.RadialModuleNode("cur_split", "Split screen", ModuleDataProvider.RadialGlyph.SPLIT_SCREEN) {},
            ModuleDataProvider.RadialModuleNode("cur_notif", "Notifications", ModuleDataProvider.RadialGlyph.NOTIFICATIONS) {}
        )
    )
    ModuleType.MODES -> ModulePreviewPayload(
        nodes = listOf(
            ModuleDataProvider.RadialModuleNode("mode_dnd", "Do Not Disturb", ModuleDataProvider.RadialGlyph.MODE_OFF) {},
            ModuleDataProvider.RadialModuleNode("mode_bed", "Bedtime", ModuleDataProvider.RadialGlyph.MODE_BEDTIME) {},
            ModuleDataProvider.RadialModuleNode("mode_settings", "Modes settings", ModuleDataProvider.RadialGlyph.MODES_SETTINGS) {}
        )
    )
}

private suspend fun loadModulePreviewPayload(
    context: Context,
    module: ModuleType,
    hiddenModeIds: Set<String>
): ModulePreviewPayload = when (module) {
    ModuleType.NOW_PLAYING -> {
        val snap = runCatching { ModuleDataProvider.getNowPlayingSnapshot(context) }.getOrNull()
        val nodes = snap?.controls?.takeIf { it.isNotEmpty() } ?: immediateModuleFallback(module).nodes
        ModulePreviewPayload(nodes = nodes, nowPlaying = snap)
    }
    ModuleType.CALENDAR -> {
        val nodes = runCatching { ModuleDataProvider.getCalendarNodes(context) }
            .getOrDefault(emptyList())
            .ifEmpty { immediateModuleFallback(module).nodes }
        ModulePreviewPayload(nodes = nodes)
    }
    ModuleType.RECENT_APPS -> {
        val recent = runCatching { ModuleDataProvider.getRecentAppNodes(context) }.getOrDefault(emptyList())
        val nodes = if (recent.isNotEmpty()) {
            recent
        } else {
            val installed = runCatching { AppAndShortcutRepository.getInstalledApps(context) }
                .getOrDefault(emptyList())
                .filter { it.packageName != context.packageName }
                .take(4)
            if (installed.isNotEmpty()) {
                installed.map { app ->
                    ModuleDataProvider.RadialModuleNode(
                        id = "prev_recent_${app.packageName}",
                        label = app.label,
                        glyph = ModuleDataProvider.RadialGlyph.APP_ICON,
                        appPackage = app.packageName
                    ) {}
                }
            } else {
                immediateModuleFallback(module).nodes
            }
        }
        ModulePreviewPayload(nodes = nodes)
    }
    ModuleType.CURRENT_APP -> {
        val nodes = runCatching { ModuleDataProvider.getCurrentAppNodes(context) }
            .getOrDefault(emptyList())
            .ifEmpty { immediateModuleFallback(module).nodes }
        ModulePreviewPayload(nodes = nodes)
    }
    ModuleType.MODES -> {
        val nodes = runCatching { ModuleDataProvider.getModesNodes(context, hiddenModeIds) }
            .getOrDefault(emptyList())
            .ifEmpty { immediateModuleFallback(module).nodes }
        ModulePreviewPayload(nodes = nodes)
    }
}

private fun computeSliceCenterRel(config: PieneConfig, isSolid: Boolean, sliceIndex: Int): Float {
    val count = config.slices.size.coerceAtLeast(1)
    val totalSpan = PieMenuGeometry.computeTotalSpanDeg(count, config.look.fillTheEdge)
    val gapDeg = PieMenuGeometry.computeSliceGapDeg(isSolid, config.look.currentCustomization().sliceGapDp)
    val sliceSweep = ((totalSpan / count) - gapDeg).coerceAtLeast(6f)
    val startRel = -totalSpan / 2f
    val relStart = startRel + sliceIndex * (sliceSweep + gapDeg) + gapDeg / 2f
    return relStart + sliceSweep / 2f
}

private fun computePreviewFanLayout(
    count: Int,
    centerRelInput: Float,
    isSolidMerged: Boolean,
    sliceGapDp: Int
): Triple<Float, Float, Float> {
    val safeCount = count.coerceAtLeast(1)
    val gapDeg = if (isSolidMerged) 0f else PieMenuGeometry.computeSliceGapDeg(false, sliceGapDp).coerceAtMost(4.5f)
    val maxTotalSpan = if (safeCount <= 3) 64f else if (safeCount <= 5) 98f else 132f
    val perTile = (18.2f).coerceAtMost((maxTotalSpan / safeCount) - gapDeg).coerceAtLeast(13.5f)
    val totalSpan = safeCount * perTile + (safeCount - 1) * gapDeg
    val startRel = (centerRelInput - totalSpan / 2f).coerceIn(-86f, 86f - totalSpan)
    return Triple(startRel, perTile, gapDeg)
}

private fun readPreviewSliderFraction(context: Context, kind: SliderKind, fallback: Float): Float {
    if (kind == SliderKind.OFF) return 0f
    val live = runCatching { ActionExecutor.readSliderFraction(context, kind) }.getOrDefault(fallback)
    return if (live <= 0.04f) fallback else live.coerceIn(0.08f, 0.96f)
}

private fun readBatteryPercent(context: Context): Int {
    val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
    return if (level >= 0 && scale > 0) (level * 100 / scale) else 87
}
