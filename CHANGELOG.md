# Changelog

Changes to SoftFog core, the shared library of SoftFog apps. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/); versions are semantic. Apps pin a
commit by submodule, so each section names what an app must change to move to it.

## [Unreleased]

## [0.12.0] - 2026-12-31

The version line opens About, the same way in every app

### Added
- `VersionLabel(onOpenAbout)`: the version line for the app's main UI; a tap opens About. An app that shows `version.hud` itself replaces that text with it and keeps its menu entry for About; nothing breaks without that.

## [0.11.1] - 2026-12-31

An update no longer says "cancelled" when Shizuku doesn't answer

### Added
- `Updater.silentProblem`: why Android asks although Shizuku was ready. Apps change nothing beyond the submodule pointer; one that words the updater's state itself should show it.

### Fixed
- When Shizuku's install helper didn't start in time, the update ended with "Update cancelled". It now waits up to 30 s, then goes on with Android's installer and says why.
- The "update ready" notification opens Android's confirmation instead of the app.

## [0.11.0] - 2026-12-30

The full changelog opens as one line per release, and says where you are in it

### Highlights
- Full changelog: every release in one line; tap one for its notes, or jump by version, number or percentage
- Apps can keep one notes file per release instead of a growing Unreleased section

### Added
- Full changelog: a breadcrumb with the release series and dates, an `i/N · %` readout with a gauge on long changelogs, and an outline with a jump box behind both. It reopens where you left it while the app runs.
- `tools/release_notes.py --dir changelog`: notes, checks, the newest version and a joined changelog from files named `X.Y.Z.md`. An app that moves to it passes the joined text as its bundled changelog and `--dir` in CI; apps with a `CHANGELOG.md` change nothing.
- A paragraph right under a version's heading is its summary; without one the first highlight or change stands in.
- `app.softfog.core.position`: `ListPosition`, `JumpTarget`, `PositionReadout`, `PositionGauge`, for apps' own long lists.

### Changed
- What's new in this version shows the summary first.

## [0.10.0] - 2026-12-28

### Highlights
- In-app updates download only what really changed: for amvc about 0.5 MB instead of 9.9 MB

### Added
- Updates use apkdelta's release patches when the release has one from the installed build; else the changed files, else the whole APK, as before. Dependency `org.tukaani:xz` 1.13 (0BSD, 37 KB after shrinking). `UpdatePatch`, `UpdateRelease.patches`, `UpdateRelease.patchFrom`, `NetworkException`. Apps change nothing beyond the submodule pointer; their CI publishes the patches (koedx/apkdelta `release-patches.yml`).

### Changed
- An update started right after the app opens can no longer lose its staged file to the startup cleanup.
- A network failure during an update ends it after 5 tries, instead of starting over with the whole APK.
- `Releases.dropSeenNotes` is now `trimSeen` (it also drops patches). Apps don't call it.

## [0.9.0] - 2026-12-19

### Highlights
- Updates can install without Android's confirmation when Shizuku is running: turn on "Install silently with Shizuku" on the update card

### Added
- `PrepareUpdateReceiver`: apd asks the app over adb to get ready before installing (`app.softfog.core.PREPARE_UPDATE`, `UPDATE_ABANDONED`), so its busy hook runs as for an in-app update (D-015).
- `Updater.setShizuku`, `Updater.shizukuStatus()`, `Updater.requestShizuku()`, `ShizukuStatus`, `UpdateState.InstallingSilently`, `ShizukuSetting` (D-014). Dependencies `dev.rikka.shizuku:api` and `:provider` 13.1.5 (MIT). Apps change nothing beyond the submodule pointer; an app whose `when` over `UpdateState` is exhaustive adds `InstallingSilently`, and an app with its own settings screen may show `ShizukuSetting`.

## [0.8.0] - 2026-12-13

### Highlights
- After an update the app tries to reopen by itself, instead of leaving you to find it in Recents
- If it can't, the "updated" notification pops up on screen with an Open button

