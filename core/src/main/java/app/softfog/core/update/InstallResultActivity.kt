package app.softfog.core.update

import android.app.Activity
import android.content.pm.PackageInstaller
import android.os.Bundle

/**
 * Invisible activity that receives the PackageInstaller's answer when the app was on screen at the
 * commit (D-013). Android sends it itself, so on success it may start an activity although the
 * old process is gone: it opens the new version's launch screen. Every other answer is handled as
 * [InstallResultReceiver] would. Keep this class name: a commit made by the old version points at it.
 */
class InstallResultActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            val status = runCatching { InstallResult.handle(this, intent) }
                .onFailure { UpdateLog.w("Couldn't handle the install result", it) }
                .getOrNull()
            if (status == PackageInstaller.STATUS_SUCCESS) {
                Reopen.await(this)
                Reopen.launch(this, ReopenHow.Result)
            }
        }
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }
}
