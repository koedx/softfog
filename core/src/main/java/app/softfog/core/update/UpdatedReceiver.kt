package app.softfog.core.update

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.edit
import app.softfog.core.SoftFog

/**
 * After the in-app updater replaces the app, Android stops it and doesn't reopen it, and an app may
 * not open its own screen from the background (Android 10+). This receiver runs in the new version
 * and posts a notification that opens the app. It only speaks after an update the app started
 * itself, never after an install through adb or apkdelta.
 */
class UpdatedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pending = consumePending(context) ?: Pending.None
        val config = SoftFog.config
        val manager = context.getSystemService(NotificationManager::class.java)
        Log.i(TAG, "Package replaced, now ${config.version.name} (build ${config.version.run}); started by the in-app updater: ${pending.set}; fetched ${pending.fetched} of ${pending.apkSize} bytes; notifications enabled: ${manager.areNotificationsEnabled()}")
        if (!pending.set) return
        manager.cancel(UpdateNotifier.ID) // the progress notification outlived the old process
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Updates", NotificationManager.IMPORTANCE_DEFAULT))
        val launch = SoftFog.launchIntent(context)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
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
                    .setContentIntent(open)
                    .setAutoCancel(true)
                    .build(),
            )
        }
        Log.i(TAG, "Posted the updated notification")
    }

    // Written with commit, not apply: the process is about to be replaced, and the flag must be on disk first.
    companion object {
        private const val TAG = "SoftFogUpdate"
        const val CHANNEL = "softfog_updates"
        private const val NOTIFICATION_ID = 0x50F8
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
            Log.i(TAG, "Marked pending: the next version will post the updated notification")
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
