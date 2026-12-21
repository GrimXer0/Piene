package com.piene.app.engine

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.content.res.Resources
import android.content.res.XmlResourceParser
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Process
import android.util.Log
import android.util.LruCache
import com.piene.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser

data class InstalledAppInfo(
    val packageName: String,
    val label: String,
    val icon: Drawable?
)

data class AppShortcutInfo(
    val id: String,
    val packageName: String,
    val appLabel: String,
    val shortLabel: String,
    val longLabel: String?,
    val icon: Drawable?,
    val intentUri: String
) {
    val displayLabel: String get() = shortLabel.ifBlank { longLabel ?: id }
}

data class AppShortcutGroup(
    val packageName: String,
    val appLabel: String,
    val appIcon: Drawable?,
    val shortcuts: List<AppShortcutInfo>
)

object AppAndShortcutRepository {
    private const val TAG = "PieneShortcuts"
    private const val ANDROID_NS = "http://schemas.android.com/apk/res/android"

    @Volatile
    private var cachedApps: List<InstalledAppInfo>? = null

    @Volatile
    private var cachedShortcuts: List<AppShortcutGroup>? = null

    fun invalidateCache() {
        cachedApps = null
        cachedShortcuts = null
    }

    suspend fun getInstalledApps(
        context: Context,
        forceRefresh: Boolean = false
    ): List<InstalledAppInfo> = withContext(Dispatchers.IO) {
        if (!forceRefresh) {
            cachedApps?.let { return@withContext it }
        }
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveList = runCatching {
            pm.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL)
        }.getOrDefault(emptyList())

