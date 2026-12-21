package com.piene.app.extension

import android.app.KeyguardManager
import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import com.piene.app.BuildConfig
import com.piene.app.PieneApplication
import com.piene.app.engine.ActionExecutor
import com.piene.app.engine.SheveryBridge
import com.piene.app.model.AppThemeMode
import com.piene.app.model.BuiltInAction
import com.piene.app.model.PieneConfig
import com.piene.app.model.PieMotionStyle
import com.piene.app.model.PieSliceItem
import com.piene.app.model.PieThemeId
import com.piene.app.model.SliceKind
import com.piene.app.service.PieneAccessibilityService
import com.piene.app.service.PieneOverlayService
import org.json.JSONObject

data class SmartDispatchResult(
    val ok: Boolean,
    val message: String,
    val diagnostics: String? = null,
    val variables: Bundle = Bundle(),
    val options: ArrayList<String>? = null
)

/**
 * Executes authenticated Smart Extension API v1 actions, `__diagnostics`, and `__options`
 * on behalf of Smart (`com.grimxer0.smart`).
 */
object PieneSmartActionDispatcher {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val PACKAGE_NAME_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$")

    private val SAFE_RUNNABLE_ACTIONS: List<BuiltInAction> = listOf(
        BuiltInAction.FLASHLIGHT,
        BuiltInAction.SCREENSHOT,
        BuiltInAction.SPLIT_SCREEN,
        BuiltInAction.LOCK_SCREEN,
        BuiltInAction.POWER_MENU,
        BuiltInAction.MEDIA_PLAY_PAUSE,
        BuiltInAction.MEDIA_NEXT,
        BuiltInAction.MEDIA_PREVIOUS,
        BuiltInAction.MEDIA_MUTE,
        BuiltInAction.DND,
        BuiltInAction.SOUND_MODE,
        BuiltInAction.NOTIFICATIONS,
        BuiltInAction.QUICK_SETTINGS,
        BuiltInAction.ALL_APPS,
        BuiltInAction.BACK,
        BuiltInAction.HOME,
        BuiltInAction.RECENTS,
        BuiltInAction.PREVIOUS_APP
    )

    fun dispatch(context: Context, actionId: String, paramsJson: String): SmartDispatchResult {
        val params = runCatching {
            if (paramsJson.isBlank()) JSONObject() else JSONObject(paramsJson)
        }.getOrElse { JSONObject() }

        return when (actionId) {
            "__diagnostics" -> buildDiagnostics(context)
            "__options" -> buildDynamicOptions(context, params)
            "set_enabled" -> handleSetEnabled(context, params)
            "open_pie" -> handleOpenPie(context, params)
            "dismiss_pie" -> handleDismissPie(context)
            "set_edges" -> handleSetEdges(context, params)
            "set_outer_ring" -> handleSetOuterRing(context, params)
            "set_theme" -> handleSetTheme(context, params)
            "set_handle_visibility" -> handleSetHandleVisibility(context, params)
            "set_reach_boost" -> handleSetReachBoost(context, params)
            "set_trigger_state" -> handleSetTriggerState(context, params)
            "set_slice_visibility" -> handleSetSliceVisibility(context, params)
            "set_visible_slices" -> handleSetVisibleSlices(context, params)
            "move_slice" -> handleMoveSlice(context, params)
            "set_slice_order" -> handleSetSliceOrder(context, params)
            "run_action" -> handleRunAction(context, params)
            "set_paused_for_app" -> handleSetPausedForApp(context, params)
            else -> SmartDispatchResult(false, "Unknown Piene action: $actionId")
        }
    }

