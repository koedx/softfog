---
supersedes: []
---
# One notes file per release, and a changelog screen that says where you are
What: core 0.11.0.
- An app may keep `changelog/X.Y.Z.md`, one file per release, instead of `CHANGELOG.md` (`04-changelog.md`). `tools/release_notes.py --dir` checks, joins and writes notes from them, and the newest file is the app's version and date.
- A section's first paragraph is its summary (`ChangelogEntry.summary`).
- The Full changelog screen shows one row per release, opened in place, with a breadcrumb, a position readout with a gauge, and an outline sheet with a jump box.
- New package `app.softfog.core.position` (`05-position.md`).
Public API, additive: `ChangelogEntry.summary`, `summaryLine`, `changes`, `hasNotes`, `blocks`; `ChangelogOutline`; the position package. Apps change nothing beyond the submodule pointer; moving to notes files is each app's choice. New test-only dependency `androidx.compose.ui:ui-test-junit4`.
Why: User (2026-12-30, tbdm thread): the entry shown for tbdm 0.7.41 was a wall of text. tbdm's Unreleased had held every change since 0.5.0, 206 from 63 releases, because only a stable release closes it; every dev build showed all of it, and the 6000-character cap on notes cut off each build's own changes. The user also finds a long view without a sign of the scroll position irritating, and wants an `i/N %` readout to return to a place. Design approved 2026-12-30 on a decision card.
Rejected: counting text lines in the readout (changes with font size, rotation and open releases). A side drawer for the outline (the left edge belongs to apps' own drawers and Android's back gesture). An accordion that closes one release when another opens (stops comparing). One file per change, as towncrier has (needs a commit that joins them at each release, and every merge here is a release).
