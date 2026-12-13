# Decisions

Append-only. One entry per decision: what, why, what it supersedes. Dates are UTC.

## D-001 · 2026-12-06
What: softfog is the shared Android library of SoftFog apps: one module `core`, package `app.softfog.core` (subpackages `update`, `about`), Compose and Material 3, MIT, copyright SoftFog Studios, its own spec per the global workflow. Apps include it as a git submodule at `softfog/`, built with the app as a composite build (`app.softfog:core`); CI checks out submodules. It holds the updater (from tbdm), the About screen and the licences screen (AboutLibraries plus manual native entries). Apps pass a `SoftFogConfig` (repo, APK variants, build run, app name and icon, licence, native-library notices, busy hook). Release rules stay in apkdelta's docs, linked.
Why: Decided in amvc D-065 (2026-12-05, confirmed by the user): every SoftFog app needs the same updater and About page, and one library avoids copying fixes between apps; a submodule needs no package publishing.
Supersedes: nothing.

## D-002 · 2026-12-06
What: No new runtime libraries for networking, JSON or storage: the updater uses the platform's `HttpURLConnection` (redirects followed by hand so Range headers survive), `org.json`, and SharedPreferences holding one JSON value, instead of tbdm's OkHttp, kotlinx.serialization and DataStore.
Why: User's choice (2026-12-06) of the lean option: amvc had none of those libraries, and the tablet is storage-constrained. AboutLibraries still brings kotlinx-serialization (it needs it), so only the HTTP and storage libraries are avoided.
Supersedes: nothing.

## D-003 · 2026-12-06
What: Update channels. Stable (default; `vX.Y.Z` releases) and Dev (`dev-<sha7>-run<N>` pre-releases plus stable); Beta reserved. Dev is chosen in a hidden Developer options section on About, shown by tapping the version 7 times; hiding it returns to Stable; the update card names the channel when it isn't Stable. One order: version, then stable above dev of the same version, then run number; nothing older is offered. The channel is a runtime setting, so promoted stable APKs are the tested dev build's bytes; a same-version stable release is told apart from the installed dev build by SHA-256.
Why: User request (2026-12-06): shipped apps install stable releases only by default, while development and troubleshooting need dev builds through the same updater; hidden like Android's own developer options so typical users aren't confused. Promotion ("build once, promote") and the version bump after a stable tag were recommended and accepted; they make one ordering rule work for both channels, like semver pre-releases (0.1.0-dev.45 before 0.1.0).
Supersedes: tbdm's single dev-only lookup (tbdm `12-updates.md`) for the shared library.

## D-004 · 2026-12-06
What: softfog's `gradle/libs.versions.toml` holds the reference AGP and Kotlin versions; apps must use the same ones, and their CI fails with a clear message when the catalogs differ.
Why: Accepted recommendation (2026-12-06): a composite build loads both builds' plugins, and mismatched AGP or Kotlin versions fail in confusing ways or not at all until later.
Supersedes: nothing.

## D-005 · 2026-12-06
What: The update is announced by a banner on the app's main screen and installed from About; the busy hook is asked before the download and again before the commit, and its `installAbandoned` undoes a Ready when the update fails, is cancelled or is declined. `SoftFog.updater.active` lets apps block long work during an install.
Why: amvc's busy rule (D-065: no install during a bench run; jobs paused at a checkpoint first) and the user's choice (2026-12-06) that paused jobs resume on their own when an update is abandoned. Asking twice covers work started during the download.
Supersedes: tbdm's direct pause of its download service.

