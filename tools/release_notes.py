#!/usr/bin/env python3
"""Release notes for SoftFog apps' GitHub releases (softfog spec 04-changelog.md).

The app's CHANGELOG.md follows Keep a Changelog: `## [Unreleased]`, then `## [X.Y.Z] - YYYY-MM-DD`
sections, newest first, each starting with an optional `### Highlights` list.

  release_notes.py dev    --changelog CHANGELOG.md --version 0.0.10 < commits
      Notes for a dev pre-release: the highlights of Unreleased (else of the version's own
      section), then this build's commits. stdin holds one "<sha> <subject>" line per commit,
      newest first (empty when unknown).
  release_notes.py stable --changelog CHANGELOG.md --version 0.0.10
      Notes for a stable release: the version's section. Fails when it is missing or has no
      highlights.
  release_notes.py check  --changelog CHANGELOG.md --version 0.0.10
      Only the stable check, for a tag before anything is published.

The notes end with END_MARKER; whatever the workflow appends after it (licences, install hints)
shows on the release page but not in the app.
"""
import argparse
import re
import sys

END_MARKER = "<!-- softfog-notes-end -->"
SECTION = re.compile(r"^##\s+\[?([^\]\s]+(?:\s[^\]\s-]+)*)\]?(?:\s+[-–—]\s+(\d{4}-\d{2}-\d{2}))?\s*$")
HIGHLIGHTS = re.compile(r"^(#{1,6})\s+highlights\s*#*\s*$", re.IGNORECASE)
HEADING = re.compile(r"^(#{1,6})\s+")
LINK_DEF = re.compile(r"^\s{0,3}\[[^\]]+\]:\s*\S+")


def sections(text):
    """{name: body} for every `## ` section, in file order."""
    out, name, body = {}, None, []
    for line in text.replace("\r\n", "\n").split("\n"):
        if line.startswith("## "):
            if name is not None:
                out[name] = "\n".join(body).strip()
            m = SECTION.match(line)
            name, body = (m.group(1) if m else line[3:].strip()), []
        elif name is not None and not LINK_DEF.match(line):
            body.append(line)
    if name is not None:
        out[name] = "\n".join(body).strip()
    return out


def highlights(body):
    """The Highlights block of a section, its heading included, or ''."""
    lines = body.split("\n")
    for i, line in enumerate(lines):
        m = HIGHLIGHTS.match(line.strip())
        if not m:
            continue
        level, end = len(m.group(1)), i + 1
        while end < len(lines):
            h = HEADING.match(lines[end])
            if h and len(h.group(1)) <= level:
                break
            end += 1
        block = "\n".join(lines[i + 1:end]).strip()
        return block
    return ""


def section_for(changelog, version):
    secs = sections(changelog)
    return secs.get(version)


def dev_notes(changelog, version, commits):
    secs = sections(changelog)
    hl = highlights(secs.get("Unreleased", "")) or highlights(secs.get(version, ""))
    out = []
    if hl:
        out += ["## Highlights", hl, ""]
    items = []
    for line in commits:
        line = line.strip()
        if not line:
            continue
        sha, _, subject = line.partition(" ")
        subject = re.sub(r"\s*\[(skip ci|ci skip|no ci)\]", "", subject).strip()
        if subject.startswith("Merge ") or not subject:
            continue
        items.append(f"- {subject} (`{sha[:7]}`)")
    out += ["## Changes in this build"] + (items or ["- No commit list for this build."])
    return "\n".join(out).strip() + "\n\n" + END_MARKER + "\n"


def stable_problem(changelog, version):
    body = section_for(changelog, version)
    if body is None:
        return f"CHANGELOG.md has no section for {version}: add `## [{version}] - YYYY-MM-DD` (move Unreleased into it)."
    if not highlights(body):
        return f"CHANGELOG.md's {version} section has no `### Highlights` list."
    return None


def stable_notes(changelog, version):
    return section_for(changelog, version).strip() + "\n\n" + END_MARKER + "\n"


def main(argv=None):
    p = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    p.add_argument("mode", choices=["dev", "stable", "check"])
    p.add_argument("--changelog", required=True)
    p.add_argument("--version", required=True)
    a = p.parse_args(argv)
    try:
        with open(a.changelog, encoding="utf-8") as f:
            text = f.read()
    except FileNotFoundError:
        text = ""
    if a.mode == "dev":
        sys.stdout.write(dev_notes(text, a.version, sys.stdin.read().split("\n")))
        return 0
    problem = stable_problem(text, a.version)
    if problem:
        print(f"::error::{problem}", file=sys.stderr)
        return 1
    if a.mode == "stable":
        sys.stdout.write(stable_notes(text, a.version))
    return 0


if __name__ == "__main__":
    sys.exit(main())
