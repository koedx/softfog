# Configuration and layout

## Repository
- `core/` — the Android library: namespace and package `app.softfog.core`, Gradle coordinates `app.softfog:core` (group set in `core/build.gradle.kts`). Subpackages: `update` (updater, receivers, notifications), `update.ui` (update card, banner, schedule setting), `about` (About, Developer options, licences, device info), `util` (formatting, local time, speed meter, icons).
- `sample/` — a minimal app that uses the library as apps do (config, AboutLibraries plugin, manifest merge, R8 and resource shrinking). CI builds it; it is never released. Left out when softfog is included by an app.
- `gradle/libs.versions.toml` — the reference AGP and Kotlin versions (D-004).
- minSdk 29, compileSdk 37, Java 17, Compose with Material 3.

## Runtime dependencies
AndroidX core, activity-compose, lifecycle-runtime-compose, Compose UI and Material 3 (from the BOM), kotlinx-coroutines, and AboutLibraries' compose-m3 (which brings kotlinx-serialization). HTTP is the platform's `HttpURLConnection`, JSON the platform's `org.json`, storage `SharedPreferences` (D-002). Icons are drawn in `util/Icons.kt`; there is no icon library.

## How an app includes it
- Git submodule at `softfog/` (url `https://github.com/koedx/softfog.git`, `branch = release` in `.gitmodules`); the app's commit pins the library's commit.
- Releases: a commit on `main` that changes `SoftFogCore.VERSION` and passes CI is tagged `core-vX.Y.Z`, and the `release` branch is fast-forwarded to it (CI's `release` job). Commits between version bumps never reach `release`, so a fix only reaches apps with a version bump (D-010).
- Each app runs Dependabot's `gitsubmodule` updates daily, which opens a PR when `release` moves. The PR is merged by hand with a CHANGELOG line in the app; never auto-merged, since a core version can ask the app to change (the library's `CHANGELOG.md` says what). Dependabot follows the `branch` in `.gitmodules` (seen 2026-12-08T10:08Z: with `main` ahead it named the `release` head as latest). Dependabot's default 3-day cooldown doesn't fit a first-party library; apps set `cooldown: default-days: 0`.
- `settings.gradle.kts`: `includeBuild("softfog")`. Dependency: `implementation("app.softfog:core")`; Gradle substitutes the included project.
- The app applies AboutLibraries' Android plugin (`com.mikepenz.aboutlibraries.plugin.android`, same version as here) so the list covers all its libraries, and keeps the generated raw resource from resource shrinking (`res/raw/keep.xml` with `tools:keep="@raw/aboutlibraries"`).
- The app's AGP and Kotlin versions must equal softfog's; the app's CI compares the two catalogs and fails with a clear message otherwise.
- CI checks out submodules (`actions/checkout` with `submodules: true`). A local clone needs `git submodule update --init` once, and again after a pull that moves the pointer.
- The library's manifest adds `INTERNET`, `REQUEST_INSTALL_PACKAGES`, `POST_NOTIFICATIONS` and the two receivers to the app by manifest merge.

## SoftFogConfig
Passed once to `SoftFog.init(app, config)` from `Application.onCreate`.

| Field | Meaning |
|---|---|
| `appName` | Shown in titles and notifications |
| `icon` | Monochrome vector drawable: notification small icon and About header |
| `version` | `AppVersion(name = APP_VERSION, revisionDate = REVISION_DATE, run = BUILD_RUN, commit)`; run 0 and empty commit for local builds. `version.hud` is the line apps show in their main UI (a footer or similar that is always visible, never cut off): `v0.5.12 (66) · 2026-12-09`, `(local)` for run 0 (D-012) |
| `repo` | GitHub `owner/name`; releases and the source link |
| `apks` | `ApkVariant(glob, abis)` list, most specific first (below) |
| `license` | `AppLicense(spdx, holder, textAsset)`: the app's own licence |
| `nativeLibs` | `NativeLib(name, version, spdx, textAssets, url)` per native library |
| `noticeAsset` | Notice file in assets (versions, sources, relinking) |
| `aboutLibraries` | The app's `R.raw.aboutlibraries`; null shows native entries only |
| `busy` | The busy hook (below); `BusyHook.None` by default |
| `updatedNote` | A sentence added to the "updated" notification |
| `changelogAsset` | The app's `CHANGELOG.md` in assets, for About's What's new and full changelog (`04-changelog.md`) |
| `log` | Receives the updater's log lines for the app's own diagnostics; null by default (D-009) |

Apps set `BUILD_RUN` from `GITHUB_RUN_NUMBER` and the commit from `GITHUB_SHA` at build time (0 and empty locally).

### APK variants
`ApkVariant("amvc-*-armeabi-v7a.apk", abis = setOf("armeabi-v7a"))`, then `ApkVariant("amvc-*.apk")`. The library reads the native ABIs present in the installed APK (`lib/<abi>/` entries) and uses the first variant whose `abis` equals them, else the first without `abis`. A release asset belongs to variant *i* when variant *i*'s glob matches it and no earlier glob does, so the universal glob never picks the armeabi-v7a file. The text before the first `*` is the prefix the version number follows ("amvc-0.0.9-…").

### Busy hook
Android stops the app while it replaces it, so running work must be safe first.

```kotlin
interface BusyHook {
    suspend fun prepareForInstall(): Readiness   // Ready, or Busy("A benchmark is running")
    fun installAbandoned() {}                    // undo prepare: failed, cancelled or declined
}
```

- Called before the download starts and again just before the install is committed (the app may have started work meanwhile). It may suspend, for example while a job reaches a checkpoint, and must be safe to call twice.
- Busy stops the update with the app's reason; nothing is downloaded, or the staged session is abandoned.
- `installAbandoned` is called once if an update fails, is cancelled or is declined after the hook said Ready.
- `SoftFog.updater.active` (a `StateFlow<Boolean>`) is true from preparing until the install ends; apps disable starting long work while it is true.

## Placement in apps
Settings → About; apps without Settings: ⋮ → About, with the schedule on About (`AboutScreen(showSchedule = true)`) until Settings exists, then `UpdateScheduleSetting()` in Settings. The app shows `UpdateBanner` on its main screen and calls `SoftFog.updater.checkOnOpen()` on a real start (not on rotation).