        val seen = HashSet<String>()
        val result = ArrayList<InstalledAppInfo>(resolveList.size)
        for (ri in resolveList) {
            val pkg = ri.activityInfo?.packageName ?: continue
            if (pkg == context.packageName || !seen.add(pkg)) continue
            val label = runCatching { ri.loadLabel(pm).toString() }.getOrDefault(pkg)
            val icon = runCatching { ri.loadIcon(pm) }.getOrNull()
            result.add(InstalledAppInfo(packageName = pkg, label = label, icon = icon))
        }
        val sorted = result.sortedBy { it.label.lowercase() }
        cachedApps = sorted
        sorted
    }

    suspend fun getAppShortcutGroups(
        context: Context,
        forceRefresh: Boolean = false
    ): List<AppShortcutGroup> = withContext(Dispatchers.IO) {
        if (!forceRefresh) {
            cachedShortcuts?.let { return@withContext it }
        }
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val activities = runCatching {
            pm.queryIntentActivities(
                mainIntent,
                PackageManager.GET_META_DATA or PackageManager.MATCH_ALL
            )
        }.getOrDefault(emptyList())

        val byPackage = LinkedHashMap<String, MutableList<AppShortcutInfo>>()
        val appLabels = HashMap<String, String>()
        val appIcons = HashMap<String, Drawable?>()

        // 1. Parse static android.app.shortcuts XML metadata (works without default launcher!)
        for (ri in activities) {
            val activityInfo = ri.activityInfo ?: continue
            val pkg = activityInfo.packageName ?: continue
            if (pkg == context.packageName) continue

            val appLabel = appLabels.getOrPut(pkg) {
                runCatching {
                    val appInfo = pm.getApplicationInfo(pkg, 0)
                    pm.getApplicationLabel(appInfo).toString()
                }.getOrElse {
                    runCatching { ri.loadLabel(pm).toString() }.getOrDefault(pkg)
                }
            }
            if (!appIcons.containsKey(pkg)) {
                appIcons[pkg] = runCatching { pm.getApplicationIcon(pkg) }.getOrNull()
            }

            val meta = activityInfo.metaData ?: continue
            val xmlResId = meta.getInt("android.app.shortcuts", 0)
            if (xmlResId == 0) continue

            val parsed = parseStaticShortcutsXml(pm, pkg, appLabel, xmlResId)
            if (parsed.isNotEmpty()) {
                val list = byPackage.getOrPut(pkg) { mutableListOf() }
                for (sc in parsed) {
                    if (list.none { it.id == sc.id }) {
                        list.add(sc)
                    }
                }
            }
        }

        // 2. Also query dynamic/manifest shortcuts via LauncherApps when host permission is held
        runCatching {
            val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
            if (launcherApps != null && launcherApps.hasShortcutHostPermission()) {
                val query = LauncherApps.ShortcutQuery().apply {
                    setQueryFlags(
                        LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                            LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC
                    )
                }
                val liveShortcuts = launcherApps.getShortcuts(query, Process.myUserHandle()).orEmpty()
                for (si in liveShortcuts) {
                    val pkg = si.`package`
                    if (pkg == context.packageName) continue
                    val appLabel = appLabels.getOrPut(pkg) {
                        runCatching {
                            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                        }.getOrDefault(pkg)
                    }
                    if (!appIcons.containsKey(pkg)) {
                        appIcons[pkg] = runCatching { pm.getApplicationIcon(pkg) }.getOrNull()
                    }
                    val icon = runCatching {
                        launcherApps.getShortcutIconDrawable(si, 0)
                    }.getOrNull() ?: appIcons[pkg]
                    val intentUri = si.intent?.toUri(Intent.URI_INTENT_SCHEME) ?: ""
                    val list = byPackage.getOrPut(pkg) { mutableListOf() }
                    if (list.none { it.id == si.id }) {
                        list.add(
                            AppShortcutInfo(
                                id = si.id,
                                packageName = pkg,
                                appLabel = appLabel,
                                shortLabel = si.shortLabel?.toString().orEmpty(),
                                longLabel = si.longLabel?.toString(),
                                icon = icon,
                                intentUri = intentUri
                            )
                        )
                    }
                }
            }
        }.onFailure {
            Log.d(TAG, "LauncherApps dynamic shortcut query unavailable (not default launcher)")
        }

        val groups = byPackage.entries
            .filter { it.value.isNotEmpty() }
            .map { (pkg, list) ->
                AppShortcutGroup(
                    packageName = pkg,
                    appLabel = appLabels[pkg] ?: pkg,
                    appIcon = appIcons[pkg],
                    shortcuts = list.sortedBy { it.displayLabel.lowercase() }
                )
            }
            .sortedBy { it.appLabel.lowercase() }

        cachedShortcuts = groups
        groups
    }

    private fun parseStaticShortcutsXml(
        pm: PackageManager,
        pkg: String,
        appLabel: String,
        xmlResId: Int
    ): List<AppShortcutInfo> {
        val result = mutableListOf<AppShortcutInfo>()
        var parser: XmlResourceParser? = null
        try {
            val res: Resources = pm.getResourcesForApplication(pkg)
            parser = res.getXml(xmlResId)

            var currentId: String? = null
            var currentEnabled = true
            var currentShortLabel = ""
            var currentLongLabel: String? = null
            var currentIconRes = 0
            var currentIntent: Intent? = null

            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        when (parser.name) {
                            "shortcut" -> {
                                currentId = parser.getAttributeValue(ANDROID_NS, "shortcutId")
                                currentEnabled = parser.getAttributeBooleanValue(ANDROID_NS, "enabled", true)
                                currentShortLabel = resolveXmlString(parser, res, "shortcutShortLabel")
                                currentLongLabel = resolveXmlString(parser, res, "shortcutLongLabel").ifBlank { null }
                                currentIconRes = parser.getAttributeResourceValue(ANDROID_NS, "icon", 0)
                                currentIntent = null
                            }
                            "intent" -> {
                                if (currentId != null) {
                                    val action = parser.getAttributeValue(ANDROID_NS, "action") ?: Intent.ACTION_VIEW
                                    val targetPkg = parser.getAttributeValue(ANDROID_NS, "targetPackage") ?: pkg
                                    val targetClass = parser.getAttributeValue(ANDROID_NS, "targetClass")
                                    val data = parser.getAttributeValue(ANDROID_NS, "data")
                                    // Security: reject cross-package shortcut targets advertised by third-party APKs
                                    if (targetPkg == pkg) {
                                        val intent = Intent(action)
                                        if (!targetClass.isNullOrBlank()) {
                                            val fullClass = if (targetClass.startsWith(".")) {
                                                targetPkg + targetClass
                                            } else targetClass
                                            val comp = ComponentName(targetPkg, fullClass)
                                            val actInfo = runCatching { pm.getActivityInfo(comp, 0) }.getOrNull()
                                            if (actInfo != null && actInfo.exported) {
                                                intent.component = comp
                                                if (!data.isNullOrBlank()) {
                                                    val parsedUri = runCatching { Uri.parse(data) }.getOrNull()
                                                    val scheme = parsedUri?.scheme?.lowercase()
                                                    if (scheme != "content" && scheme != "file") {
                                                        intent.data = parsedUri
                                                    }
                                                }
                                                currentIntent = intent
                                            }
                                        } else {
                                            intent.setPackage(targetPkg)
                                            if (!data.isNullOrBlank()) {
                                                val parsedUri = runCatching { Uri.parse(data) }.getOrNull()
                                                val scheme = parsedUri?.scheme?.lowercase()
                                                if (scheme != "content" && scheme != "file") {
                                                    intent.data = parsedUri
                                                }
                                            }
                                            if (pm.resolveActivity(intent, 0)?.activityInfo?.let { it.packageName == pkg && it.exported } == true) {
                                                currentIntent = intent
                                            }
                                        }
                                    }
                                }
                            }
                            "extra" -> {
                                val intent = currentIntent
                                if (intent != null) {
                                    val name = parser.getAttributeValue(ANDROID_NS, "name")
                                    val value = parser.getAttributeValue(ANDROID_NS, "value")
                                    if (!name.isNullOrBlank() && value != null) {
                                        when {
                                            value.equals("true", ignoreCase = true) -> intent.putExtra(name, true)
                                            value.equals("false", ignoreCase = true) -> intent.putExtra(name, false)
                                            value.toIntOrNull() != null -> intent.putExtra(name, value.toInt())
                                            else -> intent.putExtra(name, value)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (parser.name == "shortcut" && currentId != null && currentEnabled) {
                            val label = currentShortLabel.ifBlank { currentLongLabel ?: currentId!! }
                            val iconDrawable = if (currentIconRes != 0) {
                                runCatching { res.getDrawable(currentIconRes, null) }.getOrNull()
                            } else null
                            val uri = currentIntent?.toUri(Intent.URI_INTENT_SCHEME).orEmpty()
                            if (uri.isNotBlank()) {
                                result.add(
                                    AppShortcutInfo(
                                        id = currentId!!,
                                        packageName = pkg,
                                        appLabel = appLabel,
                                        shortLabel = label,
                                        longLabel = currentLongLabel,
                                        icon = iconDrawable,
                                        intentUri = uri
                                    )
                                )
                            }
                            currentId = null
                            currentIntent = null
                        }
                    }
                }
                eventType = parser.next()
            }
        } catch (t: Throwable) {
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "Skip shortcuts XML for $pkg: ${t.message}")
            }
        } finally {
            runCatching { parser?.close() }
        }
        return result
    }

    private fun resolveXmlString(parser: XmlResourceParser, res: Resources, attr: String): String {
        val resId = parser.getAttributeResourceValue(ANDROID_NS, attr, 0)
        if (resId != 0) {
            return runCatching { res.getString(resId) }.getOrDefault("")
        }
        return parser.getAttributeValue(ANDROID_NS, attr).orEmpty()
    }

    private val appIconBitmapCache = LruCache<String, Bitmap>(48)

    fun loadAppIcon(context: Context, packageName: String): Drawable? {
        return runCatching { context.packageManager.getApplicationIcon(packageName) }.getOrNull()
    }

    /**
     * Returns a size-bounded, pre-rasterized 96x96 app icon bitmap from LruCache
     * so onDraw() at 60-120Hz never invokes PackageManager IPC or drawable decoding per frame.
     */
    fun loadAppIconBitmap(context: Context, packageName: String): Bitmap? {
        appIconBitmapCache.get(packageName)?.let { if (!it.isRecycled) return it }
        val drawable = runCatching { context.packageManager.getApplicationIcon(packageName) }.getOrNull()
            ?: return null
        val sizePx = 96
        val bmp = runCatching {
            val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            drawable.setBounds(0, 0, sizePx, sizePx)
            drawable.draw(c)
            out
        }.getOrNull() ?: return null
        appIconBitmapCache.put(packageName, bmp)
        return bmp
    }

    fun trimMemory() {
        cachedApps = null
        cachedShortcuts = null
        appIconBitmapCache.evictAll()
    }

    fun loadAppLabel(context: Context, packageName: String): String {
        return runCatching {
            val info = context.packageManager.getApplicationInfo(packageName, 0)
            context.packageManager.getApplicationLabel(info).toString()
        }.getOrDefault(packageName)
    }
}
