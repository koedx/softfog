package app.softfog.core.update

import android.content.Context
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipFile

/** Facts about the installed APK itself: its native ABIs and its SHA-256. */
internal class InstalledApk(context: Context) {
    val file = File(context.applicationInfo.sourceDir)

    /** ABIs with native libraries in the APK ("armeabi-v7a"); empty for an app without native code. */
    val abis: Set<String> by lazy {
        runCatching {
            ZipFile(file).use { z ->
                z.entries().asSequence().map { it.name }.filter { it.startsWith("lib/") }
                    .mapNotNull { it.split('/').getOrNull(1)?.takeIf(String::isNotEmpty) }.toSet()
            }
        }.getOrDefault(emptySet())
    }

    /** Identifies this exact file, so a saved digest is reused only for it. */
    val digestKey: String get() = "${file.path}|${file.length()}|${file.lastModified()}"

    /** Reads the whole APK (a few MB to tens of MB); call on the IO dispatcher. */
    fun sha256(): String? = runCatching {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        md.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()
}