## D-006 · 2026-12-07
What: Every app keeps a Keep a Changelog `CHANGELOG.md` whose sections start with Highlights. CI writes each GitHub release's notes from it with `tools/release_notes.py` (dev: Unreleased highlights plus the build's commits; stable: the version's section, required for a tag). The updater shows the offered release's highlights on the update card and all notes since the installed build in a What's new modal bottom sheet from an ⓘ button next to the commit. About shows What's new in the installed version (bundled asset, collapsed by default) and the full changelog on its own screen. `SoftFogConfig.changelogAsset` is new; Markdown is rendered by a small built-in subset renderer. Apps must bundle the asset, pass it, and publish notes with the script (core 0.2.0).
Why: User request (2026-12-07): build changelogs with an executive summary first, shown from the updater and kept on About. Accepted recommendations: notes in the release body (no extra request), a modal bottom sheet rather than a non-blocking pop-under (Material 3's pattern for supplementary content; an overlay would cover the update controls on a 7" screen), cumulative notes so skipped builds aren't lost, the full history on its own screen rather than inside an expanding panel, and no Markdown dependency.
Supersedes: nothing.

## D-007 · 2026-12-07
What: The updater shows what a delta update saves, worded once in core (`DeltaText`) so every app says it the same way: the full APK size beside the estimated download and the percentage saved on the update card, the bytes copied from the installed version during the download (card and notification), and "Downloaded X instead of Y" on the updated notification. The estimate is planned lazily when the card shows an offer. Public API: `UpdateState.Downloading.apkSize`, `Updater.estimates` and `Updater.estimate(release)` are new and additive; apps change nothing beyond moving the submodule pointer (core 0.3.0).
Why: User request (2026-12-07): emphasize the bandwidth delta updates save, and put the wording in softfog so it reaches every app. Sizes use MiB like the rest of core. A saving under 5% isn't worth claiming.
Supersedes: the bare APK size on the update card (D-006's card line).

## D-008 · 2026-12-07
What: About shows no source-code link, commit link or other pointer to the GitHub repository, and the What's new sheet drops its "Release page on GitHub" button; the short commit stays as plain text in the header. `SoftFogConfig.license` is optional (null by default); without it About and the licences screen show no licence for the app. Display text names the library "SoftFog Core" (product name, title case); code, paths and coordinates keep lowercase `core`. Public API: `license` becomes `AppLicense?` with default null; apps that pass one change nothing, apps without a licence omit it (tbdm). core 0.4.0.
Why: User preferences (2026-12-07): add licences only where required; don't advertise the GitHub account in apps. Title case is the convention for a named product ("Android Jetpack", "Spring Boot"); lowercase reads as a generic noun.
Supersedes: the Source code and commit rows of `03-about-licences.md`; the required licence of D-001's config.

## D-009 · 2026-12-07
What: The updater can't get stuck. The busy hook gets 30 s per ask (no answer = Busy, with that reason). While waiting for Android's confirmation the card shows "Open the confirmation" and Cancel; Cancel abandons the committed session and calls `installAbandoned`. Opening the confirmation from the result receiver no longer throws when Android refuses a background start. New `SoftFogConfig.log: ((String) -> Unit)?` receives the updater's log lines for the app's own diagnostics. Public API: `SoftFogConfig.log` (optional), `Updater.reopenConfirmation()`; `Updater.cancel()` now also ends a wait for confirmation. Apps change nothing unless they want the log (tbdm passes its AppLog). core 0.5.0.
Why: User report (2026-12-07, tbdm): an update stalled on a waiting message after a download had failed on a network drop, and only force-stopping the app got out of it. Whether it was the busy hook or the confirmation, neither wait may be endless.
Supersedes: nothing.

## D-010 · 2026-12-08
What: Apps can't silently fall behind core. Each core version is tagged `core-vX.Y.Z` and published on a `release` branch by CI when a commit that changes `SoftFogCore.VERSION` passes; apps set `branch = release` for the submodule and run Dependabot's `gitsubmodule` updates daily, merging its PRs by hand with a CHANGELOG line. `status.md` lists the consumers and what each pins; a core release is done when every consumer has moved or the table says why not. Tags for 0.1.0 to 0.5.0 were added to their commits after the fact. Public API: none; apps add `branch = release` to `.gitmodules` and a `.github/dependabot.yml`.
Why: amvc was still on core 0.2.0 when core was at 0.5.0 (found 2026-12-08 while tracing an in-app update that didn't finish), so it lacked D-009's fixes. Dependabot's submodule updates are the standard way to keep a pinned submodule current; following `release` instead of `main` keeps docs and in-between commits out of the PRs. Publishing core as a Maven artifact was considered and deferred until there are three or more apps.
Supersedes: nothing.

## D-011 · 2026-12-08
What: An update that stops for Android's install permission can be continued with one tap. The updater saves the release and the time (`UpdateData.permissionWait`), rechecks the permission whenever the update card's screen resumes (`Updater.recheckPermission()`), and offers **Continue update to X** while the wait is under an hour old and the release is still on offer (`Updater.continuable`); the texts say "come back to continue" instead of "press back, then tap Update again". At startup the updater abandons the app's leftover install sessions: never committed, or committed but not its recorded last commit (`UpdateData.committed`) under an hour old; the record exists because Android 10 has no session creation time (`getCreatedMillis` is API 30). Public API: `Updater.continuable`, `Updater.recheckPermission()`, `PermissionWait`, `UpdateData.permissionWait`, `CommittedSession`, `UpdateData.committed`, `LeftoverSessions`, all additive; apps change nothing beyond moving the submodule pointer (`UpdateCard` calls the recheck itself). core 0.6.0.
Why: amvc on the tablet (2026-12-08): tapping to allow installs closed the app, and the update never finished; the log showed Android changing amvc's install permission at that moment. If Android stops the app there, the update's state was lost; even when it doesn't, the user had to find the Update button again. One tap rather than an automatic continue keeps the rule that nothing downloads or installs without the user starting it (lgtm on the recommendation). Leftover sessions cost space on a storage-constrained tablet.
Supersedes: "press back, then tap Update again" in the card and notification texts.

## D-012 · 2026-12-10
What: `AppVersion.hud` includes the CI run number: `v0.5.12 (66) · 2026-12-09`, `(local)` for run 0. Apps show it in their main UI (a footer or similar that is always visible), never cut off; About keeps the commit. Public API: `AppVersion.hud`'s text changes; apps that show it change nothing, apps with their own HUD string switch to `version.hud` (tbdm D-072). core 0.7.0.
Why: User request (2026-12-09/10, tbdm thread): several dev builds share one version, the user doesn't want to open About to tell installs apart, and the format should live in SoftFog Core so every app picks it up ("lets do this thru sfc hud … so its centralized/propagates"). Global workflow rule W-020 in dotfiles.
Supersedes: `AppVersion.hud` as `v<name> · <revisionDate>`.

## D-013 · 2026-12-13
What: After an in-app update the app tries to reopen itself. With the app on screen at the commit, the install result goes to a new invisible `InstallResultActivity`, which opens the new version on success; otherwise to the receiver as before. If the user allowed Display over other apps (core now declares `SYSTEM_ALERT_WINDOW`; the user grants it from the update card), the new version's `MY_PACKAGE_REPLACED` receiver opens the app. The "updated" notification stays as the fallback on a new high-importance channel `softfog_updated` with an Open action (the old `softfog_updates` channel is deleted) and is withdrawn once the app is open. The first activity after the update records how it came back. Public API, all additive: `Updater.reopenSupport()`, `Updater.overlaySettingsIntent()`, `ReopenSupport`, `ReopenRecord`, `ReopenHow`; `UpdatedReceiver.CHANNEL` is now `softfog_updated`. Apps change nothing beyond moving the submodule pointer; an app with a self-check should show `reopenSupport().summary` (tbdm does). An app that doesn't want the overlay permission removes it with `tools:node="remove"`. core 0.8.0.
Why: User request (2026-12-13, tbdm thread): an update closes the app and it has to be reopened from Recents or the launcher. Android's background-start rules allow a start from a PendingIntent sent by the system and by apps holding Display over other apps; both are tried in core so every SoftFog app gets them. A separate updater app that stays on screen and reopens the app was considered and kept as plan B (a second APK to sign and keep allowed, callers to verify across different signing keys, and it still can't skip Android's confirmation on Android 10 and 11); approved as recommended.
Supersedes: the default-importance "updated" notification as the only way back (D-001's notification channel `softfog_updates`).
