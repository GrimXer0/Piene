package com.piene.app.engine

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.SigningInfo
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.piene.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

data class ReleaseInfo(
    val tagName: String,
    val versionName: String,
    val title: String,
    val notes: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
    val apkFileName: String,
    val apkSizeBytes: Long
)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val currentVersion: String) : UpdateState
    data class Available(val release: ReleaseInfo, val currentVersion: String) : UpdateState
    data class Downloading(
        val release: ReleaseInfo,
        val progress: Float,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : UpdateState
    data class PermissionRequired(val release: ReleaseInfo) : UpdateState
    data class Error(val message: String, val releaseUrl: String = AppUpdater.RELEASES_PAGE_URL) : UpdateState
}

object AppUpdater {
    const val REPO_OWNER = "GrimXer0"
    const val REPO_NAME = "Piene"
    const val LATEST_RELEASE_API = "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases/latest"
    const val RELEASES_PAGE_URL = "https://github.com/$REPO_OWNER/$REPO_NAME/releases"
    private const val REPO_URL_PREFIX = "https://github.com/$REPO_OWNER/$REPO_NAME/"
    private const val MAX_APK_SIZE_BYTES = 100L * 1024L * 1024L // 100 MB hard cap

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    fun currentVersionName(context: Context): String {
        return runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: BuildConfig.VERSION_NAME
    }

    suspend fun checkForUpdates(context: Context, silent: Boolean = false) {
        if (_state.value is UpdateState.Checking || _state.value is UpdateState.Downloading) return
        val currentVersion = currentVersionName(context)
        if (!silent) {
            _state.value = UpdateState.Checking
        }

        val result = withContext(Dispatchers.IO) {
            fetchLatestRelease(currentVersion)
        }

        result.onSuccess { release ->
            if (isNewerVersion(release.versionName, currentVersion)) {
                _state.value = UpdateState.Available(release, currentVersion)
            } else if (!silent) {
                _state.value = UpdateState.UpToDate(currentVersion)
            }
        }.onFailure { err ->
            if (!silent) {
                _state.value = UpdateState.Error(err.message ?: "Couldn't check GitHub for updates.")
            }
        }
    }

    suspend fun downloadAndInstall(context: Context, release: ReleaseInfo) {
        if (!context.packageManager.canRequestPackageInstalls()) {
            _state.value = UpdateState.PermissionRequired(release)
            openUnknownSourcesSettings(context)
            return
        }

        val downloadUrl = release.apkDownloadUrl
        if (downloadUrl.isNullOrBlank()) {
            openReleasePage(context, release.htmlUrl)
            return
        }

        _state.value = UpdateState.Downloading(
            release = release,
            progress = 0f,
            downloadedBytes = 0L,
            totalBytes = release.apkSizeBytes
        )

        val result = withContext(Dispatchers.IO) {
            downloadApkFile(context, release, downloadUrl)
        }

        result.onSuccess { apkFile ->
            _state.value = UpdateState.Available(release, currentVersionName(context))
            runCatching {
                launchApkInstaller(context, apkFile)
            }.onFailure { err ->
                _state.value = UpdateState.Error(
                    message = err.message ?: "Could not launch the system package installer.",
                    releaseUrl = release.htmlUrl
                )
            }
        }.onFailure { err ->
            _state.value = UpdateState.Error(
                message = err.message ?: "Failed to download update APK.",
                releaseUrl = release.htmlUrl
            )
        }
    }

