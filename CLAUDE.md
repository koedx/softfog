# softfog — project instructions

Principles and invariants only. Details live in `spec/`: read `spec/00-index.md` first, then
`spec/status.md`.

## Global rules
The user's global workflow is canonical in koedx/dotfiles `docs/workflow/` and applies here. If
Claude's memory of it (`/preferences.md` and the `/rules/*.md` modules) isn't visible in this
session, read that folder before starting. A candidate for a global rule or reference file (a
preference, glossary, wordlist or proper-name entry) goes to koedx/dotfiles as one
`docs/inbox/` fragment (format in its README), not into this repo.

## softfog

- softfog is shared by every SoftFog app (amvc, tbdm, …). Nothing app-specific goes into `core`: an app's needs enter through `SoftFogConfig` or the `BusyHook`.
- A change to the public API (anything an app calls or configures) gets a decision entry and names what each app must change; apps pin softfog by submodule commit, so nothing breaks until they move the pointer.
- The tablet can't build it (no Android/Gradle toolchain there): the library and its sample build in GitHub CI and in the apps' CI.
- No new runtime dependency without asking the user: every app pays for it in APK size on a storage-constrained tablet.
- `gradle/libs.versions.toml` holds the reference AGP and Kotlin versions; apps include softfog as a composite build and must match them (their CI checks).
- The updater never installs anything that doesn't match the SHA-256 GitHub reports, never offers a build older than the installed one, and never downloads or installs without the user starting it.
- Stored times are UTC; times shown to users are in the device's time zone and locale.
- Package `app.softfog.core`, Gradle coordinates `app.softfog:core`. Identifier casing: `SoftFog` in types and display text, `softFog` for camelCase names, `softfog` where lowercase is conventional. The library's product name in display text is "SoftFog Core"; `core` stays lowercase in code and paths.
- Apps show no link to their source repository or GitHub account, and add a licence only where one is required (user preferences, D-008).
- Copyright holder: SoftFog Studios. Licence: MIT.
- apd (koedx/apkdelta) is the command-line counterpart of the updater: a change to how either one downloads or rebuilds an APK says in its decision what the other does about it. Update patches are apkdelta's format; its sample patches are tested here too.
- Release conventions (tags, digests, promotion, version bumps) live in koedx/apkdelta `docs/design.md`; link there, don't copy.
