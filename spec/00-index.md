# softfog — spec index

Spec version: 0.12.0 · Revision date: 2026-12-31

The library's own version is `SoftFogCore.VERSION` (semantic) with `SoftFogCore.REVISION_DATE`; the line above is the spec's version. Each topic file states the **current design only** and is edited in place. History lives in `decisions/` and the closed log `decisions.md`. Anything not yet confirmed is marked UNVERIFIED where stated and listed in `status.md`.

| File | Topic |
|---|---|
| `01-config.md` | Module layout, how apps include the library, `SoftFogConfig`, the busy hook |
| `02-updates.md` | The updater: channels, finding a release, ordering, limits, install, notifications |
| `03-about-licences.md` | About screen, hidden Developer options, licences screen, update banner |
| `04-changelog.md` | The app's release notes files or CHANGELOG.md, release notes, What's new sheet, the changelog screen |
| `05-position.md` | Where a long list is scrolled to: readout, gauge and jump box |
| `decisions/` | Decisions, one file each, never edited afterwards |
| `decisions.md` | Closed log, D-001 to D-015 |
| `status.md` | UNVERIFIED claims and open questions |

Release conventions shared with apkdelta (tag formats, digests, promotion, version bumps): koedx/apkdelta `docs/design.md`, Release conventions.

## Versions
- core 0.12.0 (2026-12-31): `VersionLabel`, the version line that opens About.
- core 0.11.1 (2026-12-31): a Shizuku helper that doesn't answer falls back to Android's installer instead of reading as a cancel.
- core 0.11.0 (2026-12-30): one notes file per release, the changelog screen as summaries with a position readout, breadcrumb and outline.
- core 0.10.0 (2026-12-28): updates by apkdelta's release patches when there is one from the installed build.
- core 0.9.0 (2026-12-19): optional silent installs through Shizuku (D-014); installers over adb can prepare the app first (D-015).
- core 0.8.0 (2026-12-13): after an in-app update the app tries to reopen itself (install result to an activity, Display over other apps), with a pop-up "updated" notification as the fallback (D-013).
- core 0.7.0 (2026-12-10): `AppVersion.hud` shows the CI run, `v0.5.12 (66) · 2026-12-09` (D-012).
- core 0.6.0 (2026-12-08): continue an update with one tap after granting the install permission; leftover install sessions abandoned at startup (D-011).
- core 0.1.0 (2026-12-06): updater from tbdm 0.4.x with channels, About, licences. First user: amvc 0.0.9.
- core 0.5.0 (2026-12-07): updater waits are bounded and cancellable; `SoftFogConfig.log` (D-009).
- core 0.4.0 (2026-12-07): no repository links on About, optional app licence, "SoftFog Core" in display text (D-008).
- core 0.3.0 (2026-12-07): delta savings shown in shared wording on the update card and notifications (D-007).
- core 0.2.0 (2026-12-07): release notes in the updater (What's new sheet), What's new and full changelog on About, `tools/release_notes.py`. First user: amvc 0.0.10. The library's own `CHANGELOG.md` lists what each version asks of apps.
