# Status

Spec version 0.11.1 · Revision date 2026-12-31. core 0.11.1: a Shizuku timeout falls back to Android's installer (`decisions/20261231T0720Z-shizuku-timeout-is-no-cancel.md`), tested in a simulated Android 10, not yet on a device. core 0.11.0: the changelog screen as summaries with a position readout and outline, and one notes file per release (`decisions/20261230T2205Z-notes-files-and-position.md`); the screen is tested in a simulated Android 14, not yet on a device. core 0.10.0: updates by release patch (`decisions/20261228T1129Z-update-patches.md`), tested end to end in a simulated Android 10 and with four of amvc's real patches, not yet on a device. core 0.9.0: optional silent installs through Shizuku (D-014), not yet tried on a device. core 0.8.0: the app tries to reopen itself after an in-app update (D-013), not yet tried on a device. core 0.7.0: the HUD shows the CI run (D-012). core 0.6.0: continue an update after the install permission is granted, leftover install sessions abandoned at startup (D-011). core 0.5.0 is built: bounded busy-hook wait, cancellable confirmation wait, app log hook (D-009); About without repository links (D-008); delta savings wording (D-007, not yet seen on a device); updater with channels and release notes, About with Developer options, What's new and full changelog, licences, update banner. JVM unit tests (rate limiter, delta planner, release ordering and channels, saved state, tap gesture, formatting, config) and lint run in CI with the sample app's release build. First user: amvc 0.0.9, verified on the tablet 2026-12-07 (in-app update from build 31 to 33: delta download, SHA-256 check, Android's confirmation, "updated" notification). tbdm migrates later.

## Consumers
Apps that include core and the version each pins. A core release is done when every row shows it, or the row says why not (D-010).

| App | Pins | Updates by | Note |
|---|---|---|---|
| amvc | core 0.10.0 (`bbad754`) | Dependabot | moved by hand 2026-12-28 UTC, with a changelog line |
| tbdm | core 0.8.0 (`1db31e0`) | Dependabot | moved by hand 2026-12-13 for the reopen line in its self-check (tbdm D-117) |

## UNVERIFIED claims
- Why Shizuku's install service didn't answer on an Android 14 phone (AT&T Motivate Pro 5G) with Shizuku running. Test: update again on core 0.11.1; Diagnostics → Update shows whether it answers within 30 s.
- The changelog screen scrolls smoothly on the tablet with 88 releases, all expanded, and its outline sheet leaves the keyboard closed until the box is tapped. Test: tbdm on core 0.11.0, About → Full changelog.
- An update by patch on the tablet: time and memory of the rebuild, and the texts on the card. Test: update amvc in the app from the first build with core 0.10.0 to the next; the "updated" notification says about 0.5 MB instead of 9.9 MB.
- After a self-update on Android 10 and 11, Android delivers the install result to the new version's `InstallResultActivity` and lets it open the app (D-013). Test: update tbdm or amvc in the app on the tablet and the phone; Diagnostics shows "Reopened after the update to X: Result".
- Android 10 doesn't offer Display over other apps on the Score 7T because it is a low-RAM device (D-013). Test: the update card shows the "doesn't offer" line, or `adb -s emulator-5554 shell getprop ro.config.low_ram`.
- On Android 14+ the creator opt-in (`MODE_BACKGROUND_ACTIVITY_START_ALLOWED`) is enough for the install result's start (D-013). Test: an Android 14+ device, when one is used.
- Android 10 stops the app when the user changes "Install unknown apps" for it, so the update in progress is lost (the reason for D-011). Test: update amvc in the app with the permission off, `am_kill` in `adb logcat -b events`.
- The one-tap continue and the leftover-session cleanup work on the tablet (D-011). Test: amvc after moving to core 0.6.0.
- GitHub's answers of 304 to `If-None-Match` don't count against the unauthenticated rate limit.
- AboutLibraries' list survives R8 and resource shrinking in the app (it does in the sample: `raw/aboutlibraries` kept under an obfuscated path).
- Whether `pm uninstall -k` (keeps app data) followed by a reinstall also clears the EPERM above, so settings survive without a backup. Test: next time an update adds INTERNET, or reproduce with a build that drops and re-adds it.
- Compose's link annotations in the Markdown renderer open links (or copy them when no browser exists) on Android 10. Test: amvc 0.0.10 What's new sheet on the tablet.
- The What's new modal bottom sheet scrolls long notes without fighting the sheet's drag on the tablet. Test: amvc 0.0.10.

## Open questions
- Whether to add Beta (`vX.Y.Z-beta.N`) once an app has outside testers.
- Whether tbdm's Settings → Updates screen becomes `UpdateCard` plus `UpdateScheduleSetting` in its Settings, with About holding the rest (decide when tbdm migrates).