### Added
- `InstallResultActivity`: receives Android's install answer while the app is on screen and opens the new version on success (D-013).
- With Display over other apps allowed (button on the update card), the new version opens itself; core declares `SYSTEM_ALERT_WINDOW` (remove it with `tools:node="remove"` if an app doesn't want it).
- `Updater.reopenSupport()` (`ReopenSupport`, `ReopenRecord`, `ReopenHow`) and `Updater.overlaySettingsIntent()` for an app's self-check.

### Changed
- The "updated" notification uses the high-importance channel `softfog_updated` with an Open action and is withdrawn once the app is open; the old `softfog_updates` channel is deleted. Apps change nothing beyond moving the submodule pointer.

## [0.7.0] - 2026-12-10

### Highlights
- The version line in an app's main screen shows the build number too, e.g. v0.5.12 (66) · 2026-12-09, so you can tell which install you're on without opening About

### Changed
- `AppVersion.hud` is `v<name> (<run>) · <revisionDate>`, `(local)` for run 0 (D-012). Apps that show it change nothing; an app that builds its own HUD string should use `version.hud` instead, in its main UI and never cut off.

## [0.6.0] - 2026-12-08

### Highlights
- After allowing installs in Android's setting, one tap continues the update, even if Android closed the app meanwhile
- Leftover update files from an unfinished install are cleaned up when the app starts

### Added
- `Updater.continuable` and `Updater.recheckPermission()`; `UpdateCard` uses both, so apps change nothing (D-011).
- At startup the updater abandons the app's install sessions that were never committed, and committed ones other than its last commit while that is under an hour old (`LeftoverSessions`, `UpdateData.committed`).

### Changed
- The install-permission texts say "come back to continue" instead of "press back, then tap Update again".

## [0.5.0] - 2026-12-07

### Highlights
- An update can no longer hang: getting ready gives up after 30 seconds, and waiting for Android's confirmation can be reopened or cancelled
- Updater events can appear in the app's own diagnostics log

### Added
- `SoftFogConfig.log`: the updater's log lines for the app (D-009).
- `Updater.reopenConfirmation()` and an "Open the confirmation" button while Android's confirmation is awaited.

### Changed
- `Updater.cancel()` also ends a wait for Android's confirmation (abandons the session, calls `installAbandoned`).
- The busy hook gets 30 seconds per ask; no answer counts as Busy.

## [0.4.0] - 2026-12-07

### Highlights
- About no longer links to the source repository
- An app without a licence shows none

### Changed
- `SoftFogConfig.license` is optional (`AppLicense?`, default null). Apps that pass one change nothing (D-008).
- Display text says "SoftFog Core".

### Removed
- About's Source code and commit links; the What's new sheet's "Release page on GitHub" button.

## [0.3.0] - 2026-12-07

### Highlights
- The update card shows the full APK size and what the delta update downloads instead, with the saving in percent
- The download and the "updated" notification say how much came from the installed version

### Added
- `DeltaText`: shared wording for delta savings (D-007).
- `Updater.estimates` / `Updater.estimate(release)`: the planned download size of an offer, estimated in the background.
- `UpdateState.Downloading.apkSize`. Apps need no change beyond moving the submodule pointer.

## [0.2.0] - 2026-12-07

### Highlights
- Release notes in the updater: highlights on the update card, the full notes in a What's new sheet from the ⓘ button
- About shows What's new in the installed version, collapsed, and the full changelog on its own screen

### Added
- `SoftFogConfig.changelogAsset`: the app's `CHANGELOG.md` bundled in assets; About's What's new panel and Changelog screen read it (D-006).
- The updater reads each release's notes (the GitHub release body, up to `<!-- softfog-notes-end -->`) and keeps them only for releases newer than the installed build.
- `Offer.newer`: every release between the installed build and the offered one, newest first, so the What's new sheet shows notes of skipped builds too.
- `UpdateRelease.notes` and `UpdateRelease.commit` (a dev build's short commit, shown next to the offer).
- `tools/release_notes.py`: writes dev and stable release notes from `CHANGELOG.md` and the build's commits, and refuses a stable tag whose version has no section with highlights.
- A small Markdown renderer (headings, bullets, bold, code, links; web links only), so no Markdown library is needed.

### App changes needed
- Bundle `CHANGELOG.md` as an asset and pass `changelogAsset`; publish release notes with `tools/release_notes.py` (see spec `04-changelog.md`).

## [0.1.0] - 2026-12-06

### Highlights
- First release: in-app updater with Stable and Dev channels, About screen with hidden Developer options, open-source licences

### Added
- Updater from tbdm: delta download from the installed APK, SHA-256 check against GitHub's digest, rate-limited checks, notifications, busy hook (D-001 to D-005).
- About with version, build and commit, update card and schedule, source link, licence, Copy device info; Developer options after 7 taps on the version.
- Licences screen: the app's licence, native libraries with their texts and notice, and AboutLibraries' list.
