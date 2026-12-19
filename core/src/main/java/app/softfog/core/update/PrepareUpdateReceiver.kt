package app.softfog.core.update

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.softfog.core.SoftFog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Lets an installer outside the app (apd over adb) ask the app to get ready before it replaces
 * it, as the in-app updater does (D-015): the busy hook pauses work that the new version then
 * resumes. Only the shell user can send these: the receiver requires INSTALL_PACKAGES.
 *
 *     am broadcast -n <package>/app.softfog.core.update.PrepareUpdateReceiver -a app.softfog.core.PREPARE_UPDATE
 *
 * answers result 1 with data "ready", or result 0 with data "busy: <reason>". After a failed
 * install, the same with UPDATE_ABANDONED undoes what the hook did (`installAbandoned`).
 */
class PrepareUpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!SoftFog.isReady()) return
        val hook = SoftFog.config.busy
        when (intent.action) {
            ACTION_PREPARE -> {
                val pending = goAsync()
                CoroutineScope(Dispatchers.Default).launch {
                    // Within the broadcast's time limit; no answer in time counts as busy.
                    val answer = withTimeoutOrNull(TIMEOUT_MS) { runCatching { hook.prepareForInstall() }.getOrElse { Readiness.Busy(it.message ?: "error") } }
                        ?: Readiness.Busy("it didn't reach a safe point within ${TIMEOUT_MS / 1000} seconds")
                    UpdateLog.i("An installer outside the app asked to get ready: $answer")
                    when (answer) {
                        Readiness.Ready -> pending.setResult(Activity.RESULT_OK, "ready", null)
                        is Readiness.Busy -> pending.setResult(Activity.RESULT_CANCELED, "busy: ${answer.reason}", null)
                    }
                    pending.finish()
                }
            }
            ACTION_ABANDONED -> {
                UpdateLog.i("An installer outside the app reports its install failed")
                runCatching { hook.installAbandoned() }
                setResult(Activity.RESULT_OK, "resumed", null)
            }
        }
    }

    companion object {
        const val ACTION_PREPARE = "app.softfog.core.PREPARE_UPDATE"
        const val ACTION_ABANDONED = "app.softfog.core.UPDATE_ABANDONED"
        private const val TIMEOUT_MS = 30_000L
    }
}
