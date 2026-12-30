---
supersedes: []
---
# An update is a patch or the whole APK; the changed files are no longer picked out
What: The range delta is gone (`DeltaPlanner`, `ByteSource`, the zip directory read over the network). Order: the release's patch from the installed build, else the whole APK in one resumable download. A patch is taken when it saves at least 1 MB (`MIN_PATCH_SAVING`, apkdelta's rule since its 0.13), instead of fetching at most 90%; `MAX_PATCH_PERCENT` is gone. The size on the update card needs no request any more. This replaces the "changed files" step and the limit of `20261228T1129Z-update-patches`, and the planner carried over from tbdm. Public API otherwise unchanged; apps change nothing beyond the submodule pointer. core 0.11.0.
Why: The user asked whether picking out changed files on the fly earns its complexity, for apd and Core alike (approved with "lgtm", 2026-12-30 UTC). Over the 17 updates between all kept builds of amvc, tbdm and InExact it saved 0 to 3% in 14, and in the other three the patch was a sixth of its size or less; every newer build carried patches (koedx/apkdelta docs/status.md). An installed build without a fitting patch now downloads the whole APK, 5 to 10 MB.
apd: the same change in apd 0.14.0. The patch format is untouched.
