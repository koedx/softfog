# Status

Spec version 0.9.0 · Revision date 2026-12-19. core 0.9.0: optional silent installs through Shizuku (D-014), not yet tried on a device. core 0.8.0: the app tries to reopen itself after an in-app update (D-013), not yet tried on a device. core 0.7.0: the HUD shows the CI run (D-012). core 0.6.0: continue an update after the install permission is granted, leftover install sessions abandoned at startup (D-011). core 0.5.0 is built: bounded busy-hook wait, cancellable confirmation wait, app log hook (D-009); About without repository links (D-008); delta savings wording (D-007, not yet seen on a device); updater with channels and release notes, About with Developer options, What's new and full changelog, licences, update banner. JVM unit tests (rate limiter, delta planner, release ordering and channels, saved state, tap gesture, formatting, config) and lint run in CI with the sample app's release build. First user: amvc 0.0.9, verified on the tablet 2026-12-07 (in-app update from build 31 to 33: delta download, SHA-256 check, Android's confirmation, "updated" notification). tbdm migrates later.

## Consumers
Apps that include core and the version each pins. A core release is done when every row shows it, or the row says why not (D-010).

| App | Pins | Updates by | Note |
|---|---|---|---|
| amvc | core 0.9.0 (`5a1bb66`) | Dependabot | moved by hand 2026-12-25 UTC, with a changelog line (`ffb2c68`) |
| tbdm | core 0.8.0 (`1db31e0`) | Dependabot | moved by hand 2026-12-13 for the reopen line in its self-check (tbdm D-117) |

## UNVERIFIED claims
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
- Whether Core uses apkdelta's release patches (`<asset>.from-<sha>.apkpatch`), before the range delta and the whole file (asked 2026-12-28T09:41Z). amvc 0.0.11 run 55 to 57: Core's delta fetches 9.86 of 9.86 MB, because `libamvc.so` and `classes.dex` change in every build; the patch is 0.45 MB. Needs an xz decoder: `org.tukaani:xz` 1.13 (0BSD, 169 kB jar before shrinking), or patches in deflate, about 38% larger.
- Whether to add Beta (`vX.Y.Z-beta.N`) once an app has outside testers.
- Whether tbdm's Settings → Updates screen becomes `UpdateCard` plus `UpdateScheduleSetting` in its Settings, with About holding the rest (decide when tbdm migrates).
