package ai.antigem.data.adb

import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.net.Uri
import android.os.IBinder
import android.os.Parcel
import android.os.ParcelFileDescriptor
import android.provider.Settings
import android.util.Log
import ai.antigem.BuildConfig
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import kotlin.coroutines.resume

/**
 * Shizuku mode: commands run as the shell user (or root, when Shizuku was started with root) through Shizuku, with no
 * adb pairing. AntiGem asks Shizuku for permission once; then Shizuku starts [DeviceShellService] (from this APK) in a
 * process of its own, which runs the commands.
 *
 * Shizuku itself has to be running: without root it stops at every reboot and is started again in the Shizuku app.
 */
object ShizukuShell {
    private const val TAG = "ShizukuShell"
    const val PACKAGE = "moe.shizuku.privileged.api"
    private const val PERMISSION_REQUEST = 4320

    /** Shizuku-Next v14.0.44-next is the minimum release targeted by this phone-control build. */
    const val NEXT_VERSION_NAME = "14.0.44-next"
    const val NEXT_VERSION_CODE = 2304
    const val NEXT_RELEASE_URL = "https://github.com/rushiranpise/Shizuku-Next/releases/tag/v14.0.44-next"
    const val NEXT_APK_URL = "https://github.com/rushiranpise/Shizuku-Next/releases/download/v14.0.44-next/shizuku-v14.0.44-next.apk"
    const val DOWNLOAD_URL = NEXT_RELEASE_URL

    /** Bundled Shizuku-Next v14.0.44-next APK: asset path inside the APK and its SHA-256. */
    const val BUNDLED_ASSET = "shizuku/shizuku-v14.0.44-next.apk"
    const val BUNDLED_APK_NAME = "shizuku-v14.0.44-next.apk"
    const val BUNDLED_SHA256 = "aa878ddae689c1b2417e1d6b13432ffa073b09df381b5baa5f42aca04d80d065"
    private const val APK_MIME = "application/vnd.android.package-archive"

    data class Status(
        /** The Shizuku app is installed. Not needed when another app (e.g. FolkPatch) runs a Shizuku service. */
        val installed: Boolean = false,
        /**
         * The Shizuku app is installed but frozen, disabled, suspended or hidden: Shizuku counts as off then, even when
         * a Shizuku server process still answers (a leftover one keeps running when the app is frozen).
         */
        val appOff: Boolean = false,
        /** Shizuku's service is running (its binder answers). */
        val running: Boolean = false,
        /** Shizuku older than v11: its API is not supported. */
        val tooOld: Boolean = false,
        val granted: Boolean = false,
        /** The user tapped Deny in Shizuku's permission dialog (cleared by the next request). */
        val denied: Boolean = false,
        /** 0 when Shizuku runs as root, 2000 as the shell user, -1 unknown. */
        val uid: Int = -1,
        /** Shizuku API level reported by the binder. */
        val version: Int = 0,
        /** Human-readable app version, e.g. "14.0.44-next". */
        val versionName: String = "",
        /** App package version code (2304 for Shizuku-Next v14.0.44-next). */
        val versionCode: Int = 0,
        /** True when the installed app is a Shizuku-Next build ("-next" version suffix). */
        val isNext: Boolean = false,
        /** Shizuku-Next builds older than v14.0.44-next cannot guarantee the virtual-display APIs. */
        val nextSupported: Boolean = true
    ) {
        val ready: Boolean get() = running && !tooOld && granted && nextSupported
        val userLabel: String get() = when (uid) { 0 -> "root"; 2000 -> "shell"; -1 -> "unknown"; else -> "uid $uid" }
        /** Short line for UI cards, e.g. "Shizuku-Next 14.0.47-next · shell". */
        val displayLabel: String
            get() = buildString {
                append(if (isNext) "Shizuku-Next" else "Shizuku")
                if (versionName.isNotEmpty()) append(' ').append(versionName)
                append(" · ").append(userLabel)
            }
    }

    private val _status = MutableStateFlow(Status())
    val status: StateFlow<Status> = _status.asStateFlow()

    private lateinit var appContext: Context
    private val bindLock = Mutex()
    @Volatile private var service: IBinder? = null
    private var connection: ServiceConnection? = null

