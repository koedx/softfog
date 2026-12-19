package app.softfog.core.update

import android.content.Context
import android.os.ParcelFileDescriptor
import androidx.annotation.Keep
import kotlin.system.exitProcess

/**
 * Runs in its own process, started by Shizuku as the shell user (D-014), so it may install
 * packages without Android's confirmation. It outlives the app (daemon mode): Android stops the
 * app while it replaces it, and this process then starts the new version if the app was on screen.
 * It exits by itself a few seconds after each answer, so nothing stays running.
 */
class ShizukuInstallService : IShizukuInstaller.Stub {
    /** Shizuku calls one of these two constructors; R8 keeps both (consumer-rules.pro). */
    @Keep constructor()

    @Keep constructor(@Suppress("UNUSED_PARAMETER") context: Context)

    override fun install(apk: ParcelFileDescriptor, size: Long, installer: String, reopen: String?): String {
        val out = runCatching {
            // pm reads the APK from stdin when given its size (-S); -r replaces the installed app and
            // -i keeps the app as its own installer of record.
            val p = ProcessBuilder("pm", "install", "-r", "-i", installer, "-S", size.toString()).redirectErrorStream(true).start()
            ParcelFileDescriptor.AutoCloseInputStream(apk).use { input -> p.outputStream.use { input.copyTo(it, 64 * 1024) } }
            val text = p.inputStream.bufferedReader().readText().trim()
            p.waitFor()
            text.ifEmpty { "Failure [pm said nothing, exit ${p.exitValue()}]" }
        }.getOrElse { "Failure [${it.javaClass.simpleName}: ${it.message}]" }
        if (out.startsWith("Success") && !reopen.isNullOrEmpty()) {
            runCatching { ProcessBuilder("am", "start", "-n", reopen).redirectErrorStream(true).start().waitFor() }
        }
        Thread { Thread.sleep(5_000); exitProcess(0) }.start()
        return out
    }

    override fun destroy() = exitProcess(0)
}
