package app.softfog.sample

import android.app.Application
import app.softfog.core.ApkVariant
import app.softfog.core.AppLicense
import app.softfog.core.AppVersion
import app.softfog.core.SoftFog
import app.softfog.core.SoftFogConfig
import app.softfog.core.SoftFogCore

/** Sets up softfog core the way a real app does (spec 01-config.md). Checks koedx/softfog, which has no releases. */
class SampleApp : Application() {
    override fun onCreate() {
        super.onCreate()
        SoftFog.init(
            this,
            SoftFogConfig(
                appName = "SoftFog sample",
                icon = R.drawable.ic_sample,
                version = AppVersion(SoftFogCore.VERSION, SoftFogCore.REVISION_DATE, run = BuildConfig.BUILD_RUN, commit = BuildConfig.COMMIT),
                repo = "koedx/softfog",
                apks = listOf(ApkVariant("softfog-sample-*.apk")),
                license = AppLicense("MIT", "SoftFog Studios"),
                aboutLibraries = R.raw.aboutlibraries,
                changelogAsset = "changelog/CHANGELOG.md",
            ),
        )
    }
}
