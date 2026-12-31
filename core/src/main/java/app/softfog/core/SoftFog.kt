package app.softfog.core

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import app.softfog.core.update.Updater

/**
 * The library's entry point. Call [init] once from `Application.onCreate`; receivers, screens and
 * notifications reach the config and the updater through here.
 */
object SoftFog {
    @Volatile private var _config: SoftFogConfig? = null
    // Holds only the application context, which lives as long as the process.
    @SuppressLint("StaticFieldLeak")
    @Volatile private var _updater: Updater? = null

    fun init(app: Application, config: SoftFogConfig) {
        check(_config == null) { "SoftFog.init was called twice" }
        _config = config
        _updater = Updater(app.applicationContext, config)
        app.registerActivityLifecycleCallbacks(tracker)
    }

    private val tracker = app.softfog.core.update.Reopen.Tracker()

    /** True while one of the app's activities is started (visible). */
    internal val onScreen: Boolean get() = tracker.started > 0

    val config: SoftFogConfig get() = _config ?: error("SoftFog.init was not called from Application.onCreate")
    val updater: Updater get() = _updater ?: error("SoftFog.init was not called from Application.onCreate")

    internal fun isReady(): Boolean = _config != null

    /** The app's launch screen, for notifications to open. */
    internal fun launchIntent(context: Context) =
        context.packageManager.getLaunchIntentForPackage(context.packageName)
}

/** This library's own version, shown on the About screen. */
object SoftFogCore {
    const val VERSION = "0.11.1"
    const val REVISION_DATE = "2026-12-31"
}
