package app.softfog.core.about

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.StatFs
import app.softfog.core.SoftFog
import app.softfog.core.SoftFogConfig
import app.softfog.core.SoftFogCore
import app.softfog.core.update.UpdateChannel
import app.softfog.core.util.formatBytes
import java.time.Instant

/** The text "Copy device info" puts on the clipboard, for bug reports. Times are UTC. */
internal object DeviceInfo {
    fun text(context: Context, config: SoftFogConfig, channel: UpdateChannel): String {
        val v = config.version
        val am = context.getSystemService(ActivityManager::class.java)
        val mem = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val free = runCatching { StatFs(Environment.getDataDirectory().path).availableBytes }.getOrNull()
        return listOf(
            "${config.appName} ${v.name} (${v.revisionDate})" + (if (v.run > 0) ", build ${v.run}" else ", local build") +
                (if (v.commit.isNotEmpty()) ", commit ${v.shortCommit}" else ""),
            "Package: ${context.packageName}; update channel: ${channel.label}; SoftFog core ${SoftFogCore.VERSION}",
            "APK: ${SoftFog.updater.installedApkSummary}",
            "Device: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE}), ${Build.HARDWARE}",
            "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), security patch ${Build.VERSION.SECURITY_PATCH}",
            "ABIs: ${Build.SUPPORTED_ABIS.joinToString()}",
            "Memory: ${formatBytes(mem.totalMem)} total, ${formatBytes(mem.availMem)} available" + if (am.isLowRamDevice) ", low-RAM device" else "",
            "Free app storage: ${free?.let(::formatBytes) ?: "unknown"}",
            "Copied: ${Instant.now().toString().substringBefore('.').removeSuffix("Z")}Z",
        ).joinToString("\n")
    }
}