    private fun buildDiagnostics(context: Context): SmartDispatchResult {
        val repo = PieneApplication.get(context).repository
        val cfg = repo.config.value
        val a11yRunning = PieneAccessibilityService.isRunning()
        val handles = PieneAccessibilityService.activeHandlesCount.value
        val sheveryReady = SheveryBridge.status.value.isReady
        val outerName = resolveOuterRingName(cfg)
        val triggerSlices = collectSmartTriggerSlices(cfg)

        val visibleCount = cfg.visibleSlices().size
        val diag = buildString {
            appendLine("Piene v${BuildConfig.VERSION_NAME} (${context.packageName})")
            appendLine("Accessibility Service: ${if (a11yRunning) "Running" else "Off"}")
            appendLine("Handles: ${if (cfg.enabled && !cfg.paused) "Active" else "Paused/Off"} ($handles live)")
            appendLine("Edges: Left=${cfg.handle.leftEdgeEnabled}, Right=${cfg.handle.rightEdgeEnabled}")
            appendLine("Slices: $visibleCount/${cfg.slices.size} visible · ${cfg.rings.size} rings · ${triggerSlices.size} Smart trigger slices")
            appendLine("Outer Ring: $outerName")
            appendLine("Shevery Bridge: ${if (sheveryReady) "Connected" else "Not connected"}")
        }.trim()

        return SmartDispatchResult(
            ok = true,
            message = "Diagnostics ready",
            diagnostics = diag,
            variables = buildStatusVars(cfg)
        )
    }

    private fun buildDynamicOptions(context: Context, params: JSONObject): SmartDispatchResult {
        val cfg = PieneApplication.get(context).repository.config.value
        val targetId = params.optString("target_id", "")
        val paramKey = params.optString("param_key", "")

        val options = ArrayList<String>()
        when (paramKey) {
            "ring_name" -> {
                cfg.rings.forEach { r ->
                    if (r.name.isNotBlank()) options.add(r.name)
                }
            }
            "trigger_name" -> {
                if (targetId == "custom_trigger") {
                    options.add("Any")
                }
                collectSmartTriggerSlices(cfg)
                    .map { it.label }
                    .distinct()
                    .forEach { options.add(it) }
            }
            "slice_name" -> {
                if (targetId == "set_slice_visibility") {
                    options.add("All")
                }
                cfg.slices.map { it.label }.distinct().forEach { options.add(it) }
            }
            "action" -> {
                SAFE_RUNNABLE_ACTIONS.forEach { options.add(it.title) }
            }
        }
        return SmartDispatchResult(
            ok = true,
            message = "Loaded ${options.size} options",
            options = options
        )
    }

    private fun handleSetEnabled(context: Context, params: JSONObject): SmartDispatchResult {
        val mode = params.optString("mode", "Toggle").trim()
        val repo = PieneApplication.get(context).repository
        repo.update { cfg ->
            val currentlyActive = cfg.enabled && !cfg.paused
            when (mode.lowercase()) {
                "enable", "on" -> cfg.copy(enabled = true, paused = false)
                "pause", "off", "disable" -> cfg.copy(paused = true)
                else -> if (currentlyActive) cfg.copy(paused = true) else cfg.copy(enabled = true, paused = false)
            }
        }
        val updated = repo.config.value
        mainHandler.post { PieneOverlayService.syncWithConfig(context.applicationContext, updated) }
        val active = updated.enabled && !updated.paused
        return SmartDispatchResult(
            ok = true,
            message = if (active) "Piene enabled" else "Piene paused",
            variables = buildStatusVars(updated)
        )
    }

    private fun handleOpenPie(context: Context, params: JSONObject): SmartDispatchResult {
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (km?.isKeyguardLocked == true) {
            return SmartDispatchResult(false, "Cannot open Piene while device is locked")
        }
        val svc = PieneAccessibilityService.instance
            ?: return SmartDispatchResult(false, "Piene Accessibility Service is not running")
        val sideStr = params.optString("side", "Right").trim()
        val isRight = !sideStr.equals("Left", ignoreCase = true)
        val heightPct = params.optString("height_percent", "50").toIntOrNull()?.coerceIn(12, 88) ?: 50
        mainHandler.post {
            svc.openPieProgrammatically(isRightEdge = isRight, heightPercent = heightPct)
        }
        return SmartDispatchResult(
            ok = true,
            message = "Opened Piene pie on ${if (isRight) "Right" else "Left"} edge ($heightPct%)",
            variables = Bundle().apply {
                putString("piene_last_side", if (isRight) "Right" else "Left")
                putString("piene_pie_open", "true")
            }
        )
    }

