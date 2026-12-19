package app.softfog.core.update

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.net.toUri
import app.softfog.core.SoftFog
import app.softfog.core.SoftFogConfig
import app.softfog.core.util.formatBytes
import app.softfog.core.util.formatDuration

/**
 * The update's own notification in the shade: it follows an install the user started, from
 * preparing, through the download (progress, speed, time left, Cancel), the permission request and
 * Android's confirmation, to a failure. A successful update ends it: the new version replaces it
 * with the "updated" notification ([UpdatedReceiver]). Checks never show one.
 */
internal class UpdateNotifier(private val context: Context, private val config: SoftFogConfig) {
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val app = config.appName

    /** Android's confirmation screen for the committed install, kept so the notification can reopen it. */
    @Volatile private var confirm: Intent? = null

    fun confirmation(intent: Intent?) { confirm = intent }

    fun show(state: UpdateState) {
        manager.createNotificationChannel(NotificationChannel(PROGRESS_CHANNEL, "Update progress", NotificationManager.IMPORTANCE_LOW))
        val b = NotificationCompat.Builder(context, PROGRESS_CHANNEL)
            .setSmallIcon(config.icon)
            .setShowWhen(false)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(openApp())
        val n = when (state) {
            UpdateState.Preparing -> b.setContentTitle("Getting $app ready to update")
                .setContentText("Waiting for work in progress to reach a safe point")
                .setProgress(0, 0, true)
                .setOngoing(true)
                .build()
            is UpdateState.Downloading -> {
                val pct = if (state.total > 0) (state.done * 100 / state.total).toInt() else 0
                val line = (if (state.bytesPerSecond > 0) "${formatBytes(state.bytesPerSecond)}/s" else "measuring speed") +
                    " · " + (state.etaSeconds?.let { formatDuration(it) + " left" } ?: "time left unknown")
                b.setContentTitle("Updating $app · $pct%")
                    .setContentText(line)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(listOfNotNull(state.note, line, "${formatBytes(state.done)} of ${formatBytes(state.total)} to fetch", DeltaText.copied(state.apkSize, state.total)?.takeIf { state.total > 0 }).joinToString("\n")))
                    .setProgress(1000, if (state.total > 0) (state.done * 1000 / state.total).toInt() else 0, state.total <= 0)
                    .setOngoing(true)
                    .addAction(0, "Cancel", cancelIntent())
                    .build()
            }
            UpdateState.Installing -> b.setContentTitle("$app update ready")
                .setContentText("Tap to confirm in Android; the app then restarts.")
                .setContentIntent(confirm?.let { activity(it, 2) } ?: openApp())
                .setOngoing(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .build()
            UpdateState.InstallingSilently -> b.setContentTitle("Installing the $app update")
                .setContentText("Through Shizuku, no confirmation needed; the app then restarts.")
                .setProgress(0, 0, true)
                .setOngoing(true)
                .build()
            UpdateState.NeedsInstallPermission -> b.setContentTitle("Android needs your OK to update $app")
                .setContentText("Tap, turn on \"Allow from this source\", then come back to $app to continue.")
                .setContentIntent(activity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri()), 3))
                .setAutoCancel(true)
                .build()
            is UpdateState.Failed -> b.setContentTitle("$app update didn't finish")
                .setContentText(state.message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(state.message))
                .setAutoCancel(true)
                .build()
            else -> { clear(); return }
        }
        // Without the notification permission (Android 13+) Android drops it; the About screen still shows the state.
        runCatching { manager.notify(ID, n) }
    }

    fun clear() { manager.cancel(ID) }

    private fun openApp() = (SoftFog.launchIntent(context) ?: Intent()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).let { activity(it, 0) }

    private fun activity(intent: Intent, code: Int) =
        PendingIntent.getActivity(context, code, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun cancelIntent() = PendingIntent.getBroadcast(
        context, 1,
        Intent(context, InstallResultReceiver::class.java).setAction(InstallResultReceiver.ACTION_CANCEL).setPackage(context.packageName),
        PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val ID = 0x50F7
        const val PROGRESS_CHANNEL = "softfog_update_progress"
    }
}
