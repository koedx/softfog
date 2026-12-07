# Changelogs and release notes

Every SoftFog app has a changelog with an executive summary on top and the full list below; the updater shows the notes of an available update, and About keeps the installed build's own copy (D-006).

## The app's `CHANGELOG.md`
- Keep a Changelog layout (keepachangelog.com 1.1.0): `## [Unreleased]` on top, then `## [X.Y.Z] - YYYY-MM-DD` per stable version, newest first. Link definitions at the end are allowed and ignored.
- Each section starts with `### Highlights`: one to three bullets (or one short paragraph) a user would care about. Then the usual groups: Added, Changed, Deprecated, Removed, Fixed, Security.
- Changes land in Unreleased with the commit that makes them. The release commit renames Unreleased to the version with its date (and adds an empty Unreleased); that commit's dev build is tested and its tag promotes it, so the stable APK bundles its own section.
- Markdown subset: headings, bullets (nested by two spaces), paragraphs, `**bold**`, `` `code` ``, `[text](https://…)` and bare https links. Anything else shows as plain text. Only http(s) links open.

## Release notes (the GitHub release body)
Written by CI with `tools/release_notes.py`, which apps run from their `softfog/` submodule:
- **Dev pre-release:** `## Highlights` from Unreleased (else from the version's own section), then `## Changes in this build`: the subjects of the commits since the previous dev build, each with its short hash. `[skip ci]` marks and merge commits are dropped.
- **Stable release:** the version's section as written. A `v*` tag whose version has no section, or a section without highlights, is refused before anything is published.
- The notes end with `<!-- softfog-notes-end -->`. The workflow may add a footer after it (licences, install hints); GitHub shows it, the app doesn't.

## In the updater (`02-updates.md`)
- The release list the updater already fetches carries each release's body, so notes cost no extra request. Notes are cut at the end marker and capped at 6000 characters (at a line end, with "…").
- Saved state keeps notes only for releases newer than the installed build; the rest are dropped at each check.
- Update card: "New: 0.0.10 · build 40 · commit abc1234 · full APK 9.4 MiB · this update ≈ 1.3 MiB (86% less)" (delta wording: `02-updates.md`), an ⓘ button (What's new), and up to three highlights of the offered release; more are counted ("…and 2 more").
- **What's new sheet:** a modal bottom sheet (swipe down or tap outside to close). The offered release's highlights, then every release between the installed build and the offered one in the chosen channel, newest first, with its label, commit and notes; "No notes for this release." when one has none. Then **Release page on GitHub** and **Update to …** (hidden while a check or install runs).

## On About (`03-about-licences.md`)
- The changelog is bundled into the APK as an asset (`SoftFogConfig.changelogAsset`), so it matches the installed build and works offline. Without the asset, nothing below is shown.
- **What's new in 0.0.10:** a card, collapsed by default, showing the first highlight; expanded, the installed version's highlights and full section. A dev build whose version has no section yet shows Unreleased, marked "(unreleased)".
- **Full changelog:** opens over About (Back returns): every section newest first, the installed version marked; an empty Unreleased is left out.