    private fun handleDismissPie(context: Context): SmartDispatchResult {
        val svc = PieneAccessibilityService.instance
        if (svc != null) {
            mainHandler.post { svc.dismissPieProgrammatically() }
        }
        return SmartDispatchResult(
            ok = true,
            message = "Closed Piene pie",
            variables = Bundle().apply { putString("piene_pie_open", "false") }
        )
    }

    private fun handleSetEdges(context: Context, params: JSONObject): SmartDispatchResult {
        val edges = params.optString("edges", "Both").trim().lowercase()
        val (left, right) = when {
            edges.contains("left") && !edges.contains("both") -> true to false
            edges.contains("right") && !edges.contains("both") -> false to true
            else -> true to true
        }
        val repo = PieneApplication.get(context).repository
        repo.update { cfg ->
            cfg.copy(handle = cfg.handle.copy(leftEdgeEnabled = left, rightEdgeEnabled = right))
        }
        val updated = repo.config.value
        mainHandler.post { PieneOverlayService.syncWithConfig(context.applicationContext, updated) }
        return SmartDispatchResult(
            ok = true,
            message = "Updated active edges (left=$left, right=$right)",
            variables = buildStatusVars(updated)
        )
    }

    private fun handleSetOuterRing(context: Context, params: JSONObject): SmartDispatchResult {
        val state = params.optString("state", "On").trim().lowercase()
        val ringName = params.optString("ring_name", "").trim()
        val repo = PieneApplication.get(context).repository
        repo.update { cfg ->
            val matchedRing = if (ringName.isNotBlank()) {
                cfg.rings.firstOrNull { it.name.equals(ringName, ignoreCase = true) || it.id == ringName }
            } else null
            val nextEnabled = when (state) {
                "off", "false", "0" -> false
                "toggle" -> !cfg.outerRingEnabled
                else -> true
            }
            cfg.copy(
                outerRingEnabled = nextEnabled,
                outerRingId = matchedRing?.id ?: cfg.outerRingId ?: cfg.rings.firstOrNull()?.id
            )
        }
        val updated = repo.config.value
        mainHandler.post { PieneOverlayService.syncWithConfig(context.applicationContext, updated) }
        return SmartDispatchResult(
            ok = true,
            message = "Outer ring: ${resolveOuterRingName(updated)}",
            variables = buildStatusVars(updated)
        )
    }

    private fun handleSetTheme(context: Context, params: JSONObject): SmartDispatchResult {
        val themeStr = params.optString("theme_mode", "Keep").trim()
        val pieStyleStr = params.optString("pie_style", "Keep").trim()
        val dynamicStr = params.optString("dynamic_color", "Keep").trim()
        val motionStr = params.optString("motion_style", "Keep").trim()

        val repo = PieneApplication.get(context).repository
        repo.update { cfg ->
            val nextThemeMode = when (themeStr.lowercase()) {
                "system" -> AppThemeMode.SYSTEM
                "dark" -> AppThemeMode.DARK
                "light" -> AppThemeMode.LIGHT
                else -> cfg.settings.themeMode
            }
            val nextDynamic = when (dynamicStr.lowercase()) {
                "on", "true" -> true
                "off", "false" -> false
                else -> cfg.settings.dynamicTheme
            }
            val nextPieTheme = when (pieStyleStr.lowercase()) {
                "expressive" -> PieThemeId.EXPRESSIVE
                "solid" -> PieThemeId.SOLID
                else -> cfg.look.activeTheme
            }
            val nextMotion = PieMotionStyle.entries.firstOrNull {
                it.label.equals(motionStr, ignoreCase = true) || it.name.equals(motionStr, ignoreCase = true)
            }
            val baseLook = cfg.look.copy(activeTheme = nextPieTheme)
            val updatedLook = if (nextMotion != null) {
                baseLook.withCurrentCustomization(baseLook.currentCustomization().copy(motionStyle = nextMotion))
            } else {
                baseLook
            }
            cfg.copy(
                settings = cfg.settings.copy(themeMode = nextThemeMode, dynamicTheme = nextDynamic),
                look = updatedLook
            )
        }
        val updated = repo.config.value
        mainHandler.post { PieneOverlayService.syncWithConfig(context.applicationContext, updated) }
        return SmartDispatchResult(ok = true, message = "Updated Piene theme & motion")
    }

