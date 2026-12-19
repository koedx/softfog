# In-app updates

The updater is apkdelta's method in Kotlin, moved here from tbdm 0.4.x (tbdm D-042 to D-048) so every SoftFog app updates itself the same way. Code: `core/.../update/`.

## Channels
- **Stable** (default): normal GitHub releases (not pre-releases) tagged `vX.Y.Z`.
- **Dev**: CI's `dev-<sha7>-run<N>` pre-releases, plus stable releases. Chosen in the hidden Developer options on the About screen (`03-about-licences.md`); hiding them returns to Stable.
- **Beta** is reserved (`vX.Y.Z-beta.N` pre-releases would fit between); such tags are ignored for now.
- The channel is a runtime setting, kept across updates; nothing about it is built into the APK, so a promoted stable APK is the same file as the dev build it came from (D-003).

## Finding a release
- One request, `GET https://api.github.com/repos/<repo>/releases?per_page=30`, without a token, with the saved ETag as `If-None-Match`. UNVERIFIED: answers of 304 don't count against the rate limit.
- A release is a candidate when it is not a draft, its tag is `vX.Y.Z` (and not a pre-release) or `dev-<hex>-run<N>`, and exactly one asset matches the app's APK variant (`01-config.md`) with a SHA-256 digest from GitHub. Others are skipped.
- A stable release's version comes from its tag; a dev build's from its asset name (after the glob's prefix); its run number from the tag.
- The candidate list (both channels) is saved, so switching channels needs no new request.
- Unauthenticated requests are limited to 60 an hour per IP address, shared with anything else behind it. The app reads `X-RateLimit-Remaining` and `X-RateLimit-Reset` from every answer and treats them as the truth. Downloading the APK (release asset URL, range requests) is not an API call.
- Each release's body is kept as its notes (cut at `<!-- softfog-notes-end -->`, at most 6000 characters), only for releases newer than the installed build; `04-changelog.md` covers how they are written and shown.

## Ordering (D-003)
One order for both channels: **version**, then **stable above dev builds of the same version**, then **run number**. The offer is the highest candidate in the channel that is newer than the installed build:
- A higher version is newer; a lower one never is (no downgrade).
- Same version, stable release: newer unless it is the installed file itself (same SHA-256). This relies on the release convention that APP_VERSION is bumped in the first commit after a stable tag, so dev builds of version X all come before stable X.
- Same version, dev build: newer when its run number is higher, unless the installed build is that version's stable release.
- A local build (run 0) compares by version; a dev build of the same version is never offered to it.
- The installed APK's SHA-256 is computed only when a same-version rule needs it, once per installed file (keyed by path, size and modification time), off the main thread.
- Switching from Dev to Stable therefore keeps the installed dev build until a stable release newer than it appears.

## Silent checks and their limits
- A silent check only looks; it never downloads or installs. If something newer exists, the app's main screen shows the update banner, and the user installs from About.
- Limits, all kept across restarts: at least **15 minutes between silent checks**, at most **10 silent checks in any rolling hour**, and no silent check while the last answer said fewer than 15 requests remain.
- **Check now** is always available, ignores the gap and the cap, and only stops when GitHub says the limit is used up, naming the reset time in local time.
- Silent checks need a connection and are never an up-front gate.

## Schedule
**When the app opens** (default; limited as above), **Daily**, **Weekly**, **Never** (manual only). Daily and weekly mean at most one automatic check per day or week, made when the app opens; nothing runs in the background.

## Install
- The user starts it. Order: install permission (`canRequestPackageInstalls`; else the NeedsInstallPermission state with a button to Android's setting), free space (APK size plus 32 MiB), the busy hook (`01-config.md`), then the download.
- When the permission is off, the update remembers the release it was started for and when (`permissionWait`, D-011). Each time the screen with the update card resumes, the updater checks the permission again; once it is on, and while the wait is under an hour old and that release is still on offer, the card's button reads **Continue update to X** with a line saying Android now allows installs. One tap continues; nothing installs by itself. This works whether or not Android stopped the app while the user changed the setting (UNVERIFIED: Android 10 stops the app when "Install unknown apps" changes; seen as the app closing on the tablet 2026-12-08). The wait is cleared when an install passes the permission check or after an hour.
- Delta: the installed APK (`applicationInfo.sourceDir`) is the seed; the new APK's zip layout is read with two small range requests; unchanged entries of 64 KiB or more are copied from the seed and everything else is fetched with one range request per piece, retried up to 5 times. Bytes stream into a `PackageInstaller` session (no temp file) while a SHA-256 is computed; the session is committed only if it equals GitHub's digest, else abandoned. A delta that doesn't verify is retried once as a whole-file download. An interrupted download restarts; the session isn't resumed.
- Redirects to the release CDN are followed by hand (HTTPS only, at most 5) so the Range header goes along.
- The busy hook is asked again just before the commit; Busy then abandons the staged session. Each ask waits at most 30 s; no answer counts as Busy ("it didn't reach a safe point within 30 seconds"), so Preparing never hangs (D-009). Cancel works during Preparing.
- After the commit the card waits for Android's confirmation. Android may refuse to open that screen while the app is in the background, or the user may dismiss it, so the card offers **Open the confirmation** and **Cancel**; Cancel abandons the session, tells the app (`installAbandoned`, so paused work resumes) and returns the card to normal. The app never has to be force-stopped.
- Leftover install sessions (an earlier process staged or committed one and never finished) take space until Android drops them. At startup the updater abandons each of the app's sessions that was never committed, and each committed one except its recorded last commit (`UpdateData.committed`, id and UTC time) while that is under an hour old; Android 10 gives no session creation time (`SessionInfo.getCreatedMillis` is API 30), so the record supplies the age. Sessions this process created are never touched. Each is logged with its id and size (D-011).
- Progress counts only bytes fetched over the network: bytes, speed, time left.
- Delta savings are shown in the same words by every app (`DeltaText`, D-007): the offer reads "full APK 9.4 MiB · this update ≈ 1.3 MiB (86% less)", estimated once in the background when the card shows it (the same two range reads as the install, to the release CDN, not the rate-limited API); until the estimate arrives, or if it fails, it reads "full APK 9.4 MiB". A saving under 5% reads "(whole file needed)". During the download the card and the notification add "Full APK 9.4 MiB; 8.1 MiB copied from the installed version", and the "updated" notification starts with "Downloaded 1.3 MiB instead of 9.4 MiB". A whole-file download claims no saving.
- Android asks for confirmation on every update on Android 10 and 11; the first time it also asks to allow installs from this app.
- **Silent install with Shizuku** (D-014), off by default, a switch on the update card with Shizuku's state in one line (not installed, not running, too old, allow this app, ready) and **Allow in Shizuku** when its permission is missing. When the switch is on and Shizuku is ready at the start of an install, Android's install permission isn't needed: the APK is rebuilt and verified the same way, but into `cacheDir/softfog-update.apk` instead of a session; the busy hook is asked, then `ShizukuInstallService` (a Shizuku user service in daemon mode, so it outlives the app being replaced, running as the shell user) runs `pm install -r -i <app package> -S <size>` reading the file through a ParcelFileDescriptor, and `am start` on the launch screen afterwards when the app was on screen. The card and notification show "Installing through Shizuku". A failure comes back as pm's "Failure [...]" text and is handled like a declined install (`installAbandoned`); if the service can't be reached, the verified file goes to Android's installer as usual. The staged file is deleted after the install, and at startup if an earlier process left it. The user still starts each update; only Android's confirmation is skipped. Shizuku must be started again after every reboot (on Android 11+ through wireless debugging, which needs Wi-Fi, or from a computer or another device over adb). UNVERIFIED: that Shizuku keeps the daemon service through the app's replacement (else the app doesn't reopen, and the "updated" notification remains), and that no "verify apps over USB" check prompts for an adb-flagged install.

## Notifications
- While an install runs, one notification (channel "Update progress", `softfog_update_progress`, low importance) follows it: getting ready, then "Updating <app> · 42%" with speed, time left and Cancel, then "<app> update ready" (tap to reopen Android's confirmation screen), "Android needs your OK to update <app>" (tap opens the setting; "…then come back to <app> to continue") or a failure with the reason. Checks never show one.
- Android stops the app while it replaces it and never reopens it, and since Android 10 an app can't open its own screen from the background. Reopening (D-013), tried in order:
  - **Install result to an activity.** When the app is on screen at the commit, Android's answer goes to `InstallResultActivity` (invisible, excluded from Recents) instead of the receiver. Android sends it itself, which may count as a start "from a PendingIntent sent by the system": on success it opens the new version's launch screen. Every other answer is handled as the receiver handles it. When the app isn't on screen, the answer goes to the receiver as before, so a refused start can't swallow a failure or the confirmation. The class name must stay: a commit from the old version points at it. (UNVERIFIED on Android 10 and 11: whether Android delivers the answer to the replaced app and allows the start.)
  - **Display over other apps.** If the user allowed it, the `MY_PACKAGE_REPLACED` receiver of the new version opens the app, unless the install result just did. Not offered on low-RAM devices (`isLowRamDevice`; UNVERIFIED for the tablet).
  - **Notification.** The new version posts "<app> updated to X (build N) · Tap to open it" with an **Open** action, on the high-importance channel "App updated" (`softfog_updated`, so it shows on screen; replaces the default-importance `softfog_updates`, which is deleted), from the `MY_PACKAGE_REPLACED` receiver, only after an update the app started itself (a flag written just before the commit), never after an adb or apkdelta install. Withdrawn when the app opens; none when the install result already reopened it.
  - The first activity of the new version records how it came back (`ReopenHow`: by itself, through Display over other apps, from the notification, or by hand, the first two counting only within 8 s of the attempt) and logs it. `Updater.reopenSupport()` reports it with whether Display over other apps is available and on, for apps' self-checks; its `summary` is the one wording. The update card shows that line and, when it would help, **Allow Display over other apps**, which opens Android's page for the app.
- On Android 13+ the notification permission is asked for when the user first taps Update; the update runs whether or not it is granted.

## Saved state
One JSON value in SharedPreferences `softfog_updates` (schedule, channel, Developer options shown, silent install with Shizuku, limiter state, ETag, candidates, last result, installed digest, permission wait, last committed session), written synchronously on every change. The "started by the app" flag and the reopen record (awaiting, last attempt, last outcome) live in `softfog_updater`. Times are epoch milliseconds, UTC.

## First update after an app gains INTERNET (Android 10)
An app that gains the INTERNET permission through an update (amvc 0.0.8 to 0.0.9) can keep a stale per-app network permission in the system's network daemon, so `socket()` fails with EPERM ("no connection to GitHub: socket failed: EPERM") although `dumpsys package` shows `INTERNET: granted=true`. Either of these clears it:
- Reboot (rebuilds the table at boot).
- Uninstall and reinstall (saved state is lost; back it up first).
Affects only an update that adds INTERNET, once; a fresh install is unaffected. Not seen on Android 12 and later. Prefer the reinstall where a reboot costs something (the dev tablet loses adb and Shizuku access on reboot).
