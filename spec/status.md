# Status

Spec version 0.1.0 · Revision date 2026-12-06. core 0.1.0 is built: updater with channels, About with Developer options, licences, update banner. JVM unit tests (rate limiter, delta planner, release ordering and channels, saved state, tap gesture, formatting, config) and lint run in CI with the sample app's release build. First user: amvc 0.0.9. tbdm migrates later.

## UNVERIFIED claims
- GitHub's answers of 304 to `If-None-Match` don't count against the unauthenticated rate limit.
- `HttpURLConnection` with redirects followed by hand reaches the release CDN with Range intact on the tablet (Android 10) through its SOCKS/VPN setup. Test: amvc 0.0.9 in-app update.
- The delta, digest check, install and "updated" notification work end to end from the library (they did in tbdm 0.4.x). Test: amvc 0.0.9 → next build on the tablet.
- A composite build with equal AGP and Kotlin versions in app and library builds cleanly in the app's CI. Test: amvc 0.0.9 CI.
- AboutLibraries' list survives R8 and resource shrinking in the app (it does in the sample: `raw/aboutlibraries` kept under an obfuscated path).
- Whether `pm uninstall -k` (keeps app data) followed by a reinstall also clears the EPERM above, so settings survive without a backup. Test: next time an update adds INTERNET, or reproduce with a build that drops and re-adds it.

## Open questions
- Whether to add Beta (`vX.Y.Z-beta.N`) once an app has outside testers.
- Whether tbdm's Settings → Updates screen becomes `UpdateCard` plus `UpdateScheduleSetting` in its Settings, with About holding the rest (decide when tbdm migrates).
