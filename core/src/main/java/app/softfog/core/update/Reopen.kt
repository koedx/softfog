package app.softfog.core.update

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.core.content.edit
import androidx.core.net.toUri
import app.softfog.core.SoftFog

/** How the app came back after an in-app update (D-013). */
enum class ReopenHow(val label: String) {
    /** Android's install result started it (no permission needed). */
    Result("by itself"),
    /** The new version started itself through Display over other apps. */
    Overlay("by itself, through Display over other apps"),
    /** The user tapped the "updated" notification. */
    Notification("from the notification"),
    /** Opened some other way (launcher, Recents) after the update. */
    Later("by hand"),
}

/** What happened after the last in-app update: when (UTC epoch ms), how, and the version it came back as. */
data class ReopenRecord(val at: Long, val how: ReopenHow, val version: String)

/**
 * Whether the app can reopen itself after an in-app update on this device, for the update card and
 * the app's own self-check (D-013). [overlayAvailable] is false where Android doesn't offer Display
 * over other apps (low-RAM devices).
 */
data class ReopenSupport(val overlayAvailable: Boolean, val overlayGranted: Boolean, val last: ReopenRecord?) {
    /** True when Android's install result reopened the app last time: nothing for the user to do. */
    val worksAlone: Boolean get() = last?.how == ReopenHow.Result
    /** Worth offering the Display over other apps setting. */
    val canOffer: Boolean get() = overlayAvailable && !overlayGranted && !worksAlone

    /** One line, worded once for every app. */
    val summary: String
        get() {
            val lastLine = last?.let { "After the last update (v${it.version}) it reopened ${it.how.label}." }
            val how = when {
                worksAlone -> "Reopens by itself after an update."
                overlayGranted -> "Reopens by itself after an update (Display over other apps is on)."
                overlayAvailable -> "After an update, tap the notification to reopen. Allow Display over other apps to reopen by itself."
                else -> "After an update, tap the notification to reopen; this device doesn't offer Display over other apps."
            }
            return listOfNotNull(how, lastLine).joinToString(" ")
        }
}

/**
 * Reopening after an in-app update (D-013). Android stops the app while it replaces it and never
 * reopens it. Two ways Android may allow, tried in order: the install result delivered to an
 * activity ([InstallResultActivity], sent by Android itself), and a start from the new version's
 * `MY_PACKAGE_REPLACED` receiver when the user allowed Display over other apps. The "updated"
 * notification stays as the fallback and is withdrawn once the app is open again.
 * The first activity of the new version records which way it came back.
 */
internal object Reopen {
    /** A start this soon after an attempt counts as that attempt's doing. */
    const val WINDOW_MS = 8_000L
    const val EXTRA_FROM_NOTIFICATION = "app.softfog.core.FROM_UPDATED_NOTIFICATION"

    private const val PREFS = "softfog_updater"
    private const val KEY_AWAITING = "reopenAwaiting"
    private const val KEY_ATTEMPT_AT = "reopenAttemptAt"
    private const val KEY_ATTEMPT_HOW = "reopenAttemptHow"
    private const val KEY_LAST_AT = "reopenLastAt"
    private const val KEY_LAST_HOW = "reopenLastHow"
    private const val KEY_LAST_VERSION = "reopenLastVersion"