    private fun handleSetHandleVisibility(context: Context, params: JSONObject): SmartDispatchResult {
        val visVal = params.optString("visibility_percent", "").trim().toIntOrNull()?.coerceIn(0, 100)
        val sizeVal = params.optString("pie_size_dp", "").trim().toIntOrNull()?.coerceIn(120, 300)
        val repo = PieneApplication.get(context).repository
        repo.update { cfg ->
            cfg.copy(
                handle = if (visVal != null) cfg.handle.copy(visibilityPercent = visVal) else cfg.handle,
                look = if (sizeVal != null) cfg.look.copy(pieSizeDp = sizeVal) else cfg.look
            )
        }
        val updated = repo.config.value
        mainHandler.post { PieneOverlayService.syncWithConfig(context.applicationContext, updated) }
        return SmartDispatchResult(ok = true, message = "Updated handle visibility / pie size")
    }

    private fun handleSetReachBoost(context: Context, params: JSONObject): SmartDispatchResult {
        val reachVal = params.optString("reach_percent", "").trim().toIntOrNull()?.coerceIn(100, 180)
        val inPlaceStr = params.optString("in_place_sub_rings", "Keep").trim().lowercase()
        val repo = PieneApplication.get(context).repository
        repo.update { cfg ->
            val nextInPlace = when (inPlaceStr) {
                "on", "true" -> true
                "off", "false" -> false
                else -> cfg.settings.inPlaceSubRings
            }
            cfg.copy(
                settings = cfg.settings.copy(
                    radialReachPercent = reachVal ?: cfg.settings.radialReachPercent,
                    inPlaceSubRings = nextInPlace
                )
            )
        }
        val updated = repo.config.value
        mainHandler.post { PieneOverlayService.syncWithConfig(context.applicationContext, updated) }
        return SmartDispatchResult(ok = true, message = "Updated Piene reach settings")
    }

    private fun handleSetTriggerState(context: Context, params: JSONObject): SmartDispatchResult {
        val triggerName = params.optString("trigger_name", "").trim()
        if (triggerName.isBlank()) {
            return SmartDispatchResult(false, "Missing trigger_name")
        }
        val activeMode = params.optString("active", "Toggle").trim()
        val newLabel = params.optString("label", "").trim().take(40)
        val repo = PieneApplication.get(context).repository
        val cfg = repo.config.value
        val matched = collectSmartTriggerSlices(cfg).firstOrNull {
            it.label.equals(triggerName, ignoreCase = true) ||
                it.smartTriggerId.equals(triggerName, ignoreCase = true)
        }
        val triggerId = matched?.smartTriggerId ?: matched?.id ?: triggerName
        val nextActive = PieneSmartBridge.setTriggerState(triggerId, matched?.label ?: triggerName, activeMode)

        if (newLabel.isNotBlank() && matched != null) {
            repo.update { cur ->
                val targetId = matched.smartTriggerId ?: matched.id
                fun updateSlice(s: PieSliceItem): PieSliceItem =
                    if (s.kind == SliceKind.SMART_TRIGGER &&
                        ((s.smartTriggerId ?: s.id) == targetId || s.label.equals(triggerName, ignoreCase = true))
                    ) {
                        s.copy(label = newLabel)
                    } else s
                cur.copy(
                    slices = cur.slices.map(::updateSlice),
                    rings = cur.rings.map { r -> r.copy(items = r.items.map(::updateSlice)) }
                )
            }
        }
        return SmartDispatchResult(
            ok = true,
            message = "Trigger '$triggerName' state: ${if (nextActive) "On" else "Off"}",
            variables = Bundle().apply {
                putString("piene_last_trigger", newLabel.ifBlank { matched?.label ?: triggerName })
                putString("piene_last_trigger_id", triggerId)
            }
        )
    }

