package ai.antigem.data.updater

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.FileProvider
import ai.antigem.R
import ai.antigem.BuildConfig
import ai.antigem.data.local.StorageSpace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit
import ai.antigem.i18n.L

private const val TAG = "AppUpdateManager"
private const val DOWNLOAD_CHANNEL_ID = "app_update_download"
private const val DOWNLOAD_NOTIFICATION_ID = 7302
private const val DEFAULT_VERSION_URL = "https://raw.githubusercontent.com/ZEEKSX7769/antigem-lg/main/version.json"
// the updater's prefs (UpdateCheckWorker keeps its "last notified" version there too)
private const val UPDATE_PREFS = "app_update_prefs"
// the version_code beta updates were turned on at (on a beta build: the beta's own, kept up to date by offNoticeDue)
private const val KEY_BETA_ON_AT = "beta_updates_on_at"
// the version_code whose "beta updates turned off" notice was shown
private const val KEY_BETA_OFF_NOTICE = "beta_updates_off_notice"
// before: a plain on/off kept for good; read once by offNoticeDue, then removed
private const val KEY_BETA_UPDATES_OLD = "beta_updates"

/**
 * "Get beta updates" (Settings > Updates). It lasts until the next stable release: a beta build always gets betas
 * (the switch can't be turned off there), and a stable build only while it is still the version the switch was turned
 * on at. So installing any newer stable version turns it off by itself, and the user turns it on again to get the
 * betas after it: no one stays on betas only because the switch was once on.
 */
object BetaUpdates {
    private fun prefs(context: Context) = context.getSharedPreferences(UPDATE_PREFS, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean =
        !BuildConfig.IS_ALPHA && (BuildConfig.IS_BETA ||
            prefs(context).getInt(KEY_BETA_ON_AT, -1) == BuildConfig.VERSION_CODE ||
            ai.antigem.data.debug.DeveloperOptions.alwaysBeta(context))

    /** Only on a stable build (on a beta the switch is locked on). */
    fun setEnabled(context: Context, enabled: Boolean) {
        if (BuildConfig.IS_ALPHA) return
        prefs(context).edit().apply {
            if (enabled) putInt(KEY_BETA_ON_AT, BuildConfig.VERSION_CODE) else remove(KEY_BETA_ON_AT)
        }.apply()
    }

    /** Beta updates were on for an older version and turned off by themselves when this stable version was installed. */
    fun turnedOffByStable(context: Context): Boolean {
        // Developer options → Always get beta updates: nothing turns them off
        if (BuildConfig.IS_ALPHA || BuildConfig.IS_BETA || ai.antigem.data.debug.DeveloperOptions.alwaysBeta(context)) return false
        val prefs = prefs(context)
        return prefs.contains(KEY_BETA_ON_AT) && prefs.getInt(KEY_BETA_ON_AT, -1) != BuildConfig.VERSION_CODE
    }

    /**
     * At app start (MainActivity): true on the first start of the stable version that turned beta updates off, so
     * the app tells the user once ([offNoticeShown] after). On a beta it notes the beta, so the next stable one tells.
     */
    fun offNoticeDue(context: Context): Boolean {
        if (BuildConfig.IS_ALPHA) return false
        val prefs = prefs(context)
        prefs.edit().apply {
            if (prefs.contains(KEY_BETA_UPDATES_OLD)) {
                // turned on before this version (old switch): it turned off with this update too
                if (prefs.getBoolean(KEY_BETA_UPDATES_OLD, false) && !prefs.contains(KEY_BETA_ON_AT)) putInt(KEY_BETA_ON_AT, 0)
                remove(KEY_BETA_UPDATES_OLD)
            }
            if (BuildConfig.IS_BETA) putInt(KEY_BETA_ON_AT, BuildConfig.VERSION_CODE)
        }.apply()
        return turnedOffByStable(context) && prefs.getInt(KEY_BETA_OFF_NOTICE, -1) != BuildConfig.VERSION_CODE
    }

    fun offNoticeShown(context: Context) {
        prefs(context).edit().putInt(KEY_BETA_OFF_NOTICE, BuildConfig.VERSION_CODE).apply()
    }
}

data class AppUpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val currentVersionCode: Int,
    val currentVersionName: String,
    val downloadUrl: String,
    val changelog: List<String>,
    val isCritical: Boolean = false
)

