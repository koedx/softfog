# Changelogs and release notes

Every SoftFog app has a changelog with an executive summary on top and the full list below; the updater shows the notes of an available update, and About keeps the installed build's own copy (D-006).

## One notes file per release
The recommended form, for an app whose dev builds are releases to its users (tbdm).
- `changelog/X.Y.Z.md`, written with the change that makes the version:
  ```
  # 0.7.44 - 2026-12-31

  The release in one line, at most 100 characters

  ### Highlights
  - One to three, at most 140 characters each; needed from four changes on

  ### Added
  - The full notes, under Added, Changed, Deprecated, Removed, Fixed or Security
  ```
- The newest file (by version number) is the app's version and revision date, so the two can't disagree with the notes. Two changes that took the same version clash as one file.
- A stable release has its own file whose summary and highlights cover the dev releases since the last stable one; those stay listed below it.
- `tools/release_notes.py` reads the folder with `--dir changelog`: `check` (CI, every file), `version`, `join` (the text below, which the app bundles) and `dev` / `stable`.

## A single `CHANGELOG.md`
- Keep a Changelog layout (keepachangelog.com 1.1.0): `## [Unreleased]` on top, then `## [X.Y.Z] - YYYY-MM-DD` per stable version, newest first. Link definitions at the end are allowed and ignored.
- A paragraph right under the version's heading is its summary, the release in one line. Without one, the first highlight stands in, else the first change.
- Then `### Highlights`: one to three bullets (or one short paragraph) a user would care about. Then the usual groups: Added, Changed, Deprecated, Removed, Fixed, Security.
- Changes land in Unreleased with the commit that makes them. The release commit renames Unreleased to the version with its date (and adds an empty Unreleased); that commit's dev build is tested and its tag promotes it, so the stable APK bundles its own section.
- Markdown subset: headings, bullets (nested by two spaces), paragraphs, `**bold**`, `` `code` ``, `[text](https://…)` and bare https links. Anything else shows as plain text. Only http(s) links open.

## Release notes (the GitHub release body)
Written by CI with `tools/release_notes.py`, which apps run from their `softfog/` submodule:
- **Dev pre-release:** `## Highlights` from Unreleased (else from the version's own section), then `## Changes in this build`: the subjects of the commits since the previous dev build, each with its short hash. `[skip ci]` marks and merge commits are dropped.
- **From notes files:** `## Highlights` holds that release's highlights, else its summary, so a build's notes say only what that version brought; then its groups; then, for a dev pre-release, the commits.
- **Stable release:** the version's section as written. A `v*` tag whose version has no section, or a section without highlights, is refused before anything is published.
- The notes end with `<!-- softfog-notes-end -->`. The workflow may add a footer after it (licences, install hints); GitHub shows it, the app doesn't.

## In the updater (`02-updates.md`)
- The release list the updater already fetches carries each release's body, so notes cost no extra request. Notes are cut at the end marker and capped at 6000 characters (at a line end, with "…").
- Saved state keeps notes only for releases newer than the installed build; the rest are dropped at each check.
- Update card: "New: 0.0.10 · build 40 · commit abc1234 · full APK 9.4 MiB · this update ≈ 1.3 MiB (86% less)" (delta wording: `02-updates.md`), an ⓘ button (What's new), and up to three highlights of the offered release; more are counted ("…and 2 more").
- **What's new sheet:** a modal bottom sheet (swipe down or tap outside to close). The offered release's highlights, then every release between the installed build and the offered one in the chosen channel, newest first, with its label, commit and notes; "No notes for this release." when one has none. Then **Update to …** (hidden while a check or install runs).

## On About (`03-about-licences.md`)
- The changelog is bundled into the APK as an asset (`SoftFogConfig.changelogAsset`), so it matches the installed build and works offline. Without the asset, nothing below is shown.
- **What's new in 0.0.10:** a card, collapsed by default, showing the first highlight; expanded, the installed version's highlights and full section. A dev build whose version has no section yet shows Unreleased, marked "(unreleased)".
- **Full changelog:** opens over About (Back returns); an empty Unreleased is left out.
  - One row per release, newest first: version, date, "installed", summary, number of changes when more than one. Releases that share major.minor are a series with a header, "0.7 · since 12 Dec · 39 releases"; a series of one has none.
  - A tap shows the full notes in place, and another hides them. Any number can be open; ⋮ has Expand all and Collapse all. Headers stick, so a release can be closed from anywhere in its notes, and closing it stays at that release. A release whose summary is all there is has no arrow.
  - The app bar holds the breadcrumb "0.7 (since 12 Dec) › 0.7.41 (30 Dec)" for the release at the top, and the position readout with its gauge (`05-position.md`), counting releases.
  - Tapping either opens the outline sheet: the jump box, the installed release, "Back to where you were" after a jump, and the series, unfolded at the release being read.
  - The place and the open releases are kept while the app runs; after an update it opens at the top.
  - Dates are the release's own, short and in the reader's language, with the year when it isn't this year.