    private fun handleSetSliceVisibility(context: Context, params: JSONObject): SmartDispatchResult {
        val sliceName = params.optString("slice_name", "").trim()
        if (sliceName.isBlank()) {
            return SmartDispatchResult(false, "Missing slice_name")
        }
        val visibility = params.optString("visibility", "Toggle").trim().lowercase()
        val repo = PieneApplication.get(context).repository
        var matchedAny = false

        repo.update { cfg ->
            val updatedSlices = if (sliceName.equals("All", ignoreCase = true)) {
                matchedAny = cfg.slices.isNotEmpty()
                cfg.slices.map { s ->
                    val nextHidden = when (visibility) {
                        "show", "visible", "on", "true" -> false
                        "hide", "hidden", "off", "false" -> true
                        else -> !s.hidden
                    }
                    s.copy(hidden = nextHidden)
                }
            } else {
                cfg.slices.map { s ->
                    if (matchesSliceToken(s, sliceName)) {
                        matchedAny = true
                        val nextHidden = when (visibility) {
                            "show", "visible", "on", "true" -> false
                            "hide", "hidden", "off", "false" -> true
                            else -> !s.hidden
                        }
                        s.copy(hidden = nextHidden)
                    } else s
                }
            }
            cfg.copy(slices = updatedSlices)
        }
        if (!matchedAny) {
            return SmartDispatchResult(false, "No Piene slice matched '$sliceName'")
        }
        val updated = repo.config.value
        mainHandler.post { PieneOverlayService.syncWithConfig(context.applicationContext, updated) }
        return SmartDispatchResult(
            ok = true,
            message = "Updated visibility for '$sliceName' (${updated.visibleSlices().size}/${updated.slices.size} visible)",
            variables = buildStatusVars(updated)
        )
    }

    private fun handleSetVisibleSlices(context: Context, params: JSONObject): SmartDispatchResult {
        val rawList = params.optString("slices", "").trim()
        val mode = params.optString("mode", "Show only listed").trim().lowercase()
        val reorder = params.optString("reorder_to_match", "Yes").trim().lowercase() !in setOf("no", "false", "0", "off")
        val tokens = rawList.split(",", "\n", ";").map { it.trim() }.filter { it.isNotEmpty() }

        val repo = PieneApplication.get(context).repository
        repo.update { cfg ->
            val nextSlices = when (mode) {
                "show all", "all" -> cfg.slices.map { it.copy(hidden = false) }
                "hide listed", "hide" -> cfg.slices.map { s ->
                    if (tokens.any { matchesSliceToken(s, it) }) s.copy(hidden = true) else s
                }
                "show listed", "show" -> {
                    val shown = cfg.slices.map { s ->
                        if (tokens.any { matchesSliceToken(s, it) }) s.copy(hidden = false) else s
                    }
                    if (reorder && tokens.isNotEmpty()) reorderByTokens(shown, tokens) else shown
                }
                else -> {
                    // "Show only listed"
                    val filtered = cfg.slices.map { s ->
                        val listed = tokens.any { matchesSliceToken(s, it) }
                        s.copy(hidden = !listed)
                    }
                    if (reorder && tokens.isNotEmpty()) reorderByTokens(filtered, tokens) else filtered
                }
            }
            cfg.copy(slices = nextSlices)
        }
        val updated = repo.config.value
        mainHandler.post { PieneOverlayService.syncWithConfig(context.applicationContext, updated) }
        val visNames = updated.visibleSlices().joinToString(", ") { it.label }.ifBlank { "None" }
        return SmartDispatchResult(
            ok = true,
            message = "Visible slices (${updated.visibleSlices().size}): $visNames",
            variables = buildStatusVars(updated)
        )
    }