    fun init(context: Context) {
        if (::appContext.isInitialized) return
        appContext = context.applicationContext
        runCatching {
            // Shizuku hands its binder to the app's ShizukuProvider when either of them starts
            Shizuku.addBinderReceivedListenerSticky { refresh() }
            Shizuku.addBinderDeadListener {
                service = null
                refresh()
            }
            Shizuku.addRequestPermissionResultListener { requestCode, result ->
                if (requestCode == PERMISSION_REQUEST) refresh(denied = result != PackageManager.PERMISSION_GRANTED)
            }
        }.onFailure { Log.w(TAG, "Shizuku listeners: ${it.message}") }
        refresh()
    }

    fun isInstalled(context: Context = appContext): Boolean = appState(context) != AppState.MISSING

    private enum class AppState { MISSING, OFF, ON }

    /** Whether the Shizuku app is installed for this user, and turned on (not frozen, disabled, suspended or hidden). */
    @Suppress("DEPRECATION")
    private fun appState(context: Context): AppState {
        val pm = context.packageManager
        // hidden (frozen by "hide") apps are only found with MATCH_UNINSTALLED_PACKAGES
        val info = runCatching { pm.getApplicationInfo(PACKAGE, PackageManager.MATCH_UNINSTALLED_PACKAGES) }.getOrNull() ?: return AppState.MISSING
        if (info.flags and android.content.pm.ApplicationInfo.FLAG_INSTALLED == 0) return AppState.MISSING
        val hidden = runCatching { pm.getApplicationInfo(PACKAGE, 0) }.isFailure
        val setting = runCatching { pm.getApplicationEnabledSetting(PACKAGE) }.getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
        val disabled = !info.enabled || setting == PackageManager.COMPONENT_ENABLED_STATE_DISABLED ||
            setting == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER || setting == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED
        val suspended = info.flags and android.content.pm.ApplicationInfo.FLAG_SUSPENDED != 0
        return if (hidden || disabled || suspended) AppState.OFF else AppState.ON
    }

