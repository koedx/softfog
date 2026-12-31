---
supersedes: []
---
# A Shizuku helper that doesn't answer is not a cancel
What: core 0.11.1.
- Waiting for the Shizuku install service ends in `ShizukuUnreachable`, not in the coroutine timeout's exception. That one is a `CancellationException`, so the updater showed "Update cancelled; nothing was installed." and D-014's fallback to Android's installer never ran.
- The wait is 30 s instead of 15 s, the time after which Shizuku itself gives up on the service.
- `Updater.silentProblem` says why a ready Shizuku wasn't used; the update card shows it while Android's confirmation is awaited.
- The "update ready" notification opens Android's confirmation. It was posted at the commit, before Android had sent that screen, so a tap opened the app instead.
- Every ended update logs its reason.
Public API, additive: `Updater.silentProblem`. Apps change nothing beyond the submodule pointer; one with its own wording for the updater's state (tbdm's session strip) should add the reason. apd is unaffected: downloading and rebuilding the APK don't change.
Why: User (2026-12-31, tbdm thread): updating the Android 14 phone from another device ended in "Update cancelled" though nobody cancelled, with Shizuku running and silent install on.
UNVERIFIED: why the service didn't answer on that phone. Shizuku's service process hands its binder over through the Shizuku app's own provider, so the app being kept from starting in the background is one candidate; a slow start is another.
Rejected: running pm through Shizuku's `newProcess`, which needs no service process (deprecated, planned for removal in Shizuku API 14; to reconsider if the service never starts on that phone).