    private fun handleMoveSlice(context: Context, params: JSONObject): SmartDispatchResult {
        val sliceName = params.optString("slice_name", "").trim()
        if (sliceName.isBlank()) {
            return SmartDispatchResult(false, "Missing slice_name")
        }
        val posStr = params.optString("position", "First").trim()
        val repo = PieneApplication.get(context).repository
        var movedTo = -1
        var matchedLabel = sliceName

        repo.update { cfg ->
            val curIdx = cfg.slices.indexOfFirst { matchesSliceToken(it, sliceName) }
            if (curIdx < 0 || cfg.slices.size <= 1) {
                cfg
            } else {
                val targetIdx = when (posStr.lowercase()) {
                    "first", "top" -> 0
                    "last", "bottom" -> cfg.slices.lastIndex
                    "up", "earlier" -> (curIdx - 1).coerceAtLeast(0)
                    "down", "later" -> (curIdx + 1).coerceAtMost(cfg.slices.lastIndex)
                    else -> {
                        val slotNum = posStr.filter { it.isDigit() }.toIntOrNull()
                        if (slotNum != null) (slotNum - 1).coerceIn(0, cfg.slices.lastIndex) else curIdx
                    }
                }
                movedTo = targetIdx
                matchedLabel = cfg.slices[curIdx].label
                if (targetIdx == curIdx) cfg
                else {
                    val mutable = cfg.slices.toMutableList()
                    val item = mutable.removeAt(curIdx)
                    mutable.add(targetIdx, item)
                    cfg.copy(slices = mutable)
                }
            }
        }
        if (movedTo < 0) {
            return SmartDispatchResult(false, "No Piene slice matched '$sliceName'")
        }
        val updated = repo.config.value
        mainHandler.post { PieneOverlayService.syncWithConfig(context.applicationContext, updated) }
        return SmartDispatchResult(
            ok = true,
            message = "Moved '$matchedLabel' to slot ${movedTo + 1}",
            variables = buildStatusVars(updated)
        )
    }

    private fun handleSetSliceOrder(context: Context, params: JSONObject): SmartDispatchResult {
        val rawOrder = params.optString("order", "").trim()
        val tokens = rawOrder.split(",", "\n", ";").map { it.trim() }.filter { it.isNotEmpty() }
        if (tokens.isEmpty()) {
            return SmartDispatchResult(false, "Provide a comma-separated list of slice names")
        }
        val repo = PieneApplication.get(context).repository
        repo.update { cfg ->
            cfg.copy(slices = reorderByTokens(cfg.slices, tokens))
        }
        val updated = repo.config.value
        mainHandler.post { PieneOverlayService.syncWithConfig(context.applicationContext, updated) }
        val names = updated.visibleSlices().joinToString(", ") { it.label }
        return SmartDispatchResult(
            ok = true,
            message = "Reordered Piene slices: $names",
            variables = buildStatusVars(updated)
        )
    }

    private fun matchesSliceToken(slice: PieSliceItem, token: String): Boolean {
        return slice.label.equals(token, ignoreCase = true) ||
            slice.id.equals(token, ignoreCase = true) ||
            (!slice.smartTriggerId.isNullOrBlank() && slice.smartTriggerId.equals(token, ignoreCase = true)) ||
            (slice.action != null && slice.action.name.equals(token, ignoreCase = true))
    }