    fun refresh(denied: Boolean? = null) {
        if (!::appContext.isInitialized) return
        val app = appState(appContext)
        val appOff = app == AppState.OFF
        if (appOff && !_status.value.appOff) {
            // turned off while our helpers run: stop them too
            stopHelper()
            stopVScreenHelper()
        }
        val running = !appOff && runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        val tooOld = running && runCatching { Shizuku.isPreV11() }.getOrDefault(false)
        val usable = running && !tooOld
        val granted = usable && runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }.getOrDefault(false)
        val pkgInfo = if (app == AppState.MISSING) null else runCatching {
            @Suppress("DEPRECATION")
            appContext.packageManager.getPackageInfo(PACKAGE, 0)
        }.getOrNull()
        val appVersionName = pkgInfo?.versionName.orEmpty()
        val appVersionCode = pkgInfo?.versionCode ?: 0
        val isNext = appVersionName.endsWith("-next", ignoreCase = true)
        val nextSupported = !isNext || appVersionCode >= NEXT_VERSION_CODE
        _status.value = Status(
            installed = app != AppState.MISSING,
            appOff = appOff,
            running = running,
            tooOld = tooOld,
            granted = granted,
            denied = !granted && (denied ?: _status.value.denied),
            uid = if (usable) runCatching { Shizuku.getUid() }.getOrDefault(-1) else -1,
            version = if (usable) runCatching { Shizuku.getVersion() }.getOrDefault(0) else 0,
            versionName = appVersionName,
            versionCode = appVersionCode,
            isNext = isNext,
            nextSupported = nextSupported
        )
    }

    /** Shows Shizuku's permission dialog. False when Shizuku isn't running (nothing to ask). */
    fun requestPermission(): Boolean {
        refresh(denied = false)
        val s = _status.value
        if (!s.running || s.tooOld) return false
        if (s.granted) return true
        return runCatching { Shizuku.requestPermission(PERMISSION_REQUEST); true }
            .onFailure { Log.w(TAG, "requestPermission: ${it.message}") }.getOrDefault(false)
    }

    /** What happened when an app or installer was requested. */
    sealed class InstallOutcome {
        object InstallerOpened : InstallOutcome()
        object NeedsUnknownSources : InstallOutcome()
        object BundledMissing : InstallOutcome()
        object AppOpened : InstallOutcome()
        object AppInfoOpened : InstallOutcome()
        data class Failed(val message: String) : InstallOutcome()
    }

    /**
     * Opens the Shizuku-Next app; its App info when it is turned off (to turn it on). When the app is missing, or an
     * installed Shizuku-Next build is older than v14.0.44-next, opens Android's installer for the bundled
     * `shizuku-v14.0.44-next.apk`.
     */
    suspend fun openShizuku(context: Context = appContext): InstallOutcome {
        refresh()
        val state = appState(context)
        val s = _status.value
        val needsBundled = state == AppState.MISSING || (state == AppState.ON && s.isNext && !s.nextSupported)
        if (needsBundled) return installBundled(context)
        val intent = when (state) {
            AppState.ON -> context.packageManager.getLaunchIntentForPackage(PACKAGE)
            AppState.OFF -> Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", PACKAGE, null))
            AppState.MISSING -> null
        } ?: return InstallOutcome.Failed("Shizuku-Next has no launchable activity")
        return try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            if (state == AppState.ON) InstallOutcome.AppOpened else InstallOutcome.AppInfoOpened
        } catch (e: Exception) {
            Log.w(TAG, "openShizuku: ${e.message}")
            InstallOutcome.Failed(e.message ?: e.javaClass.simpleName)
        }
    }

    /** True when the bundled Shizuku-Next v14.0.44-next APK is packaged in this build. */
    fun hasBundledApk(context: Context = appContext): Boolean =
        runCatching { context.assets.open(BUNDLED_ASSET).close(); true }.getOrDefault(false)

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * Copies the bundled Shizuku-Next APK into filesDir (shareable through AntiGem's FileProvider) and returns it,
     * verifying SHA-256; null when the asset is missing or corrupt. Runs off the main thread.
     */
    suspend fun bundledApkFile(context: Context = appContext): File? = withContext(Dispatchers.IO) {
        if (!hasBundledApk(context)) return@withContext null
        val dir = File(context.filesDir, "shizuku").apply { mkdirs() }
        val out = File(dir, BUNDLED_APK_NAME)
        if (out.isFile && out.length() > 0 && runCatching { sha256(out) }.getOrNull() == BUNDLED_SHA256) {
            return@withContext out
        }
        val tmp = File(dir, "$BUNDLED_APK_NAME.tmp")
        runCatching {
            context.assets.open(BUNDLED_ASSET).use { input ->
                tmp.outputStream().use { output -> input.copyTo(output) }
            }
            if (sha256(tmp) != BUNDLED_SHA256) {
                tmp.delete()
                return@withContext null
            }
            if (out.exists()) out.delete()
            if (!tmp.renameTo(out)) {
                tmp.copyTo(out, overwrite = true)
                tmp.delete()
            }
            out
        }.onFailure { Log.w(TAG, "bundledApkFile: ${it.message}") }.getOrNull()
    }

    /**
     * Opens Android's package installer for the bundled Shizuku-Next v14.0.44-next APK. When AntiGem may not install
     * unknown apps yet, opens that system setting first so the user can allow it and tap again. The content URI is
     * granted to the resolved installers (and MIUI's package installer) with ClipData so the installer can read it.
     */
    suspend fun installBundled(context: Context = appContext): InstallOutcome {
        val apk = bundledApkFile(context) ?: return InstallOutcome.BundledMissing
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()) {
            return try {
                context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                InstallOutcome.NeedsUnknownSources
            } catch (e: Exception) {
                Log.w(TAG, "installBundled unknown sources: ${e.message}")
                InstallOutcome.Failed(e.message ?: "Could not open unknown app sources settings")
            }
        }
        return try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
            val pm = context.packageManager
            val view = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, APK_MIME)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                clipData = ClipData.newRawUri(BUNDLED_APK_NAME, uri)
            }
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
                runCatching { pm.queryIntentActivities(view, PackageManager.MATCH_DEFAULT_ONLY) }
                    .getOrDefault(emptyList()).forEach { add(it.activityInfo.packageName) }
            }
            for (pkg in installers) {
                if (pkg == context.packageName) continue
                runCatching { context.grantUriPermission(pkg, uri, grant) }
            }
            try {
                context.startActivity(view)
            } catch (_: android.content.ActivityNotFoundException) {
                val fallback = Intent(Intent.ACTION_INSTALL_PACKAGE).apply {
                    setDataAndType(uri, APK_MIME)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    clipData = ClipData.newRawUri(BUNDLED_APK_NAME, uri)
                }
                context.startActivity(fallback)
            }
            InstallOutcome.InstallerOpened
        } catch (e: Exception) {
            Log.w(TAG, "installBundled: ${e.message}")
            InstallOutcome.Failed(e.message ?: e.javaClass.simpleName)
        }
    }

    /** Why commands can't run through Shizuku now, or null when they can. */
    fun notReadyMessage(): String? {
        refresh()
        val s = _status.value
        // the service counts, not the app: root managers like FolkPatch run their own Shizuku service without the
        // Shizuku app, so a missing app only matters when no service answers either
        return when {
            s.appOff -> "The Shizuku app is frozen or turned off. Ask the user to turn it back on (unfreeze it) and start Shizuku, or to pick ADB or Root in AntiGem → Settings → ADB Connect."
            !s.running && !s.installed -> "No Shizuku service found. Install Shizuku (${DOWNLOAD_URL}) and start it, or turn on the Shizuku service of the root manager (e.g. FolkPatch); then allow AntiGem in AntiGem → Settings → ADB Connect → Shizuku."
            !s.running -> "Shizuku is not running. Open the Shizuku-Next app ($NEXT_VERSION_NAME or newer) and start it (after every reboot unless the phone is rooted)."
            s.tooOld -> "This Shizuku is too old (before v11). Update to Shizuku-Next v$NEXT_VERSION_NAME or newer: $NEXT_RELEASE_URL"
            s.isNext && !s.nextSupported -> "Shizuku-Next ${s.versionName} is older than the required v$NEXT_VERSION_NAME (code $NEXT_VERSION_CODE). Update from $NEXT_RELEASE_URL"
            !s.granted && !s.installed -> "AntiGem has no Shizuku permission yet. Open AntiGem → Settings → ADB Connect → Shizuku and tap Allow AntiGem; if no dialog appears, allow AntiGem in the authorized apps list of the app that runs the Shizuku service (e.g. FolkPatch)."
            !s.granted -> "AntiGem has no Shizuku permission yet. Open AntiGem → Settings → ADB Connect → Shizuku and tap Grant."
            else -> null
        }
    }

    // ---------------- the helper service ----------------

    private fun serviceArgs(): Shizuku.UserServiceArgs = userServiceArgs(DeviceShellService::class.java.name, "device_shell")

    private fun userServiceArgs(className: String, tag: String): Shizuku.UserServiceArgs {
        // a new APK (update or debug install) must replace a helper still running the old code
        val updated = runCatching { appContext.packageManager.getPackageInfo(appContext.packageName, 0).lastUpdateTime }.getOrDefault(0L)
        return Shizuku.UserServiceArgs(ComponentName(appContext.packageName, className))
            .tag(tag)
            .processNameSuffix(tag)
            .daemon(false)
            .debuggable(BuildConfig.DEBUG)
            .version(((updated / 1000) % Int.MAX_VALUE).toInt())
    }

    /** The running helper, started (and waited for) when needed. */
    private suspend fun helper(): IBinder = bindLock.withLock {
        notReadyMessage()?.let { throw IllegalStateException(it) }
        service?.takeIf { it.pingBinder() }?.let { return it }
        bindUserService(serviceArgs(), "AntiGem's helper", { connection = it }, { service = it })
    }

    /**
     * Binds a user service of this APK through Shizuku and waits (20 s) for its binder. [onConnection] gets the
     * connection (for unbinding), [onService] the binder and null when it disconnects.
     */
    private suspend fun bindUserService(
        args: Shizuku.UserServiceArgs,
        what: String,
        onConnection: (ServiceConnection) -> Unit,
        onService: (IBinder?) -> Unit
    ): IBinder {
        notReadyMessage()?.let { throw IllegalStateException(it) }
        val binder = withTimeoutOrNull(20_000) {
            suspendCancellableCoroutine<IBinder> { cont ->
                val conn = object : ServiceConnection {
                    override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                        if (binder == null || !binder.pingBinder()) return
                        onService(binder)
                        if (cont.isActive) cont.resume(binder)
                    }
                    override fun onServiceDisconnected(name: ComponentName?) {
                        onService(null)
                    }
                }
                onConnection(conn)
                // Shizuku delivers the connection on the main thread; binding from it too keeps the order simple
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    runCatching { Shizuku.bindUserService(args, conn) }
                        .onFailure { e -> if (cont.isActive) cont.resumeWith(Result.failure(IllegalStateException("Shizuku: ${e.message}"))) }
                }
            }
        }
        return binder ?: throw IllegalStateException("Shizuku didn't start $what within 20 seconds. Restart Shizuku and try again.")
    }

    // ---------------- the virtual screen helper (docs/vscreen) ----------------

    private val vscreenLock = Mutex()
    @Volatile private var vscreenService: IBinder? = null
    private var vscreenConnection: ServiceConnection? = null

    private fun vscreenArgs() = userServiceArgs(ai.antigem.data.vscreen.VScreenService::class.java.name, "vscreen")

    /** Starts the virtual screen helper ([ai.antigem.data.vscreen.VScreenService]) through Shizuku. */
    suspend fun bindVScreenHelper(): IBinder = vscreenLock.withLock {
        notReadyMessage()?.let { throw IllegalStateException(it) }
        vscreenService?.takeIf { it.pingBinder() }?.let { return it }
        bindUserService(vscreenArgs(), "the virtual screen helper", { vscreenConnection = it }, { vscreenService = it })
    }

    /** Stops the virtual screen helper's process (Shizuku asks it to destroy itself). */
    fun stopVScreenHelper() {
        val conn = vscreenConnection ?: return
        vscreenConnection = null
        vscreenService = null
        runCatching { Shizuku.unbindUserService(vscreenArgs(), conn, true) }
    }

    /** Stops the helper process (it is started again by the next command). */
    fun stopHelper() {
        val conn = connection ?: return
        connection = null
        service = null
        runCatching { Shizuku.unbindUserService(serviceArgs(), conn, true) }
    }

    /** The user the helper runs as (2000 shell, 0 root), asked from the helper itself. */
    suspend fun helperUid(): Int = withContext(Dispatchers.IO) {
        val b = helper()
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(DeviceShellService.DESCRIPTOR)
            b.transact(DeviceShellService.TRANSACTION_PING, data, reply, 0)
            reply.readException()
            reply.readInt()
        } finally {
            data.recycle(); reply.recycle()
        }
    }

    /** Starts `sh -c [script]` in the helper. */
    suspend fun start(script: String): DeviceAccess.RunningCommand = withContext(Dispatchers.IO) {
        val b = helper()
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        val (id, fds) = try {
            data.writeInterfaceToken(DeviceShellService.DESCRIPTOR)
            data.writeString(script)
            b.transact(DeviceShellService.TRANSACTION_RUN, data, reply, 0)
            reply.readException()
            val id = reply.readInt()
            id to (reply.createTypedArray(ParcelFileDescriptor.CREATOR) ?: throw IllegalStateException("The Shizuku helper returned no pipes"))
        } finally {
            data.recycle(); reply.recycle()
        }
        val status = ParcelFileDescriptor.AutoCloseInputStream(fds[2])
        object : DeviceAccess.RunningCommand {
            override val input: OutputStream = ParcelFileDescriptor.AutoCloseOutputStream(fds[0])
            override val output: InputStream = ParcelFileDescriptor.AutoCloseInputStream(fds[1])
            override fun waitFor(): Int = status.use { it.bufferedReader().readLine()?.trim()?.toIntOrNull() ?: -1 }
            override fun kill() {
                val d = Parcel.obtain()
                val r = Parcel.obtain()
                try {
                    d.writeInterfaceToken(DeviceShellService.DESCRIPTOR)
                    d.writeInt(id)
                    b.transact(DeviceShellService.TRANSACTION_KILL, d, r, 0)
                } catch (_: Exception) {
                } finally {
                    d.recycle(); r.recycle()
                }
            }
        }
    }
}
