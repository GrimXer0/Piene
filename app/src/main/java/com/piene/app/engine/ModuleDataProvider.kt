package com.piene.app.engine

import android.Manifest
import android.app.AutomaticZenRule
import android.app.KeyguardManager
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.SystemClock
import android.provider.CalendarContract
import android.provider.Settings
import android.service.notification.Condition
import android.view.KeyEvent
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.hamondev.shevery.api.SheveryBinderWrapper
import com.hamondev.shevery.api.SheveryPrivilege
import com.piene.app.model.BuiltInAction
import com.piene.app.service.PieneAccessibilityService
import com.piene.app.service.PieneNotificationListenerService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.lsposed.hiddenapibypass.HiddenApiBypass
import rikka.shizuku.SystemServiceHelper
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Provides live data & multi-level radial actions for all 4 interactive pie modules:
 * - Now Playing (MPRIS-style controls including custom actions like Like/Thumbs-up, album art, live seek)
 * - Calendar (today's events + New Event, with Level-2 sub-actions like Directions, Join link, Open, Share)
 * - Recent Apps (last used apps for one-swipe switching)
 * - Current App (Force stop via Shevery, App info, Split screen, Notifications)
 */
object ModuleDataProvider {

    enum class RadialGlyph {
        PREV, PLAY, PAUSE, NEXT, HEART, CUSTOM_ICON,
        CALENDAR, PLUS, DIRECTIONS, LINK, SHARE, OPEN,
        APP_ICON, FORCE_STOP, APP_INFO, SPLIT_SCREEN, NOTIFICATIONS, MEDIA_OUTPUT,
        MODE_ON, MODE_OFF, MODE_BEDTIME, MODE_DRIVING, MODES_SETTINGS
    }

    data class RadialModuleNode(
        val id: String,
        val label: String,
        val glyph: RadialGlyph,
        val appPackage: String? = null,
        val customDrawable: Drawable? = null,
        val isHighlightedDefault: Boolean = false,
        val isActive: Boolean = false,
        val subNodes: List<RadialModuleNode> = emptyList(),
        val onExecute: (Context) -> Unit
    )

    data class NowPlayingSnapshot(
        val hasSession: Boolean,
        val isPlaying: Boolean,
        val title: String,
        val artist: String,
        val artwork: Bitmap?,
        val positionMs: Long,
        val durationMs: Long,
        val controls: List<RadialModuleNode>,
        val playbackSpeed: Float = 1f,
        val capturedElapsedRealtimeMs: Long = SystemClock.elapsedRealtime()
    ) {
        val progressFraction: Float
            get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

        fun livePositionMs(nowElapsedMs: Long = SystemClock.elapsedRealtime()): Long {
            val maxDur = durationMs.coerceAtLeast(positionMs)
            if (!isPlaying) return positionMs.coerceIn(0L, maxDur)
            val elapsed = (nowElapsedMs - capturedElapsedRealtimeMs).coerceAtLeast(0L)
            val speed = if (playbackSpeed > 0f) playbackSpeed else 1f
            return (positionMs + (elapsed * speed).toLong()).coerceIn(0L, maxDur)
        }

        fun liveProgressFraction(nowElapsedMs: Long = SystemClock.elapsedRealtime()): Float {
            if (durationMs <= 0L) return 0f
            return (livePositionMs(nowElapsedMs).toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        }
    }

    fun getActiveMediaController(context: Context): MediaController? {
        val msm = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager ?: return null
        val sessions = runCatching {
            msm.getActiveSessions(PieneNotificationListenerService.componentName(context))
        }.getOrNull() ?: return null
        return sessions.firstOrNull {
            it.playbackState?.state == PlaybackState.STATE_PLAYING
        } ?: sessions.firstOrNull()
    }

    fun getNowPlayingSnapshot(context: Context): NowPlayingSnapshot {
        if (isDeviceLocked(context)) {
            return NowPlayingSnapshot(
                hasSession = false,
                isPlaying = false,
                title = "Unlock device first",
                artist = "",
                artwork = null,
                positionMs = 0L,
                durationMs = 0L,
                controls = lockedPlaceholderNode("np_locked")
            )
        }
        val controller = getActiveMediaController(context)
        if (controller == null) {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            val playing = am?.isMusicActive == true
            val fallbackControls = listOf(
                RadialModuleNode("np_next", "Next", RadialGlyph.NEXT) {
                    ActionExecutor.executeAction(it, BuiltInAction.MEDIA_NEXT)
                },
                RadialModuleNode(
                    "np_play",
                    if (playing) "Pause" else "Play",
                    if (playing) RadialGlyph.PAUSE else RadialGlyph.PLAY,
                    isHighlightedDefault = true
                ) {
                    ActionExecutor.executeAction(it, BuiltInAction.MEDIA_PLAY_PAUSE)
                },
                RadialModuleNode("np_prev", "Previous", RadialGlyph.PREV) {
                    ActionExecutor.executeAction(it, BuiltInAction.MEDIA_PREVIOUS)
                }
            )
            return NowPlayingSnapshot(
                hasSession = false,
                isPlaying = playing,
                title = if (playing) "Now playing" else "Nothing playing",
                artist = "",
                artwork = null,
                positionMs = 0L,
                durationMs = 0L,
                controls = fallbackControls
            )
        }

        val state = controller.playbackState
        val meta = controller.metadata
        val isPlaying = state?.state == PlaybackState.STATE_PLAYING
        val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: "Now playing"
        val artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: ""
        val rawArtwork = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        val artwork = rawArtwork?.let { downscaleArtwork(it, 192) }
        val durationMs = (meta?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L).coerceAtLeast(0L)
        val rawPos = state?.position ?: 0L
        val computedPos = if (isPlaying && state != null && state.lastPositionUpdateTime > 0L) {
            val elapsed = (SystemClock.elapsedRealtime() - state.lastPositionUpdateTime).coerceAtLeast(0L)
            (rawPos + (elapsed * state.playbackSpeed).toLong()).coerceIn(0L, durationMs.coerceAtLeast(rawPos))
        } else {
            rawPos.coerceAtLeast(0L)
        }

        // Standard MPRIS-style core controls stay in the middle: Next, Play/Pause, Previous
        val coreControls = listOf(
            RadialModuleNode("np_next", "Next", RadialGlyph.NEXT) {
                runCatching { controller.transportControls.skipToNext() }
                    .onFailure { ActionExecutor.executeAction(context, BuiltInAction.MEDIA_NEXT) }
            },
            RadialModuleNode(
                id = "np_play_pause",
                label = if (isPlaying) "Pause" else "Play",
                glyph = if (isPlaying) RadialGlyph.PAUSE else RadialGlyph.PLAY,
                isHighlightedDefault = true
            ) {
                runCatching {
                    if (isPlaying) controller.transportControls.pause()
                    else controller.transportControls.play()
                }.onFailure { ActionExecutor.executeAction(context, BuiltInAction.MEDIA_PLAY_PAUSE) }
            },
            RadialModuleNode("np_prev", "Previous", RadialGlyph.PREV) {
                runCatching { controller.transportControls.skipToPrevious() }
                    .onFailure { ActionExecutor.executeAction(context, BuiltInAction.MEDIA_PREVIOUS) }
            }
        )

        // Custom actions exposed by the media player (e.g. Like / Heart / Shuffle / Repeat) flank the core controls on the sides
        val customActions = state?.customActions.orEmpty().take(2)
        val pkgCtx = runCatching {
            context.createPackageContext(controller.packageName, 0)
        }.getOrNull()
        val customNodes = customActions.mapIndexed { idx, ca ->
            val drawable = runCatching {
                if (ca.icon != 0 && pkgCtx != null) {
                    ContextCompat.getDrawable(pkgCtx, ca.icon)
                } else null
            }.getOrNull()
            val name = ca.name?.toString().orEmpty().ifBlank { "Action" }
            val actionKey = ca.action
            val extras: Bundle? = ca.extras
            val glyph = if (drawable != null) RadialGlyph.CUSTOM_ICON else RadialGlyph.HEART
            RadialModuleNode(
                id = "np_custom_$idx",
                label = name,
                glyph = glyph,
                customDrawable = drawable
            ) {
                runCatching { controller.transportControls.sendCustomAction(actionKey, extras) }
            }
        }

        val half = customNodes.size / 2
        val controls = customNodes.take(half) + coreControls + customNodes.drop(half)

        return NowPlayingSnapshot(
            hasSession = true,
            isPlaying = isPlaying,
            title = title,
            artist = artist,
            artwork = artwork,
            positionMs = computedPos,
            durationMs = durationMs,
            controls = controls,
            playbackSpeed = state?.playbackSpeed?.takeIf { it > 0f } ?: 1f,
            capturedElapsedRealtimeMs = SystemClock.elapsedRealtime()
        )
    }

    private fun downscaleArtwork(src: Bitmap, maxDim: Int): Bitmap {
        val w = src.width
        val h = src.height
        if (w <= maxDim && h <= maxDim) return src
        val scale = maxDim.toFloat() / maxOf(w, h).toFloat()
        val nw = (w * scale).toInt().coerceAtLeast(1)
        val nh = (h * scale).toInt().coerceAtLeast(1)
        return runCatching { Bitmap.createScaledBitmap(src, nw, nh, true) }.getOrDefault(src)
    }

    fun getActiveMediaProgressFraction(context: Context): Float {
        if (isDeviceLocked(context)) return 0f
        val controller = getActiveMediaController(context) ?: return 0f
        val state = controller.playbackState ?: return 0f
        val durationMs = (controller.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L).coerceAtLeast(0L)
        if (durationMs <= 0L) return 0f
        val isPlaying = state.state == PlaybackState.STATE_PLAYING
        val rawPos = state.position.coerceAtLeast(0L)
        val computedPos = if (isPlaying && state.lastPositionUpdateTime > 0L) {
            val elapsed = (SystemClock.elapsedRealtime() - state.lastPositionUpdateTime).coerceAtLeast(0L)
            (rawPos + (elapsed * state.playbackSpeed).toLong()).coerceIn(0L, durationMs)
        } else {
            rawPos.coerceIn(0L, durationMs)
        }
        return (computedPos.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    }

    fun seekActiveMedia(context: Context, fraction: Float) {
        if (isDeviceLocked(context)) return
        val controller = getActiveMediaController(context) ?: return
        val dur = controller.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        if (dur > 0L) {
            val targetMs = (dur * fraction.coerceIn(0f, 1f)).toLong().coerceIn(0L, dur)
            runCatching { controller.transportControls.seekTo(targetMs) }
        }
    }

    fun formatDurationMs(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val mins = totalSec / 60L
        val secs = totalSec % 60L
        return String.format(Locale.getDefault(), "%d:%02d", mins, secs)
    }

    private fun isDeviceLocked(context: Context): Boolean {
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        return km?.isKeyguardLocked == true
    }

    private fun lockedPlaceholderNode(id: String): List<RadialModuleNode> = listOf(
        RadialModuleNode(
            id = id,
            label = "Unlock device first",
            glyph = RadialGlyph.MODE_OFF
        ) { ctx ->
            Toast.makeText(ctx, "Unlock device first", Toast.LENGTH_SHORT).show()
        }
    )

    fun getCalendarNodes(context: Context): List<RadialModuleNode> {
        if (isDeviceLocked(context)) return lockedPlaceholderNode("cal_locked")
        val nodes = mutableListOf<RadialModuleNode>()
        // Top "+" tile: New event
        nodes.add(
            RadialModuleNode(
                id = "cal_new",
                label = "New event",
                glyph = RadialGlyph.PLUS
            ) { ctx ->
                val intent = Intent(Intent.ACTION_INSERT).apply {
                    data = CalendarContract.Events.CONTENT_URI
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { ctx.startActivity(intent) }
            }
        )

        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALENDAR
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasPerm) {
            nodes.add(
                RadialModuleNode(
                    id = "cal_perm",
                    label = "Open Calendar",
                    glyph = RadialGlyph.CALENDAR
                ) { ctx ->
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        data = Uri.parse("content://com.android.calendar/time/${System.currentTimeMillis()}")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    runCatching { ctx.startActivity(intent) }
                }
            )
            return nodes
        }

        val now = System.currentTimeMillis()
        val endOfDay = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
        }.timeInMillis

        val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(builder, now - 30 * 60_000L)
        ContentUris.appendId(builder, endOfDay)

        val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        val projection = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.EVENT_LOCATION,
            CalendarContract.Instances.DESCRIPTION
        )

        val selection = "${CalendarContract.Events.DELETED} = 0 " +
            "AND ${CalendarContract.Calendars.VISIBLE} = 1 " +
            "AND (${CalendarContract.Events.STATUS} IS NULL OR ${CalendarContract.Events.STATUS} != ${CalendarContract.Events.STATUS_CANCELED}) " +
            "AND (${CalendarContract.Events.SELF_ATTENDEE_STATUS} IS NULL OR ${CalendarContract.Events.SELF_ATTENDEE_STATUS} != ${CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED})"

        runCatching {
            context.contentResolver.query(
                builder.build(),
                projection,
                selection,
                null,
                "${CalendarContract.Instances.BEGIN} ASC"
            )?.use { c ->
                var count = 0
                while (c.moveToNext() && count < 5) {
                    val eventId = c.getLong(0)
                    val title = c.getString(1)?.takeIf { it.isNotBlank() } ?: "Untitled event"
                    val begin = c.getLong(2)
                    val end = c.getLong(3)
                    val location = c.getString(4)?.trim().orEmpty()
                    val desc = c.getString(5)?.trim().orEmpty()
                    val range = "${timeFmt.format(Date(begin))}–${timeFmt.format(Date(end))}"
                    val url = extractFirstUrl(location) ?: extractFirstUrl(desc)

                    val subNodes = mutableListOf<RadialModuleNode>()
                    if (location.isNotBlank()) {
                        subNodes.add(
                            RadialModuleNode(
                                id = "cal_dir_$eventId",
                                label = "Directions",
                                glyph = RadialGlyph.DIRECTIONS
                            ) { ctx ->
                                val geoUri = Uri.parse("geo:0,0?q=${Uri.encode(location)}")
                                val mapIntent = Intent(Intent.ACTION_VIEW, geoUri).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                runCatching { ctx.startActivity(mapIntent) }
                            }
                        )
                    }
                    if (!url.isNullOrBlank()) {
                        val hostLabel = runCatching { Uri.parse(url).host?.removePrefix("www.") }.getOrNull()
                        val joinLabel = if (!hostLabel.isNullOrBlank()) "Join · $hostLabel" else "Join link"
                        subNodes.add(
                            RadialModuleNode(
                                id = "cal_link_$eventId",
                                label = joinLabel,
                                glyph = RadialGlyph.LINK
                            ) { ctx ->
                                val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                                    addCategory(Intent.CATEGORY_BROWSABLE)
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                runCatching { ctx.startActivity(webIntent) }
                            }
                        )
                    }
                    // Offer Share in level-2 if the event has location or URL (releasing on the event itself opens it)
                    if (subNodes.isNotEmpty()) {
                        subNodes.add(
                            RadialModuleNode(
                                id = "cal_share_$eventId",
                                label = "Share",
                                glyph = RadialGlyph.SHARE
                            ) { ctx ->
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, "$title · $range${if (location.isNotBlank()) "\n$location" else ""}")
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                runCatching { ctx.startActivity(Intent.createChooser(share, "Share event").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                            }
                        )
                    }

                    nodes.add(
                        RadialModuleNode(
                            id = "cal_ev_$eventId",
                            label = "$title · $range",
                            glyph = RadialGlyph.CALENDAR,
                            subNodes = subNodes
                        ) { ctx ->
                            openCalendarEvent(ctx, eventId)
                        }
                    )
                    count++
                }
            }
        }

        if (nodes.size == 1) {
            nodes.add(
                RadialModuleNode(
                    id = "cal_none",
                    label = "No more events today",
                    glyph = RadialGlyph.CALENDAR
                ) { ctx ->
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        data = Uri.parse("content://com.android.calendar/time/${System.currentTimeMillis()}")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    runCatching { ctx.startActivity(intent) }
                }
            )
        }
        return nodes
    }

    private fun openCalendarEvent(context: Context, eventId: Long) {
        val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId)
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    private fun extractFirstUrl(text: String): String? {
        if (text.isBlank()) return null
        val regex = Regex("https://\\S+")
        val candidate = regex.find(text)?.value?.trimEnd(')', '.', ',', '>') ?: return null
        val uri = runCatching { Uri.parse(candidate) }.getOrNull() ?: return null
        return if (uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()) candidate else null
    }

    fun getRecentAppNodes(context: Context): List<RadialModuleNode> {
        if (isDeviceLocked(context)) return lockedPlaceholderNode("recent_locked")
        val pm = context.packageManager
        val pkgs = LinkedHashSet<String>()
        // Live accessibility-tracked recent foreground apps
        PieneAccessibilityService.getRecentPackages().forEach { pkgs.add(it) }

        val currentFg = PieneAccessibilityService.currentForegroundPackage
        val valid = pkgs.filter { pkg ->
            pkg != context.packageName &&
                pkg != currentFg &&
                pkg != "com.android.systemui" &&
                pm.getLaunchIntentForPackage(pkg) != null
        }.take(5)

        return valid.map { pkg ->
            val label = runCatching {
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            }.getOrDefault(pkg)
            RadialModuleNode(
                id = "recent_$pkg",
                label = label,
                glyph = RadialGlyph.APP_ICON,
                appPackage = pkg
            ) { ctx ->
                ActionExecutor.launchApp(ctx, pkg)
            }
        }
    }

    fun getCurrentAppNodes(context: Context): List<RadialModuleNode> {
        if (isDeviceLocked(context)) return lockedPlaceholderNode("cur_locked")
        val pkg = PieneAccessibilityService.currentForegroundPackage ?: context.packageName
        return listOf(
            RadialModuleNode("cur_force_stop", "Force stop", RadialGlyph.FORCE_STOP) { ctx ->
                ActionExecutor.executeAction(ctx, BuiltInAction.FORCE_STOP)
            },
            RadialModuleNode("cur_info", "App info", RadialGlyph.APP_INFO) { ctx ->
                ActionExecutor.openAppInfo(ctx, pkg)
            },
            RadialModuleNode("cur_split", "Split screen", RadialGlyph.SPLIT_SCREEN) { ctx ->
                ActionExecutor.executeAction(ctx, BuiltInAction.SPLIT_SCREEN)
            },
            RadialModuleNode("cur_notif", "Notifications", RadialGlyph.NOTIFICATIONS) { ctx ->
                val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, pkg)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { ctx.startActivity(intent) }
                    .onFailure { Toast.makeText(ctx, "Unable to open notifications", Toast.LENGTH_SHORT).show() }
            }
        )
    }

    private const val MODES_SERVICE = "contextual_mode"
    private const val MODES_MANAGER = "android.app.modes.IContextualModeManager"
    private const val NOTIF_MANAGER = "android.app.INotificationManager"
    private const val IMPLICIT_RULE_PREFIX = "implicit_"

    @Volatile
    private var hiddenApiBypassed = false

    private fun ensureHiddenApiBypass() {
        if (!hiddenApiBypassed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            hiddenApiBypassed = true
            runCatching {
                HiddenApiBypass.addHiddenApiExemptions(
                    "Landroid/app/modes/",
                    "Landroid/app/INotificationManager",
                    "Landroid/app/AutomaticZenRule;",
                    "Landroid/service/notification/",
                    "Landroid/content/pm/BaseParceledListSlice;",
                    "Landroid/content/pm/ParceledListSlice;",
                    "Landroid/os/ServiceManager;"
                )
            }
        }
    }

    private fun invokeModesService(name: String, types: Array<Class<*>>, vararg args: Any?): Any? {
        if (!runCatching { SheveryPrivilege.pingBinder() && SheveryPrivilege.isGranted() }.getOrDefault(false)) {
            return null
        }
        ensureHiddenApiBypass()
        // Android 16+ uses contextual_mode (IContextualModeManager); Android 15 uses notification (INotificationManager)
        val candidates = listOf(
            MODES_SERVICE to MODES_MANAGER,
            "notification" to NOTIF_MANAGER
        )
        for ((serviceName, managerName) in candidates) {
            val raw = runCatching { SystemServiceHelper.getSystemService(serviceName) }.getOrNull() ?: continue
            val result = runCatching {
                val manager = Class.forName("$managerName\$Stub")
                    .getMethod("asInterface", IBinder::class.java)
                    .invoke(null, SheveryBinderWrapper(raw)) ?: return@runCatching null
                val managerClass = Class.forName(managerName)
                val method = managerClass.methods.firstOrNull {
                    it.name == name && it.parameterTypes.contentEquals(types)
                } ?: return@runCatching null
                method.invoke(manager, *args)
            }.onFailure {
                android.util.Log.w("PieneModes", "$serviceName.$name failed: ${it.message}")
            }
            if (result.isSuccess && result.getOrNull() != null) {
                return result.getOrNull()
            }
            // For Unit/void methods like setAutomaticZenRuleState, isSuccess with null return is valid
            if (result.isSuccess && name == "setAutomaticZenRuleState") {
                return Unit
            }
        }
        return null
    }

    @Suppress("UNCHECKED_CAST")
    private fun parseZenRules(result: Any?): Map<String, AutomaticZenRule> =
        when (result) {
            null -> emptyMap()
            is Map<*, *> -> result.entries.mapNotNull { (k, v) ->
                val id = k as? String ?: return@mapNotNull null
                val rule = v as? AutomaticZenRule ?: return@mapNotNull null
                id to rule
            }.toMap()
            else -> runCatching {
                val list = result.javaClass.getMethod("getList").invoke(result) as List<Any>
                list.mapNotNull { item ->
                    val cls = item.javaClass
                    val id = cls.getDeclaredField("mId").apply { isAccessible = true }.get(item) as? String ?: return@mapNotNull null
                    val rule = cls.getDeclaredField("mRule").apply { isAccessible = true }.get(item) as? AutomaticZenRule ?: return@mapNotNull null
                    id to rule
                }.toMap()
            }.getOrDefault(emptyMap())
        }

    data class ModeInfo(
        val id: String,
        val name: String,
        val isActive: Boolean
    )

    private fun isManualDndActive(): Boolean {
        val config = invokeModesService("getZenModeConfig", emptyArray()) ?: return false
        val manualRule = runCatching { config.javaClass.getField("manualRule").get(config) }.getOrNull()
            ?: return false
        runCatching {
            manualRule.javaClass.getMethod("isManualActive").invoke(manualRule) as? Boolean
        }.getOrNull()?.let { return it }
        val cond = runCatching { manualRule.javaClass.getField("condition").get(manualRule) as? Condition }.getOrNull()
        return cond?.state == Condition.STATE_TRUE
    }

    private fun ensureSheveryReady(context: Context): Boolean {
        if (!runCatching { SheveryPrivilege.pingBinder() }.getOrDefault(false)) {
            SheveryBridge.connectFast(context.applicationContext)
        }
        val ready = runCatching { SheveryPrivilege.pingBinder() && SheveryPrivilege.isGranted() }.getOrDefault(false)
        if (ready) {
            SheveryBridge.refreshStatus(context.applicationContext)
        }
        return ready
    }

    fun getAllAvailableModes(context: Context): List<ModeInfo> {
        if (!ensureSheveryReady(context)) return emptyList()

        val result = mutableListOf<ModeInfo>()
        result.add(ModeInfo("mode_dnd", "Do Not Disturb", isManualDndActive()))

        val rules = parseZenRules(invokeModesService("getAutomaticZenRules", emptyArray()))
            .filterKeys { !it.startsWith(IMPLICIT_RULE_PREFIX) }

        val systemModes = rules.entries.mapNotNull { (id, rule) ->
            val name = rule.name?.toString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val lower = name.lowercase()
            if (lower.contains("flip to shhh") || lower.contains("game dashboard")) return@mapNotNull null
            val state = invokeModesService("getAutomaticZenRuleState", arrayOf(String::class.java), id) as? Int
            val isActive = rule.isEnabled && state == Condition.STATE_TRUE
            ModeInfo("mode_$id", name, isActive)
        }.sortedBy { it.name.lowercase() }

        result.addAll(systemModes)
        result.add(ModeInfo("modes_settings", "Modes settings", false))
        return result
    }

    fun getModesNodes(context: Context, hiddenModeIds: Set<String> = emptySet()): List<RadialModuleNode> {
        if (isDeviceLocked(context)) return lockedPlaceholderNode("modes_locked")
        val nodes = mutableListOf<RadialModuleNode>()
        val sheveryOk = ensureSheveryReady(context)

        if (!sheveryOk) {
            nodes.add(
                RadialModuleNode(
                    id = "modes_shevery",
                    label = "Connect Shevery",
                    glyph = RadialGlyph.MODES_SETTINGS
                ) { ctx ->
                    val ok = SheveryBridge.requestPermission(ctx)
                    if (!ok) {
                        Toast.makeText(ctx, "Start Shevery service first", Toast.LENGTH_SHORT).show()
                    }
                }
            )
            nodes.add(
                RadialModuleNode(
                    id = "modes_settings",
                    label = "Modes settings",
                    glyph = RadialGlyph.MODE_OFF
                ) { ctx ->
                    ActionExecutor.executeAction(ctx, BuiltInAction.OPEN_MODES_SETTINGS)
                }
            )
            return nodes
        }

        // 1. Do Not Disturb (manual zen mode only — not triggered by other Modes)
        if ("mode_dnd" !in hiddenModeIds) {
            val dndActive = isManualDndActive()
            nodes.add(
                RadialModuleNode(
                    id = "mode_dnd",
                    label = if (dndActive) "Do Not Disturb · On" else "Do Not Disturb",
                    glyph = RadialGlyph.MODE_OFF,
                    isHighlightedDefault = dndActive,
                    isActive = dndActive
                ) { ctx ->
                    CoroutineScope(Dispatchers.IO).launch {
                        val target = if (dndActive) "off" else "priority"
                        SheveryBridge.execFast(ctx, "cmd", "notification", "set_dnd", target)
                    }
                }
            )
        }

        // 2. All system & custom Android Modes via IContextualModeManager (Android 16) / INotificationManager (Android 15)
        val rules = parseZenRules(invokeModesService("getAutomaticZenRules", emptyArray()))
            .filterKeys { !it.startsWith(IMPLICIT_RULE_PREFIX) }

        val sorted = rules.entries.mapNotNull { (id, rule) ->
            if ("mode_$id" in hiddenModeIds) return@mapNotNull null
            val name = rule.name?.toString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val lower = name.lowercase()
            if (lower.contains("flip to shhh") || lower.contains("game dashboard")) return@mapNotNull null
            val state = invokeModesService("getAutomaticZenRuleState", arrayOf(String::class.java), id) as? Int
            val isActive = rule.isEnabled && state == Condition.STATE_TRUE
            Triple(id, rule, Pair(name, isActive))
        }.sortedWith(compareByDescending<Triple<String, AutomaticZenRule, Pair<String, Boolean>>> { it.third.second }.thenBy { it.third.first.lowercase() })

        sorted.take(6).forEach { (ruleId, rule, info) ->
            val (name, isActive) = info
            val condId = rule.conditionId ?: Uri.parse("condition://android/manual/$ruleId")
            val modeDrawable = loadModeIconDrawable(context, rule)
            val fallbackGlyph = resolveModeFallbackGlyph(rule, name, isActive)
            nodes.add(
                RadialModuleNode(
                    id = "mode_$ruleId",
                    label = if (isActive) "$name · On" else name,
                    glyph = if (modeDrawable != null) RadialGlyph.CUSTOM_ICON else fallbackGlyph,
                    customDrawable = modeDrawable,
                    isHighlightedDefault = isActive,
                    isActive = isActive
                ) { _ ->
                    CoroutineScope(Dispatchers.IO).launch {
                        toggleAutomaticMode(ruleId, name, condId, !isActive)
                    }
                }
            )
        }

        // 3. Quick jump to Android Modes settings
        if ("modes_settings" !in hiddenModeIds) {
            nodes.add(
                RadialModuleNode(
                    id = "modes_settings",
                    label = "Modes settings",
                    glyph = RadialGlyph.MODES_SETTINGS
                ) { ctx ->
                    ActionExecutor.executeAction(ctx, BuiltInAction.OPEN_MODES_SETTINGS)
                }
            )
        }

        return nodes
    }

    private fun resolveModeFallbackGlyph(rule: AutomaticZenRule, name: String, isActive: Boolean): RadialGlyph {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            runCatching { rule.type }.getOrDefault(AutomaticZenRule.TYPE_UNKNOWN)
        } else -1
        val lower = name.lowercase()
        return when {
            type == AutomaticZenRule.TYPE_BEDTIME || lower.contains("bedtime") || lower.contains("sleep") -> RadialGlyph.MODE_BEDTIME
            type == AutomaticZenRule.TYPE_DRIVING || lower.contains("driving") || lower.contains("drive") -> RadialGlyph.MODE_DRIVING
            type == AutomaticZenRule.TYPE_SCHEDULE_CALENDAR -> RadialGlyph.CALENDAR
            isActive -> RadialGlyph.MODE_ON
            else -> RadialGlyph.MODE_OFF
        }
    }

    private fun loadModeIconDrawable(context: Context, rule: AutomaticZenRule): Drawable? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return null
        val iconResId = runCatching { rule.iconResId }.getOrDefault(0)
        if (iconResId == 0) return null
        val pkg = runCatching {
            AutomaticZenRule::class.java.getMethod("getPackageName").invoke(rule) as? String
        }.getOrNull()
            ?: rule.owner?.packageName
            ?: rule.configurationActivity?.packageName
            ?: "android"

        if (pkg != "android") {
            runCatching {
                context.packageManager.getResourcesForApplication(pkg).getDrawable(iconResId, null)
            }.getOrNull()?.let { return it }
        }
        return runCatching {
            android.content.res.Resources.getSystem().getDrawable(iconResId, null)
        }.getOrNull()
    }

    private fun toggleAutomaticMode(ruleId: String, modeName: String, conditionId: Uri, turnOn: Boolean) {
        val state = if (turnOn) Condition.STATE_TRUE else Condition.STATE_FALSE
        val condition = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            Condition(conditionId, modeName, state, Condition.SOURCE_USER_ACTION)
        } else {
            Condition(conditionId, modeName, state)
        }
        invokeModesService(
            "setAutomaticZenRuleState",
            arrayOf(String::class.java, Condition::class.java),
            ruleId,
            condition
        )
    }
}