    private fun reorderByTokens(slices: List<PieSliceItem>, tokens: List<String>): List<PieSliceItem> {
        val remaining = slices.toMutableList()
        val ordered = mutableListOf<PieSliceItem>()
        for (token in tokens) {
            val idx = remaining.indexOfFirst { matchesSliceToken(it, token) }
            if (idx >= 0) {
                ordered.add(remaining.removeAt(idx))
            }
        }
        ordered.addAll(remaining)
        return ordered
    }

    private fun handleRunAction(context: Context, params: JSONObject): SmartDispatchResult {
        val raw = params.optString("action", "").trim()
        val action = SAFE_RUNNABLE_ACTIONS.firstOrNull {
            it.title.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true)
        } ?: return SmartDispatchResult(false, "Unsupported or unknown Piene action: '$raw'")
        mainHandler.post {
            ActionExecutor.executeAction(context.applicationContext, action)
        }
        return SmartDispatchResult(
            ok = true,
            message = "Executed ${action.title}",
            variables = Bundle().apply { putString("piene_last_action", action.name) }
        )
    }

    private fun handleSetPausedForApp(context: Context, params: JSONObject): SmartDispatchResult {
        val pkg = params.optString("package_name", "").trim()
        if (!PACKAGE_NAME_REGEX.matches(pkg)) {
            return SmartDispatchResult(false, "Invalid package_name: '$pkg'")
        }
        val mode = params.optString("excluded", "Exclude").trim().lowercase()
        val repo = PieneApplication.get(context).repository
        repo.update { cfg ->
            val current = cfg.settings.excludedPackages
            val next = when (mode) {
                "allow", "remove", "off", "false" -> current.filterNot { it == pkg }
                "toggle" -> if (pkg in current) current.filterNot { it == pkg } else (current + pkg).distinct().take(200)
                else -> (current + pkg).distinct().take(200)
            }
            cfg.copy(settings = cfg.settings.copy(excludedPackages = next))
        }
        val updated = repo.config.value
        mainHandler.post { PieneOverlayService.syncWithConfig(context.applicationContext, updated) }
        val isExcluded = pkg in updated.settings.excludedPackages
        return SmartDispatchResult(
            ok = true,
            message = if (isExcluded) "Excluded $pkg from Piene" else "Allowed $pkg in Piene"
        )
    }

    private fun collectSmartTriggerSlices(cfg: PieneConfig): List<PieSliceItem> {
        val out = mutableListOf<PieSliceItem>()
        cfg.slices.forEach { s ->
            if (s.kind == SliceKind.SMART_TRIGGER) out.add(s)
            s.hold?.takeIf { it.kind == SliceKind.SMART_TRIGGER }?.let { out.add(it.toExecutableSlice()) }
        }
        cfg.rings.forEach { r ->
            r.items.forEach { item ->
                if (item.kind == SliceKind.SMART_TRIGGER) out.add(item)
            }
        }
        return out
    }

    private fun resolveOuterRingName(cfg: PieneConfig): String {
        if (!cfg.outerRingEnabled) return "Off"
        val ring = cfg.rings.firstOrNull { it.id == cfg.outerRingId } ?: cfg.rings.firstOrNull()
        return ring?.name ?: "Off"
    }

    private fun buildStatusVars(cfg: PieneConfig): Bundle = Bundle().apply {
        val active = cfg.enabled && !cfg.paused && PieneAccessibilityService.isRunning()
        val visible = cfg.visibleSlices()
        putString("piene_active", active.toString())
        putString("piene_paused", cfg.paused.toString())
        putString("piene_handles_count", PieneAccessibilityService.activeHandlesCount.value.toString())
        putString("piene_outer_ring", resolveOuterRingName(cfg))
        putString("piene_visible_slices", visible.joinToString(", ") { it.label })
        putString("piene_visible_slice_count", visible.size.toString())
    }
}
