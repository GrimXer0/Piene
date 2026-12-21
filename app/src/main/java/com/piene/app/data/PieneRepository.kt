package com.piene.app.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.MediaStore
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.piene.app.model.CustomRing
import com.piene.app.model.PieneConfig
import com.piene.app.model.PieSliceItem
import com.piene.app.model.SliceKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.pieneDataStore: DataStore<Preferences> by preferencesDataStore(name = "piene_prefs")

class PieneRepository(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val storageJson = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
        prettyPrint = false
    }

    private val prettyJson = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
        prettyPrint = true
    }

    private val configKey = stringPreferencesKey("piene_config_v1")

    private val _config = MutableStateFlow(PieneConfig())
    val config: StateFlow<PieneConfig> = _config.asStateFlow()

    @Volatile
    private var lastPersistedRaw: String? = null
    private var pendingPersistJob: Job? = null

    init {
        scope.launch {
            context.pieneDataStore.data.collect { prefs ->
                val raw = prefs[configKey]
                if (!raw.isNullOrBlank()) {
                    if (raw == lastPersistedRaw) return@collect
                    runCatching {
                        storageJson.decodeFromString<PieneConfig>(raw)
                    }.onSuccess { parsed ->
                        val migrated = migrateIfNeeded(parsed)
                        _config.value = migrated
                        if (migrated != parsed) {
                            persist(migrated)
                        }
                    }
                } else {
                    val fresh = populateDefaultAppsRing(PieneConfig())
                    _config.value = fresh
                    persist(fresh)
                }
            }
        }
    }

    suspend fun loadInitial(): PieneConfig {
        val prefs = context.pieneDataStore.data.first()
        val raw = prefs[configKey]
        if (!raw.isNullOrBlank()) {
            runCatching { storageJson.decodeFromString<PieneConfig>(raw) }
                .onSuccess { parsed ->
                    val migrated = migrateIfNeeded(parsed)
                    _config.value = migrated
                    if (migrated != parsed) persist(migrated)
                }
        } else {
            val fresh = populateDefaultAppsRing(PieneConfig())
            _config.value = fresh
            persist(fresh)
        }
        return _config.value
    }

    private fun migrateIfNeeded(cfg: PieneConfig): PieneConfig {
        if (cfg.schemaVersion >= 7) return cfg
        val updatedLook = cfg.look.copy(
            pieSizeDp = 170,
            expressive = cfg.look.expressive.copy(
                holePercent = 42,
                cornerRadiusDp = 17,
                dimPercent = 0,
                iconSizeDp = 26
            ),
            solid = cfg.look.solid.copy(
                holePercent = 42,
                sliceGapDp = 0,
                dimPercent = 0,
                iconSizeDp = 26
            )
        )
        val updatedHandle = cfg.handle.copy(
            visibilityPercent = if (cfg.handle.visibilityPercent == 18) 35 else cfg.handle.visibilityPercent
        )
        val migratedBase = cfg.copy(
            schemaVersion = 7,
            look = updatedLook,
            handle = updatedHandle
        )
        // If ring_apps still has the placeholder action items, upgrade it to real installed apps!
        val appsRing = migratedBase.rings.firstOrNull { it.id == "ring_apps" }
        val isPlaceholder = appsRing != null && appsRing.items.all { it.kind == SliceKind.ACTION }
        return if (isPlaceholder) populateDefaultAppsRing(migratedBase) else migratedBase
    }

    private fun populateDefaultAppsRing(cfg: PieneConfig): PieneConfig {
        val discovered = discoverTopFiveApps()
        if (discovered.isEmpty()) return cfg
        val updatedRings = cfg.rings.map { ring ->
            if (ring.id == "ring_apps") ring.copy(items = discovered) else ring
        }
        val updatedSlices = cfg.slices.map { slice ->
            if (slice.ringId == "ring_apps") {
                slice.copy(subtitle = "Ring · ${discovered.size} buttons")
            } else slice
        }
        return cfg.copy(rings = updatedRings, slices = updatedSlices)
    }

    private fun discoverTopFiveApps(): List<PieSliceItem> {
        val pm = context.packageManager
        val foundPkgs = LinkedHashSet<String>()

        fun tryIntent(intent: Intent) {
            val resolved = runCatching {
                pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            }.getOrNull()?.activityInfo?.packageName
            if (!resolved.isNullOrBlank() &&
                resolved != "android" &&
                resolved != context.packageName &&
                pm.getLaunchIntentForPackage(resolved) != null
            ) {
                foundPkgs.add(resolved)
            }
        }

        // 1. Phone / Dialer
        tryIntent(Intent(Intent.ACTION_DIAL))
        // 2. Messages
        tryIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING))
        // 3. Camera
        tryIntent(Intent(MediaStore.ACTION_IMAGE_CAPTURE))
        // 4. Browser / Chrome
        tryIntent(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com")))
        // 5. Maps
        tryIntent(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=coffee")))

        // Fill up to 5 with well-known / launchable apps if any category didn't resolve
        val fallbackIntents = listOf(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_BROWSER),
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MAPS),
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_GALLERY),
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR),
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALCULATOR)
        )
        for (fi in fallbackIntents) {
            if (foundPkgs.size >= 5) break
            tryIntent(fi)
        }

        if (foundPkgs.size < 5) {
            val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val all = runCatching { pm.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL) }
                .getOrDefault(emptyList())
            for (ri in all) {
                if (foundPkgs.size >= 5) break
                val pkg = ri.activityInfo?.packageName ?: continue
                if (pkg != context.packageName) foundPkgs.add(pkg)
            }
        }

        return foundPkgs.take(5).map { pkg ->
            val label = runCatching {
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            }.getOrDefault(pkg)
            PieSliceItem(
                id = "ring_apps_$pkg",
                kind = SliceKind.APP,
                label = label,
                subtitle = "App",
                appPackage = pkg
            )
        }
    }

    fun update(transform: (PieneConfig) -> PieneConfig) {
        val next = transform(_config.value)
        if (next == _config.value) return
        _config.value = next
        pendingPersistJob?.cancel()
        pendingPersistJob = scope.launch {
            delay(150L)
            persist(_config.value)
        }
    }

    fun addSlice(slice: PieSliceItem) {
        update { cfg ->
            if (cfg.slices.size >= PieneConfig.MAX_SLICES) cfg
            else cfg.copy(slices = cfg.slices + slice)
        }
    }

    fun removeSlice(sliceId: String) {
        update { cfg ->
            cfg.copy(slices = cfg.slices.filterNot { it.id == sliceId })
        }
    }

    fun replaceSlice(sliceId: String, replacement: PieSliceItem) {
        update { cfg ->
            cfg.copy(
                slices = cfg.slices.map { existing ->
                    if (existing.id == sliceId) {
                        val keepHold = if (replacement.kind == SliceKind.RING || replacement.kind == SliceKind.MODULE) null else existing.hold
                        replacement.copy(id = existing.id, hold = replacement.hold ?: keepHold)
                    } else existing
                }
            )
        }
    }

    fun setSliceHold(sliceId: String, hold: com.piene.app.model.HoldSliceAction?) {
        update { cfg ->
            cfg.copy(
                slices = cfg.slices.map { existing ->
                    if (existing.id == sliceId) existing.copy(hold = hold) else existing
                }
            )
        }
    }

    fun moveSlice(fromIndex: Int, toIndex: Int) {
        update { cfg ->
            if (fromIndex !in cfg.slices.indices || toIndex !in cfg.slices.indices || fromIndex == toIndex) {
                cfg
            } else {
                val mutable = cfg.slices.toMutableList()
                val item = mutable.removeAt(fromIndex)
                mutable.add(toIndex, item)
                cfg.copy(slices = mutable)
            }
        }
    }

    fun upsertRing(ring: CustomRing) {
        update { cfg ->
            val exists = cfg.rings.any { it.id == ring.id }
            val updatedRings = if (exists) {
                cfg.rings.map { if (it.id == ring.id) ring else it }
            } else {
                cfg.rings + ring
            }
            val updatedSlices = cfg.slices.map { slice ->
                if (slice.ringId == ring.id) {
                    slice.copy(
                        label = ring.name,
                        subtitle = "Ring · ${ring.items.size} buttons"
                    )
                } else slice
            }
            cfg.copy(rings = updatedRings, slices = updatedSlices)
        }
    }

    fun deleteRing(ringId: String) {
        update { cfg ->
            cfg.copy(
                rings = cfg.rings.filterNot { it.id == ringId },
                slices = cfg.slices.filterNot { it.ringId == ringId },
                outerRingId = if (cfg.outerRingId == ringId) null else cfg.outerRingId
            )
        }
    }

    fun exportJson(): String = prettyJson.encodeToString(_config.value)

    fun importJson(raw: String): Result<PieneConfig> = runCatching {
        val decoded = storageJson.decodeFromString<PieneConfig>(raw)
        val sanitized = sanitizeImportedConfig(migrateIfNeeded(decoded))
        _config.value = sanitized
        pendingPersistJob?.cancel()
        scope.launch { persist(sanitized) }
        sanitized
    }

    private fun sanitizeCustomization(c: com.piene.app.model.ThemeCustomization) = c.copy(
        holePercent = c.holePercent.coerceIn(28, 56),
        sliceGapDp = c.sliceGapDp.coerceIn(0, 14),
        cornerRadiusDp = c.cornerRadiusDp.coerceIn(0, 24),
        sliderBandThicknessDp = c.sliderBandThicknessDp.coerceIn(24, 56),
        shadowPercent = c.shadowPercent.coerceIn(0, 100),
        shadowSoftnessPercent = c.shadowSoftnessPercent.coerceIn(0, 100),
        dimPercent = c.dimPercent.coerceIn(0, 80),
        iconSizeDp = c.iconSizeDp.coerceIn(16, 40),
        motionSpeedPercent = c.motionSpeedPercent.coerceIn(40, 200)
    )

    private fun sanitizeSlice(slice: PieSliceItem): PieSliceItem {
        val safeHold = slice.hold?.copy(
            label = slice.hold.action?.title ?: slice.hold.label.take(40),
            subtitle = slice.hold.subtitle.take(60),
            shortcutIntentUri = null,
            smartTriggerId = slice.hold.smartTriggerId?.take(48),
            smartIconKey = slice.hold.smartIconKey?.take(24)
        )
        val normalizedLabel = when {
            slice.kind == SliceKind.ACTION && slice.action != null -> slice.action.title
            slice.kind == SliceKind.MODULE && slice.module != null -> slice.module.title
            else -> slice.label.take(40)
        }
        return slice.copy(
            label = normalizedLabel,
            subtitle = slice.subtitle.take(60),
            shortcutIntentUri = null,
            smartTriggerId = slice.smartTriggerId?.take(48),
            smartIconKey = slice.smartIconKey?.take(24),
            hold = safeHold
        )
    }

    private fun sanitizeImportedConfig(cfg: PieneConfig): PieneConfig {
        val safeHandle = cfg.handle.copy(
            lengthDp = cfg.handle.lengthDp.coerceIn(40, 184),
            rightLengthDp = cfg.handle.rightLengthDp.coerceIn(40, 184),
            thicknessDp = cfg.handle.thicknessDp.coerceIn(3, 18),
            rightThicknessDp = cfg.handle.rightThicknessDp.coerceIn(3, 18),
            heightPercent = cfg.handle.heightPercent.coerceIn(12, 88),
            rightHeightPercent = cfg.handle.rightHeightPercent.coerceIn(12, 88),
            visibilityPercent = cfg.handle.visibilityPercent.coerceIn(0, 100)
        )
        val safeLook = cfg.look.copy(
            pieSizeDp = cfg.look.pieSizeDp.coerceIn(120, 300),
            expressive = sanitizeCustomization(cfg.look.expressive),
            solid = sanitizeCustomization(cfg.look.solid)
        )
        val safeSettings = cfg.settings.copy(
            holdDelayMs = cfg.settings.holdDelayMs.coerceIn(0, 400),
            radialReachPercent = cfg.settings.radialReachPercent.coerceIn(100, 180),
            seedIndex = cfg.settings.seedIndex.coerceIn(0, 15),
            pauseOnLockScreen = true,
            excludedPackages = cfg.settings.excludedPackages.take(200)
        )
        val safeSlices = cfg.slices.take(PieneConfig.MAX_SLICES).map(::sanitizeSlice)
        val safeRings = cfg.rings.take(20).map { ring ->
            ring.copy(
                name = ring.name.take(32),
                items = ring.items.take(PieneConfig.MAX_RING_ITEMS).map(::sanitizeSlice)
            )
        }
        return cfg.copy(
            slices = safeSlices,
            rings = safeRings,
            hiddenModeIds = cfg.hiddenModeIds.take(64).toSet(),
            look = safeLook,
            handle = safeHandle,
            settings = safeSettings
        )
    }

    private suspend fun persist(config: PieneConfig) {
        val encoded = storageJson.encodeToString(config)
        lastPersistedRaw = encoded
        context.pieneDataStore.edit { prefs ->
            prefs[configKey] = encoded
        }
    }
}
