package app.softfog.core

import androidx.annotation.DrawableRes
import androidx.annotation.RawRes
import app.softfog.core.update.BusyHook

/**
 * Everything an app tells the library about itself (spec 01-config.md). Passed once to
 * [SoftFog.init] from the app's `Application.onCreate`.
 */
data class SoftFogConfig(
    /** Shown in titles and notifications: "amvc". */
    val appName: String,
    /** A monochrome vector: the notifications' small icon and the About header. */
    @DrawableRes val icon: Int,
    val version: AppVersion,
    /** GitHub "owner/name". Releases are looked up here; the source link points here too. */
    val repo: String,
    /**
     * The APK files a release may hold, most specific first. The installed APK's native ABIs pick
     * the variant: the first whose [ApkVariant.abis] equals them, else the first without ABIs.
     */
    val apks: List<ApkVariant>,
    /**
     * The app's own licence, shown on About and the licences screen. Null (the default) shows none:
     * SoftFog apps add a licence only where one is required (D-008).
     */
    val license: AppLicense? = null,
    /** Native libraries linked into the app, listed above the Maven libraries on the licences screen. */
    val nativeLibs: List<NativeLib> = emptyList(),
    /** An extra notice file in assets (versions, sources, relinking), shown on the licences screen. */
    val noticeAsset: String? = null,
    /** AboutLibraries' generated `R.raw.aboutlibraries` of the app; null shows native entries only. */
    @RawRes val aboutLibraries: Int? = null,
    /** What the app must do before it can be replaced; [BusyHook.None] when nothing runs in the background. */
    val busy: BusyHook = BusyHook.None,
    /** One sentence added to the "updated" notification, such as "Paused jobs resume on their own." */
    val updatedNote: String? = null,
    /**
     * The app's CHANGELOG.md in assets ("changelog/CHANGELOG.md"), bundled at build time: About shows
     * the installed version's notes and the full history from it. Null shows neither.
     */
    val changelogAsset: String? = null,
    /**
     * Receives the updater's log lines (checks, install steps, failures) for the app's own
     * diagnostics; they always go to Android's log too (D-009). Called on any thread.
     */
    val log: ((String) -> Unit)? = null,
) {
    init {
        require(Regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$").matches(repo)) { "repo must be owner/name, got $repo" }
        require(apks.isNotEmpty()) { "apks must name at least one APK file pattern" }
    }

    val sourceUrl: String get() = "https://github.com/$repo"
}

/** Version constants of the app, kept separate and shown together. */
data class AppVersion(
    /** Semantic version, APP_VERSION: "0.0.9". */
    val name: String,
    /** ISO date of the revision, REVISION_DATE: "2026-12-06". */
    val revisionDate: String,
    /** CI workflow run number (BUILD_RUN); 0 for a local build. */
    val run: Int,
    /** Full or short commit hash; empty for a local build. */
    val commit: String = "",
) {
    val hud: String get() = "v$name · $revisionDate"
    /** "run44", or "local build" for a build made outside CI. */
    val build: String get() = if (run > 0) "run$run" else "local build"

    /**
     * The header line: "v0.0.11 · 2026-12-08", with the build ("v0.0.11 · run44 · 2026-12-08")
     * when [withBuild]. Compose screens use [app.softfog.core.about.rememberHudText] (D-012).
     */
    fun hud(withBuild: Boolean): String = if (withBuild) "v$name · $build · $revisionDate" else hud
    val shortCommit: String get() = commit.take(7)
}

/**
 * One APK file a release can hold. [glob] uses `*` as a wildcard ("amvc-*-armeabi-v7a.apk");
 * the text before the first `*` is the prefix the version number follows ("amvc-0.0.9-…").
 * [abis] null means "any": the universal APK, or an app without native code.
 */
data class ApkVariant(val glob: String, val abis: Set<String>? = null)

/** The app's own licence: an SPDX id ("MIT"), the copyright holder, and the full text in assets. */
data class AppLicense(val spdx: String, val holder: String, val textAsset: String? = null)

/** A native library linked into the app, with its licence texts in assets. */
data class NativeLib(
    val name: String,
    val version: String,
    val spdx: String,
    val textAssets: List<String>,
    val url: String? = null,
)
