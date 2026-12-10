# About, Developer options and licences

## App header (D-012)
Each app shows one version line in its own header: "v0.0.11 · 2026-12-08" (`AppVersion.hud`). Off the Stable channel, and in a local build, it names the build: "v0.0.11 · run44 · 2026-12-08" (`AppVersion.hud(true)`, "local build" when the run is 0). Compose screens call `rememberHudText()`, which follows the channel as the user changes it. A Stable release is the promoted dev APK unchanged, so the APK can't know whether it is Stable; the channel decides. Logs and reports keep the full build line regardless.

## About screen (`AboutScreen(onBack, onLicenses, showSchedule)`)
From top to bottom:
- Header: app icon and name; "Version 0.0.9 · 2026-12-06" (APP_VERSION and REVISION_DATE together); "Build 52 · commit abc1234" or "Local build". Tapping this block is the Developer options gesture.
- Update card: the channel when it isn't Stable; what is new (label, commit, size, ⓘ for What's new, up to three highlights; `04-changelog.md`), or the newest release in the channel and "You're up to date"; the last check's result in local time; progress and every state of a running check or install; **Check now**, **Update to …**, **Cancel**; GitHub's remaining requests and reset time.
- Automatic update checks (the schedule), while the app has no Settings screen.
- Developer options, when shown.
- What's new in this version (collapsed) and **Full changelog**, when the app bundles a changelog (`04-changelog.md`).
- The app's licence, only when the app has one (`SoftFogConfig.license`; tap: full text from assets), **Open-source licences**, **Copy device info**. No link to the source repository or commits, and nothing else that names where the app is hosted; the header's build line shows the short commit as plain text (D-008).
- "SoftFog Core 0.4.0": the library's product name in display text is "SoftFog Core"; `core` stays lowercase in code, paths and Gradle coordinates (D-008).

Links open in the browser; with no app to open them, the link is copied instead and the user is told.

### Copy device info
Puts on the clipboard: app name, version, revision date, build run, commit, package, update channel, core version; the installed APK's native ABIs, size and update file pattern; manufacturer, model, device, hardware; Android version, API level, security patch; ABIs; total and available memory, low-RAM flag; free app storage; the time copied (UTC). Android 13+ shows its own clipboard confirmation; older versions get a snackbar.

## Developer options (D-003)
- Hidden by default so typical users never see a dev channel.
- Shown by tapping the version block 7 times, taps at most 3 s apart; from the 4th tap a snackbar counts down ("3 more taps to show developer options"), as Android's "Build number" does. Once shown: "Developer options are already shown".
- The section holds the update channel (Stable or Dev, with a note that Dev builds are untested and that returning to Stable never downgrades) and **Hide developer options**, which also returns to Stable.
- The card uses the secondary container colour (a muted tint of the app's seed hue), set apart from the other cards without a new hue; its controls are disabled while an install is under way.
- The state is saved with the updater's and survives updates.

## Licences screen (`LicensesScreen(onBack)`)
- "This app", only when the app has a licence: name, SPDX id, copyright holder; tap for the full text.
- "Native libraries": each `NativeLib` with version, SPDX id and URL; tap for its licence texts from assets, one after another. Then the notice file, if any (the section is called "Notices" when there are no native libraries).
- "Libraries": the Maven libraries AboutLibraries collected from the app's dependencies at build time (`R.raw.aboutlibraries`), with their licences.

## Update banner (`UpdateBanner(onOpen)`)
On the app's main screen: "Update available: v0.1.0" (or "0.0.10 · build 53" on the Dev channel) with **View**, which opens About. Nothing is shown when there is no update.