sealed class DownloadState {
    object Idle : DownloadState()
    data class Downloading(val progress: Float, val downloadedBytes: Long, val totalBytes: Long) : DownloadState()
    data class Completed(val file: File) : DownloadState()
    data class Error(val message: String) : DownloadState()
}

class AppUpdateManager(private val context: Context) {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()


    /**
     * Checks if a new version is available by fetching centralized version.json from GitHub.
     */
    suspend fun checkForUpdates(
        versionJsonUrl: String = DEFAULT_VERSION_URL,
        forceCheck: Boolean = false
    ): Result<AppUpdateInfo?> = withContext(Dispatchers.IO) {
        // a debug build is its own app (ai.antidev, debug key): a release APK can't install over it, so it never checks
        if (BuildConfig.DEBUG) return@withContext Result.failure(Exception("Update checks are off in debug builds."))
        try {
            val request = Request.Builder()
                .url(versionJsonUrl)
                .header("User-Agent", "antiGem-Updater/${BuildConfig.VERSION_NAME}")
                .header("Cache-Control", "no-cache")
                .build()

            val response = httpClient.newCall(request).execute()
            if (!response.isSuccessful) {
                val errorMsg = when (response.code) {
                    404 -> L.updater.appUpdateManager.versionJsonNotFoundOnGithub
                    403 -> L.updater.appUpdateManager.githubRateLimitExceededOrAccess
                    else -> "Failed to fetch version info: HTTP ${response.code} (${response.message})"
                }
                response.close()
                return@withContext Result.failure(Exception(errorMsg))
            }

            val rawJson = response.body?.string() ?: return@withContext Result.failure(Exception("Empty version response from server"))

            val release = releaseFor(JSONObject(rawJson)) ?: return@withContext Result.success(null)

            // each release (tag v<version>) has the app as AntiGem-v<version>.apk, the chroot build as
            // AntiGem-v<version>-chroot.apk and the x86_64 build as AntiGem-v<version>-x86_64.apk
            // (scripts/build_all_apks.sh): an install keeps getting its own kind
            val downloadUrl = apkUrl(release.name, BuildConfig.APK_SUFFIX)

            if (release.code > BuildConfig.VERSION_CODE && downloadUrl.isNotBlank()) {
                // Verify that the APK asset is actually published and downloadable on GitHub
                if (!isPublished(downloadUrl)) {
                    // Release is not yet fully published or APK is still building on CI
                    return@withContext Result.success(null)
                }

                Result.success(
                    AppUpdateInfo(
                        versionCode = release.code,
                        versionName = release.name,
                        currentVersionCode = BuildConfig.VERSION_CODE,
                        currentVersionName = BuildConfig.VERSION_NAME,
                        downloadUrl = downloadUrl,
                        changelog = release.changelog,
                        isCritical = release.isCritical
                    )
                )
            } else {
                Result.success(null)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to check for updates: ${e.message}", e)
            Result.failure(e)
        }
    }

    private class RemoteRelease(
        val code: Int,
        val name: String,
        val changelog: List<String>,
        val isCritical: Boolean
    )

    /** Alpha has its own package and update policy. Missing Alpha metadata means no compatible release. */
    private fun releaseFor(json: JSONObject): RemoteRelease? {
        if (BuildConfig.IS_ALPHA) {
            val alpha = json.optJSONObject("alpha") ?: return null
            val code = alpha.opt("version_code")?.toString()?.toIntOrNull() ?: return null
            val name = alpha.opt("version_name") as? String ?: return null
            if (code <= 0 || name.isBlank()) return null
            return RemoteRelease(code, name, changelogOf(alpha), alpha.optBoolean("is_critical", false))
        }

        // Beta opt-in follows the higher of stable and beta, including stable's minimum supported code.
        val critical = json.optBoolean("is_critical", false) || BuildConfig.VERSION_CODE < json.optInt("min_supported_version_code", 0)
        val stable = RemoteRelease(json.optInt("version_code", 0), json.optString("version_name", "1.0.0"), changelogOf(json), critical)
        if (!BetaUpdates.isEnabled(context)) return stable
        val beta = json.optJSONObject("beta") ?: return stable
        val betaCode = beta.optInt("version_code", 0)
        val betaName = beta.optString("version_name", "")
        return if (betaCode > stable.code && betaName.isNotBlank()) RemoteRelease(betaCode, betaName, changelogOf(beta), critical) else stable
    }

    private fun changelogOf(json: JSONObject): List<String> = when (val raw = json.opt("changelog")) {
        is org.json.JSONArray -> (0 until raw.length()).map { raw.optString(it) }
        is String -> listOf(raw)
        else -> listOf(L.updater.appUpdateManager.generalImprovementsAndBugFixes)
    }

    private fun apkUrl(versionName: String, suffix: String) =
        "https://github.com/ZEEKSX7769/antigem-lg/releases/download/v$versionName/AntiGem-v$versionName$suffix.apk"

    /** Whether the release file is on GitHub (a release is published before CI has uploaded its APKs). */
    private fun isPublished(url: String): Boolean = try {
        val probe = Request.Builder()
            .url(url)
            .head()
            .header("User-Agent", "antiGem-Updater/${BuildConfig.VERSION_NAME}")
            .build()
        httpClient.newCall(probe).execute().use { it.isSuccessful || it.isRedirect }
    } catch (_: Exception) {
        false
    }

    /**
     * The chroot build (AntiGem-v<version>-chroot.apk) for an install of the normal build, which has no Ubuntu chroot:
     * try the newest compatible release first, then this app's own version. Both use the same package and key.
     */
    suspend fun findChrootBuild(versionJsonUrl: String = DEFAULT_VERSION_URL): Result<String> = withContext(Dispatchers.IO) {
        try {
            val latest = runCatching {
                val request = Request.Builder()
                    .url(versionJsonUrl)
                    .header("User-Agent", "antiGem-Updater/${BuildConfig.VERSION_NAME}")
                    .header("Cache-Control", "no-cache")
                    .build()
                httpClient.newCall(request).execute().use { r ->
                    if (!r.isSuccessful) null else releaseFor(JSONObject(r.body?.string().orEmpty()))
                }
            }.getOrNull()
            val versions = buildList {
                if (latest != null && latest.code >= BuildConfig.VERSION_CODE && latest.name.isNotBlank()) add(latest.name)
                add(BuildConfig.VERSION_NAME)
            }.distinct()
            val url = versions.map { apkUrl(it, "-chroot") }.firstOrNull { isPublished(it) }
            if (url != null) Result.success(url)
            else Result.failure(Exception("The chroot build of AntiGem ${versions.first()} is not on GitHub yet. Try again later, or open the releases page."))
        } catch (e: Exception) {
            Log.e(TAG, "Chroot build lookup failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    /**
     * Downloads the APK file to cache directory with live progress updates and a progress notification.
     */
    suspend fun downloadApk(
        downloadUrl: String,
        onProgress: (Float, Long, Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val appName = appLabel()
        var targetFile: File? = null
        var notified = false
        try {
            notifyDownloadPreparing(appName)
            notified = true

            val request = Request.Builder()
                .url(downloadUrl)
                .header("User-Agent", "antiGem-Updater/${BuildConfig.VERSION_NAME}")
                .build()

            val response = httpClient.newCall(request).execute()
            if (!response.isSuccessful) {
                response.close()
                val message = "Download failed: HTTP ${response.code}"
                notifyDownloadFailed(appName, message)
                return@withContext Result.failure(Exception(message))
            }

            val body = response.body ?: run {
                val message = "Empty download body"
                notifyDownloadFailed(appName, message)
                return@withContext Result.failure(Exception(message))
            }
            val totalBytes = body.contentLength()

            // private cache, not externalCacheDir: on Android 10 and older other apps could swap the file there before
            // the installer opens it (it reaches the installer through the FileProvider either way)
            val targetDir = context.cacheDir
            // the APK, and Android's installer copies it once more while it installs
            if (totalBytes > 0) {
                StorageSpace.shortage(targetDir, totalBytes * 2 + StorageSpace.MARGIN_BYTES, L.updater.appUpdateManager.theUpdate)?.let {
                    response.close()
                    notifyDownloadFailed(appName, it)
                    return@withContext Result.failure(Exception(it))
                }
            }
            val apkFile = File(targetDir, "antiGem_update_${System.currentTimeMillis()}.apk")
            targetFile = apkFile

            var lastPercent = -1
            var lastNotifyAt = 0L
            body.byteStream().use { input ->
                apkFile.outputStream().use { output ->
                    val buffer = ByteArray(32 * 1024)
                    var bytesRead: Int
                    var downloadedBytes = 0L

                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        output.write(buffer, 0, bytesRead)
                        downloadedBytes += bytesRead

                        val progress = if (totalBytes > 0) {
                            (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                        val percent = if (totalBytes > 0) {
                            ((downloadedBytes * 100) / totalBytes).toInt().coerceIn(0, 100)
                        } else 0
                        val now = System.currentTimeMillis()
                        if (totalBytes > 0) {
                            if (percent != lastPercent && (now - lastNotifyAt >= 200 || downloadedBytes >= totalBytes)) {
                                lastPercent = percent
                                lastNotifyAt = now
                                notifyDownloadProgress(appName, percent, downloadedBytes, totalBytes)
                            }
                        } else if (now - lastNotifyAt >= 500) {
                            lastNotifyAt = now
                            notifyDownloadProgress(appName, 0, downloadedBytes, 0)
                        }
                        withContext(Dispatchers.Main) {
                            onProgress(progress, downloadedBytes, totalBytes)
                        }
                    }
                    output.flush()
                }
            }
            response.close()
            notifyDownloadComplete(appName)
            Result.success(apkFile)
        } catch (e: kotlinx.coroutines.CancellationException) {
            if (notified) cancelDownloadNotification()
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Download APK error: ${e.message}", e)
            if (StorageSpace.isOutOfSpace(e)) {
                targetFile?.delete()
                val message = StorageSpace.outOfSpaceMessage(L.updater.appUpdateManager.theUpdate)
                notifyDownloadFailed(appName, message)
                return@withContext Result.failure(Exception(message))
            }
            targetFile?.delete()
            notifyDownloadFailed(appName, e.message ?: e.javaClass.simpleName)
            Result.failure(e)
        }
    }

    // ---------------- download progress notification ----------------

    private fun appLabel(): String = runCatching {
        context.applicationInfo.loadLabel(context.packageManager).toString()
    }.getOrDefault("AntiGem")

    private fun notificationsEnabled(): Boolean =
        runCatching { NotificationManagerCompat.from(context).areNotificationsEnabled() }.getOrDefault(false)

    private fun ensureDownloadChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val nm = context.getSystemService(NotificationManager::class.java)
                if (nm != null && nm.getNotificationChannel(DOWNLOAD_CHANNEL_ID) == null) {
                    nm.createNotificationChannel(NotificationChannel(
                        DOWNLOAD_CHANNEL_ID,
                        L.updater.downloadProgress.channelName,
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = L.updater.downloadProgress.channelDescription
                    })
                }
            }
        }
    }

    private fun downloadContentIntent(): PendingIntent? {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP) ?: return null
        return PendingIntent.getActivity(context, 0, launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun downloadBuilder(appName: String, title: String, text: String): NotificationCompat.Builder {
        ensureDownloadChannel()
        return NotificationCompat.Builder(context, DOWNLOAD_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_antigem)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(downloadContentIntent())
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOnlyAlertOnce(true)
    }

    private fun postDownloadNotification(notification: android.app.Notification) {
        if (!notificationsEnabled()) return
        try {
            NotificationManagerCompat.from(context).notify(DOWNLOAD_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
        }
    }

    private fun mbText(bytes: Long): String = "%.1f".format(bytes / 1_000_000.0)

    private fun notifyDownloadPreparing(appName: String) {
        if (!notificationsEnabled()) return
        postDownloadNotification(
            downloadBuilder(appName, L.updater.downloadProgress.title(appName), L.updater.downloadProgress.preparing)
                .setOngoing(true)
                .setProgress(0, 0, true)
                .setCategory(NotificationCompat.CATEGORY_PROGRESS)
                .build()
        )
    }

    private fun notifyDownloadProgress(appName: String, percent: Int, downloaded: Long, total: Long) {
        if (!notificationsEnabled()) return
        val text = if (total > 0) {
            L.updater.downloadProgress.text(percent, mbText(downloaded), mbText(total))
        } else {
            L.updater.downloadProgress.unknownSize(mbText(downloaded))
        }
        val builder = downloadBuilder(appName, L.updater.downloadProgress.title(appName), text)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
        if (total > 0) builder.setProgress(100, percent, false)
        else builder.setProgress(0, 0, true)
        postDownloadNotification(builder.build())
    }

    private fun notifyDownloadComplete(appName: String) {
        if (!notificationsEnabled()) return
        postDownloadNotification(
            downloadBuilder(appName, L.updater.downloadProgress.completeTitle(appName), L.updater.downloadProgress.completeText)
                .setOngoing(false)
                .setAutoCancel(true)
                .setProgress(0, 0, false)
                .build()
        )
    }

    private fun notifyDownloadFailed(appName: String, message: String) {
        if (!notificationsEnabled()) return
        postDownloadNotification(
            downloadBuilder(appName, L.updater.downloadProgress.failedTitle(appName), L.updater.downloadProgress.failedText(message))
                .setOngoing(false)
                .setAutoCancel(true)
                .setProgress(0, 0, false)
                .build()
        )
    }

    private fun cancelDownloadNotification() {
        runCatching { NotificationManagerCompat.from(context).cancel(DOWNLOAD_NOTIFICATION_ID) }
    }

    /**
     * Launches the system Package Installer using FileProvider.
     */
    fun installApk(apkFile: File): Boolean {
        return try {
            val authority = "${context.packageName}.fileprovider"
            val apkUri = FileProvider.getUriForFile(context, authority, apkFile)

            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                clipData = ClipData.newRawUri("AntiGem update", apkUri)
            }

            // Android 8.0+ Unknown sources permission check
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (!context.packageManager.canRequestPackageInstalls()) {
                    val manageIntent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                        data = Uri.parse("package:${context.packageName}")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(manageIntent)
                    return false
                }
            }

            val pm = context.packageManager
            val grant = Intent.FLAG_GRANT_READ_URI_PERMISSION
            val installers = buildSet {
                addAll(listOf(
                    "com.android.packageinstaller",
                    "com.google.android.packageinstaller",
                    "com.miui.packageinstaller",
                    "com.lbe.security.miui",
                    "com.miui.securitycenter",
                    "com.android.systemui"
                ))
                runCatching { pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY) }
                    .getOrDefault(emptyList()).forEach { add(it.activityInfo.packageName) }
            }
            for (pkg in installers) {
                if (pkg == context.packageName) continue
                runCatching { context.grantUriPermission(pkg, apkUri, grant) }
            }
            try {
                context.startActivity(intent)
            } catch (_: android.content.ActivityNotFoundException) {
                val fallback = Intent(Intent.ACTION_INSTALL_PACKAGE).apply {
                    setDataAndType(apkUri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    clipData = ClipData.newRawUri("AntiGem update", apkUri)
                }
                context.startActivity(fallback)
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch package installer: ${e.message}", e)
            false
        }
    }
}
