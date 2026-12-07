package app.softfog.core.update

import android.util.Log
import app.softfog.core.SoftFog

/**
 * The updater's log: Android's log (tag "SoftFogUpdate") and, when the app set
 * [app.softfog.core.SoftFogConfig.log], the app's own diagnostics too (D-009), so a stuck update
 * can be traced from inside the app.
 */
internal object UpdateLog {
    private const val TAG = "SoftFogUpdate"

    fun i(message: String) {
        Log.i(TAG, message)
        forward(message, null)
    }

    fun w(message: String, error: Throwable? = null) {
        Log.w(TAG, message, error)
        forward(message, error)
    }

    fun e(message: String, error: Throwable? = null) {
        Log.e(TAG, message, error)
        forward(message, error)
    }

    private fun forward(message: String, error: Throwable?) {
        val sink = runCatching { SoftFog.config.log }.getOrNull() ?: return
        runCatching { sink(if (error == null) message else "$message: ${error.javaClass.simpleName}: ${error.message}") }
    }
}
