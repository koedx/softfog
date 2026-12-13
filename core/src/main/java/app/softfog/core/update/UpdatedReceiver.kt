package app.softfog.core.update

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.content.edit
import app.softfog.core.SoftFog

/**
 * After the in-app updater replaces the app, Android stops it and doesn't reopen it, and an app may
 * not open its own screen from the background (Android 10+). This receiver runs in the new version:
 * with Display over other apps allowed it opens the app, and it posts a notification that opens it
 * (withdrawn once the app is open, D-013). It only acts after an update the app started itself,
 * never after an install through adb or apkdelta.
 */
class UpdatedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pending = consumePending(context) ?: Pending.None
        val config = SoftFog.config
        val manager = context.getSystemService(NotificationManager::class.java)
        UpdateLog.i("Package replaced, now ${config.version.name} (build ${config.version.run}); started by the in-app updater: ${pending.set}; fetched ${pending.fetched} of ${pending.apkSize} bytes; notifications enabled: ${manager.areNotificationsEnabled()}")
        if (!pending.set) return
        manager.cancel(UpdateNotifier.ID) // the progress notification outlived the old process
        if (Reopen.reopenedRecently(context)) { UpdateLog.i("Already reopened by the install result; no notification"); return }
        Reopen.await(context)
        // Display over other apps lets the new version open itself, unless the install result already did (D-013).
        if (Reopen.overlayGranted(context) && !Reopen.attemptedRecently(context)) Reopen.launch(context, ReopenHow.Overlay)
        // The notification stays the fallback; the app withdraws it when it opens.
        runCatching { manager.deleteNotificationChannel(OLD_CHANNEL) }
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "App updated", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Shows on screen after an update so you can reopen the app with one tap"
            },
        )
        val launch = SoftFog.launchIntent(context)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.putExtra(Reopen.EXTRA_FROM_NOTIFICATION, true)
        val open = launch?.let { PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT) }
        val saved = DeltaText.updated(pending.apkSize, pending.fetched)
        val text = listOfNotNull(saved?.let { "$it." }, "Tap to open it.", config.updatedNote).joinToString(" ")
        runCatching {
            manager.notify(
                NOTIFICATION_ID,
                NotificationCompat.Builder(context, CHANNEL)
                    .setSmallIcon(config.icon)
                    .setContentTitle("${config.appName} updated to ${config.version.name}" + if (config.version.run > 0) " (build ${config.version.run})" else "")
                    .setContentText(text)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setCategory(NotificationCompat.CATEGORY_STATUS)
                    .setContentIntent(open)
                    .apply { open?.let { addAction(0, "Open", it) } }
                    .setAutoCancel(true)
                    .build(),
            )
        }.onSuccess { UpdateLog.i("Posted the updated notification") }
            .onFailure { UpdateLog.w("Couldn't post the updated notification", it) }
    }

    // Written with commit, not apply: the process is about to be replaced, and the flag must be on disk first.
    companion object {
        /** High importance, so it shows on screen (D-013); replaces [OLD_CHANNEL]. */
        const val CHANNEL = "softfog_updated"
        private const val OLD_CHANNEL = "softfog_updates"
        internal const val NOTIFICATION_ID = 0x50F8
        private const val PREFS = "softfog_updater"
        private const val KEY = "pending"

        private const val KEY_FETCHED = "pendingFetched"
        private const val KEY_SIZE = "pendingApkSize"

        private data class Pending(val set: Boolean, val fetched: Long, val apkSize: Long) {
            companion object { val None = Pending(false, 0, 0) }
        }

        /**
         * Remembered just before an update is committed, so the new version knows the app started it,
         * with the bytes fetched and the full APK size for the saving line (D-007).
         */
        fun markPending(context: Context, fetched: Long = 0, apkSize: Long = 0) {
            UpdateLog.i("Marked pending: the next version will post the updated notification")
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit(commit = true) {
                putBoolean(KEY, true); putLong(KEY_FETCHED, fetched); putLong(KEY_SIZE, apkSize)
            }
        }

        fun clearPending(context: Context) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit(commit = true) { remove(KEY); remove(KEY_FETCHED); remove(KEY_SIZE) }
        }

        private fun consumePending(context: Context): Pending? {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            if (!prefs.getBoolean(KEY, false)) return null
            val p = Pending(true, prefs.getLong(KEY_FETCHED, 0), prefs.getLong(KEY_SIZE, 0))
            clearPending(context)
            return p
        }
    }
}