    /** Pure rule, unit-tested: how the first activity after an update got there. */
    fun classify(now: Long, attemptAt: Long, attempt: ReopenHow?, fromNotification: Boolean): ReopenHow = when {
        fromNotification -> ReopenHow.Notification
        attempt != null && now >= attemptAt && now - attemptAt <= WINDOW_MS -> attempt
        else -> ReopenHow.Later
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** The app replaced itself: the next activity to start records how it came back. */
    fun await(context: Context) = prefs(context).edit(commit = true) { putBoolean(KEY_AWAITING, true) }

    fun awaiting(context: Context) = prefs(context).getBoolean(KEY_AWAITING, false)

    /** True when a reopen attempt was made within [WINDOW_MS] (so the receiver doesn't make a second). */
    fun attemptedRecently(context: Context, now: Long = System.currentTimeMillis()): Boolean {
        val at = prefs(context).getLong(KEY_ATTEMPT_AT, 0)
        return at > 0 && now >= at && now - at <= WINDOW_MS
    }

    /** True when the app recorded a reopen within the last minute (the install result was first). */
    fun reopenedRecently(context: Context, now: Long = System.currentTimeMillis()): Boolean {
        val at = prefs(context).getLong(KEY_LAST_AT, 0)
        return at > 0 && now >= at && now - at <= 60_000L
    }

    /** Starts the app's launch screen as [how]; Android may silently refuse a background start. */
    fun launch(context: Context, how: ReopenHow): Boolean {
        val launch = SoftFog.launchIntent(context)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) ?: return false
        prefs(context).edit(commit = true) { putLong(KEY_ATTEMPT_AT, System.currentTimeMillis()); putString(KEY_ATTEMPT_HOW, how.name) }
        return runCatching { context.startActivity(launch) }
            .onSuccess { UpdateLog.i("Asked Android to reopen the app (${how.name})") }
            .onFailure { UpdateLog.w("Android refused to reopen the app (${how.name})", it) }
            .isSuccess
    }

    /** Called when an activity of the app is created: records the outcome once after an update. */
    fun onActivity(activity: Activity) {
        if (activity is InstallResultActivity || !awaiting(activity)) return
        val p = prefs(activity)
        val now = System.currentTimeMillis()
        val attempt = p.getString(KEY_ATTEMPT_HOW, null)?.let { n -> ReopenHow.entries.firstOrNull { it.name == n } }
        val fromNotification = activity.intent?.getBooleanExtra(EXTRA_FROM_NOTIFICATION, false) == true
        val how = classify(now, p.getLong(KEY_ATTEMPT_AT, 0), attempt, fromNotification)
        val version = SoftFog.config.version.name
        p.edit(commit = true) {
            remove(KEY_AWAITING); remove(KEY_ATTEMPT_AT); remove(KEY_ATTEMPT_HOW)
            putLong(KEY_LAST_AT, now); putString(KEY_LAST_HOW, how.name); putString(KEY_LAST_VERSION, version)
        }
        activity.getSystemService(NotificationManager::class.java)?.cancel(UpdatedReceiver.NOTIFICATION_ID)
        UpdateLog.i("Reopened after the update to $version: ${how.name}")
    }

    fun last(context: Context): ReopenRecord? {
        val p = prefs(context)
        val how = p.getString(KEY_LAST_HOW, null)?.let { n -> ReopenHow.entries.firstOrNull { it.name == n } } ?: return null
        return ReopenRecord(p.getLong(KEY_LAST_AT, 0), how, p.getString(KEY_LAST_VERSION, "") ?: "")
    }

    /** Android doesn't offer Display over other apps on low-RAM devices (UNVERIFIED on the tablet). */
    fun overlayAvailable(context: Context) = context.getSystemService(ActivityManager::class.java)?.isLowRamDevice != true

    fun overlayGranted(context: Context) = Settings.canDrawOverlays(context)

    fun overlaySettings(context: Context): Intent =
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, "package:${context.packageName}".toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Counts started activities, for choosing how the install result is delivered, and records reopens. */
    internal class Tracker : Application.ActivityLifecycleCallbacks {
        @Volatile var started = 0
            private set

        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
            if (savedInstanceState == null) runCatching { onActivity(activity) }.onFailure { UpdateLog.w("Couldn't record the reopen", it) }
        }
        override fun onActivityStarted(activity: Activity) { started++ }
        override fun onActivityStopped(activity: Activity) { if (started > 0) started-- }
        override fun onActivityResumed(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }
}
