package app.softfog.sample

import android.app.Application
import app.softfog.core.ApkVariant
import app.softfog.core.AppLicense
import app.softfog.core.AppVersion
import app.softfog.core.SoftFog
import app.softfog.core.SoftFogConfig

/** Sets up softfog core the way a real app does (spec 01-config.md). Checks koedx/softfog, which has no releases. */
class SampleApp : Application() {
    override fun onCreate() {
        super.onCreate()
        SoftFog.init(
            this,
            SoftFogConfig(
                appName = "SoftFog sample",
                icon = R.drawable.ic_sample,
                version = AppVersion("0.1.0", "2026-12-06", run = BuildConfig.BUILD_RUN, commit = BuildConfig.COMMIT),
                repo = "koedx/softfog",
                apks = listOf(ApkVariant("softfog-sample-*.apk")),
                license = AppLicense("MIT", "SoftFog Studios"),
                aboutLibraries = R.raw.aboutlibraries,
            ),
        )
    }
}
