package app.softfog.core.update

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Whether an update can be installed silently through Shizuku now (D-014). */
enum class ShizukuStatus(val text: String) {
    Missing("Shizuku isn't installed"),
    NotRunning("Shizuku is installed but not running (start it in the Shizuku app)"),
    Old("Shizuku is too old: update it to version 11 or later"),
    NoPermission("Shizuku is running; allow this app in Shizuku to install silently"),
    Ready("Shizuku is running and allowed: updates install without Android's confirmation"),
}

/** What the updater needs of a silent installer; tests stand in for Shizuku. */
internal interface SilentInstaller {
    fun status(context: Context): ShizukuStatus

    /** Installs [apk] and returns pm's answer; throws when the installer can't be reached. */
    suspend fun install(context: Context, apk: File, installer: String, reopen: ComponentName?): String
}

/** Shizuku runs but its install service didn't come up; the message is for people. */
internal class ShizukuUnreachable(message: String) : Exception(message)

/**
 * The app's side of silent installs (D-014): Shizuku's state, its permission, and the install
 * itself through [ShizukuInstallService]. Shizuku's provider in the merged manifest hands the
 * binder over when the app starts; until then the status reads NotRunning.
 */
internal object ShizukuInstall : SilentInstaller {
    /** How long the install service may take to answer. Shizuku itself gives up on it after 30 s. */
    private const val CONNECT_TIMEOUT_MS = 30_000L
    private const val PACKAGE = "moe.shizuku.privileged.api"
    private const val REQUEST = 4711

    override fun status(context: Context): ShizukuStatus {
        val installed = runCatching { context.packageManager.getPackageInfo(PACKAGE, 0) }.isSuccess
        if (!runCatching { Shizuku.pingBinder() }.getOrDefault(false)) return if (installed) ShizukuStatus.NotRunning else ShizukuStatus.Missing
        if (runCatching { Shizuku.isPreV11() }.getOrDefault(true)) return ShizukuStatus.Old
        return if (runCatching { Shizuku.checkSelfPermission() }.getOrDefault(PackageManager.PERMISSION_DENIED) == PackageManager.PERMISSION_GRANTED) ShizukuStatus.Ready
        else ShizukuStatus.NoPermission
    }

    /** Asks Shizuku for its permission (Shizuku shows its own dialog); true once granted. */
    suspend fun requestPermission(): Boolean = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            val listener = object : Shizuku.OnRequestPermissionResultListener {
                override fun onRequestPermissionResult(requestCode: Int, grantResult: Int) {
                    if (requestCode != REQUEST) return
                    Shizuku.removeRequestPermissionResultListener(this)
                    if (cont.isActive) cont.resume(grantResult == PackageManager.PERMISSION_GRANTED)
                }
            }
            Shizuku.addRequestPermissionResultListener(listener)
            cont.invokeOnCancellation { Shizuku.removeRequestPermissionResultListener(listener) }
            runCatching { Shizuku.requestPermission(REQUEST) }.onFailure {
                Shizuku.removeRequestPermissionResultListener(listener)
                if (cont.isActive) cont.resume(false)
            }
        }
    }

    private fun args(context: Context) = Shizuku.UserServiceArgs(ComponentName(context.packageName, ShizukuInstallService::class.java.name))
        .daemon(true)
        .processNameSuffix("softfog_installer")
        .tag("softfog_installer")
        .version(1)

    /**
     * Installs the verified [apk] through Shizuku and returns pm's answer. On success Android stops
     * this app while it replaces it, so the answer usually never arrives; a failure comes back as
     * "Failure [...]". [reopen] starts the app again after the install. Throws when the service
     * can't be reached, so the caller can fall back to the normal installer.
     */
    override suspend fun install(context: Context, apk: File, installer: String, reopen: ComponentName?): String {
        val args = args(context)
        var conn: ServiceConnection? = null
        try {
            val binder = connect(CONNECT_TIMEOUT_MS) { c -> conn = c; Shizuku.bindUserService(args, c) }
            val service = IShizukuInstaller.Stub.asInterface(binder)
            return withContext(Dispatchers.IO) {
                ParcelFileDescriptor.open(apk, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    service.install(pfd, apk.length(), installer, reopen?.flattenToString().orEmpty())
                }
            }
        } finally {
            conn?.let { c -> runCatching { withContext(NonCancellable + Dispatchers.Main) { Shizuku.unbindUserService(args, c, true) } } }
        }
    }

    /**
     * Starts the install service with [bind] and waits for its binder. No answer in [timeoutMs]
     * throws [ShizukuUnreachable], never a TimeoutCancellationException: that is a
     * CancellationException, which the updater would take for the user's Cancel.
     */
    suspend fun connect(timeoutMs: Long, bind: (ServiceConnection) -> Unit): IBinder = withTimeoutOrNull(timeoutMs) {
        withContext(Dispatchers.Main) {
            suspendCancellableCoroutine<IBinder> { cont ->
                bind(object : ServiceConnection {
                    override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                        if (!cont.isActive) return
                        if (service != null && service.pingBinder()) cont.resume(service)
                        else cont.resumeWithException(ShizukuUnreachable("Shizuku's install helper stopped as it started"))
                    }
                    override fun onServiceDisconnected(name: ComponentName?) {}
                })
            }
        }
    } ?: throw ShizukuUnreachable("Shizuku's install helper didn't start within ${timeoutMs / 1000} s")
}