    fun openUnknownSourcesSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun openReleasePage(context: Context, url: String = RELEASES_PAGE_URL) {
        val safeUrl = sanitizeReleasePageUrl(url)
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    private fun sanitizeReleasePageUrl(url: String): String {
        val parsed = runCatching { URL(url) }.getOrNull() ?: return RELEASES_PAGE_URL
        return if (
            parsed.protocol.equals("https", ignoreCase = true) &&
            parsed.host.equals("github.com", ignoreCase = true) &&
            !parsed.path.contains("..") &&
            url.startsWith(REPO_URL_PREFIX, ignoreCase = false)
        ) {
            url
        } else {
            RELEASES_PAGE_URL
        }
    }

    private fun isAllowedDownloadUrl(rawUrl: String): Boolean {
        val parsed = runCatching { URL(rawUrl) }.getOrNull() ?: return false
        if (!parsed.protocol.equals("https", ignoreCase = true)) return false
        return parsed.host.lowercase() in ALLOWED_DOWNLOAD_HOSTS
    }

    private val ALLOWED_DOWNLOAD_HOSTS = setOf(
        "github.com",
        "api.github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "github-releases.githubusercontent.com"
    )

    private fun fetchLatestRelease(currentVersion: String): Result<ReleaseInfo> = runCatching {
        val conn = (URL(LATEST_RELEASE_API).openConnection() as HttpsURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 15_000
            instanceFollowRedirects = false
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            setRequestProperty("User-Agent", "Piene-Android/$currentVersion")
        }

        try {
            val code = conn.responseCode
            if (code == 404) {
                throw IllegalStateException("No public GitHub release found yet.")
            }
            if (code == 403) {
                throw IllegalStateException("GitHub API rate limit reached. Try again later.")
            }
            if (code !in 200..299) {
                throw IllegalStateException("GitHub returned HTTP $code.")
            }

            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val tagName = json.optString("tag_name", "").trim()
            if (tagName.isBlank()) {
                throw IllegalStateException("Latest GitHub release has no version tag.")
            }
            val normalizedVersion = tagName.removePrefix("v").removePrefix("V").trim()
            val title = json.optString("name", "").trim().ifBlank { "Piene $tagName" }
            val notes = json.optString("body", "").trim()
            val htmlUrl = sanitizeReleasePageUrl(json.optString("html_url", RELEASES_PAGE_URL))

            var apkUrl: String? = null
            var apkName = "Piene-$normalizedVersion-release.apk"
            var apkSize = 0L

            val assets = json.optJSONArray("assets")
            if (assets != null) {
                var fallbackUrl: String? = null
                var fallbackName: String? = null
                var fallbackSize = 0L
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name", "")
                    val url = asset.optString("browser_download_url", "")
                    val size = asset.optLong("size", 0L)
                    if (name.endsWith(".apk", ignoreCase = true) && isAllowedDownloadUrl(url)) {
                        if (name.contains("release", ignoreCase = true)) {
                            apkUrl = url
                            apkName = name
                            apkSize = size
                            break
                        } else if (fallbackUrl == null) {
                            fallbackUrl = url
                            fallbackName = name
                            fallbackSize = size
                        }
                    }
                }
                if (apkUrl == null && fallbackUrl != null) {
                    apkUrl = fallbackUrl
                    apkName = fallbackName ?: apkName
                    apkSize = fallbackSize
                }
            }

            ReleaseInfo(
                tagName = tagName,
                versionName = normalizedVersion,
                title = title,
                notes = notes,
                htmlUrl = htmlUrl,
                apkDownloadUrl = apkUrl,
                apkFileName = apkName,
                apkSizeBytes = apkSize
            )
        } finally {
            conn.disconnect()
        }
    }

    private fun downloadApkFile(context: Context, release: ReleaseInfo, downloadUrl: String): Result<File> = runCatching {
        if (!isAllowedDownloadUrl(downloadUrl)) {
            throw SecurityException("Refusing to download APK from untrusted host.")
        }
        if (release.apkSizeBytes > MAX_APK_SIZE_BYTES) {
            throw IllegalStateException("Update APK exceeds maximum allowed size.")
        }

        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        // Clean up any stale cached APKs
        updatesDir.listFiles()?.forEach { runCatching { it.delete() } }

        val tempFile = File(updatesDir, "update.apk.tmp")
        val finalFile = File(updatesDir, "update.apk")

        val conn = openFollowingRedirects(downloadUrl, currentVersionName(context))
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("Download failed (HTTP $code).")
            }
            val total = conn.contentLengthLong.takeIf { it > 0L } ?: release.apkSizeBytes
            if (total > MAX_APK_SIZE_BYTES) {
                throw IllegalStateException("Update APK exceeds maximum allowed size.")
            }
            var downloaded = 0L
            var lastEmit = 0L

