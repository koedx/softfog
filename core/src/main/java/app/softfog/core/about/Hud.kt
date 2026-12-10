package app.softfog.core.about

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.softfog.core.AppVersion
import app.softfog.core.SoftFog
import app.softfog.core.update.UpdateChannel

/**
 * Whether the header names the build (D-012): on any channel but Stable, and for a local build,
 * which no release holds. A Stable release is the promoted dev APK byte for byte, so the APK itself
 * can't tell; the channel the user follows decides.
 */
fun hudShowsBuild(version: AppVersion, channel: UpdateChannel): Boolean =
    channel != UpdateChannel.Stable || version.run <= 0

/** The app's header line, following the update channel as it changes: "v0.0.11 · run44 · 2026-12-08" off Stable. */
@Composable
fun rememberHudText(): String {
    val channel by SoftFog.updater.channel.collectAsStateWithLifecycle()
    val version = SoftFog.config.version
    return version.hud(hudShowsBuild(version, channel))
}