            conn.inputStream.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        downloaded += read
                        if (downloaded > MAX_APK_SIZE_BYTES) {
                            throw IllegalStateException("Update APK exceeded maximum allowed size during download.")
                        }
                        output.write(buffer, 0, read)
                        val now = System.currentTimeMillis()
                        if (now - lastEmit >= 80L || (total > 0L && downloaded >= total)) {
                            lastEmit = now
                            val frac = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                            _state.value = UpdateState.Downloading(
                                release = release,
                                progress = frac,
                                downloadedBytes = downloaded,
                                totalBytes = total
                            )
                        }
                    }
                    output.flush()
                }
            }

            if (release.apkSizeBytes > 0L && downloaded != release.apkSizeBytes) {
                throw IllegalStateException("Downloaded APK size mismatch (expected ${release.apkSizeBytes}, got $downloaded).")
            }

            if (finalFile.exists()) finalFile.delete()
            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }

            verifyDownloadedApk(context, finalFile)
            finalFile
        } catch (t: Throwable) {
            runCatching { tempFile.delete() }
            runCatching { finalFile.delete() }
            throw t
        } finally {
            conn.disconnect()
            if (tempFile.exists()) runCatching { tempFile.delete() }
        }
    }

    private fun verifyDownloadedApk(context: Context, apkFile: File) {
        val pm = context.packageManager
        val archiveInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(
                apkFile.absolutePath,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
        } ?: throw SecurityException("Downloaded file is not a valid Android APK.")

        if (archiveInfo.packageName != context.packageName) {
            throw SecurityException("APK package name mismatch (${archiveInfo.packageName}).")
        }

        val installedInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(
                context.packageName,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        }

        if (archiveInfo.longVersionCode <= installedInfo.longVersionCode) {
            throw SecurityException("Refusing to install same or older version (${archiveInfo.longVersionCode}).")
        }

        val installedDigests = extractSigningCertDigests(installedInfo.signingInfo)
        val archiveDigests = extractSigningCertDigests(archiveInfo.signingInfo)
        if (installedDigests.isEmpty() || archiveDigests.isEmpty() || installedDigests.intersect(archiveDigests).isEmpty()) {
            throw SecurityException("Update APK signature does not match the installed app.")
        }
    }

    private fun extractSigningCertDigests(signingInfo: SigningInfo?): Set<String> {
        if (signingInfo == null) return emptySet()
        val sigs = if (signingInfo.hasMultipleSigners()) {
            signingInfo.apkContentsSigners
        } else {
            signingInfo.signingCertificateHistory
        } ?: return emptySet()
        val md = MessageDigest.getInstance("SHA-256")
        return sigs.map { sig ->
            md.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    private fun openFollowingRedirects(startUrl: String, currentVersion: String): HttpsURLConnection {
        var url = startUrl
        var redirects = 0
        while (redirects < 6) {
            if (!isAllowedDownloadUrl(url)) {
                throw SecurityException("Blocked redirect to untrusted host.")
            }
            val conn = (URL(url).openConnection() as HttpsURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = false
                setRequestProperty("Accept", "application/octet-stream")
                setRequestProperty("User-Agent", "Piene-Android/$currentVersion")
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (loc.isNullOrBlank()) throw IllegalStateException("Redirect missing Location header.")
                url = URL(URL(url), loc).toString()
                redirects++
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many redirects while downloading APK.")
    }

    private fun launchApkInstaller(context: Context, apkFile: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        // Strictly scope to the privileged system package installer holding INSTALL_PACKAGES
        val pm = context.packageManager
        val sysInstallerPkg = runCatching {
            pm.queryIntentActivities(intent, 0)
                .firstOrNull { ri ->
                    val pkg = ri.activityInfo.packageName
                    val isSystem = (ri.activityInfo.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                    isSystem && pm.checkPermission("android.permission.INSTALL_PACKAGES", pkg) == PackageManager.PERMISSION_GRANTED
                }
                ?.activityInfo?.packageName
        }.getOrNull() ?: throw SecurityException("System package installer not found.")

        intent.setPackage(sysInstallerPkg)
        context.startActivity(intent)
    }

    internal fun isNewerVersion(remote: String, current: String): Boolean {
        val rParts = parseVersionParts(remote)
        val cParts = parseVersionParts(current)
        val maxLen = maxOf(rParts.size, cParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val c = cParts.getOrElse(i) { 0 }
            if (r != c) return r > c
        }
        return false
    }

    private fun parseVersionParts(raw: String): List<Int> {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V").substringBefore("-")
        return cleaned.split(".").map { seg ->
            seg.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
        }
    }
}
