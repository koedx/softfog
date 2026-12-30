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

An app that keeps one notes file per release (`changelog/X.Y.Z.md`) gives `--dir changelog` in
place of --changelog. dev and stable then write that release's own notes, and check validates every
file; two more modes read the folder:

  release_notes.py version --dir changelog      the newest file's version and date: "0.7.44 2026-12-31"
  release_notes.py join    --dir changelog      all files as one Keep a Changelog text, newest first

The notes end with END_MARKER; whatever the workflow appends after it (licences, install hints)
shows on the release page but not in the app.
"""
import argparse
import datetime
import os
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


# One notes file per release.
FILE_NAME = re.compile(r"^(\d+)\.(\d+)\.(\d+)\.md$")
TITLE = re.compile(r"^# (\d+\.\d+\.\d+) - (\d{4}-\d{2}-\d{2})$")
GROUPS = ["Added", "Changed", "Deprecated", "Removed", "Fixed", "Security"]
MAX_SUMMARY, MAX_HIGHLIGHTS, MAX_HIGHLIGHT, FEW_CHANGES = 100, 3, 140, 3


def number(version):
    return tuple(int(n) for n in version.split("."))


def release_files(folder):
    """[(version, text)], newest first."""
    names = [n[:-3] for n in os.listdir(folder) if FILE_NAME.match(n)]
    out = []
    for v in sorted(names, key=number, reverse=True):
        with open(os.path.join(folder, v + ".md"), encoding="utf-8") as f:
            out.append((v, f.read().replace("\r\n", "\n")))
    return out


def file_problems(version, text):
    """What is wrong with one release's notes file, as sentences."""
    lines, bad = text.rstrip("\n").split("\n"), []
    m = TITLE.match(lines[0])
    if not m:
        bad.append(f"line 1 must read `# {version} - YYYY-MM-DD`")
    else:
        if m.group(1) != version:
            bad.append(f"line 1 says {m.group(1)}, the file name says {version}")
        try:
            datetime.date.fromisoformat(m.group(2))
        except ValueError:
            bad.append(f"{m.group(2)} is not a date")
    body = "\n".join(lines[1:]).strip().split("\n")
    summary = body[0]
    if not summary or summary.startswith(("#", "- ")) or (len(body) > 1 and body[1].strip()):
        bad.append("line 3 must be the summary: one line, then an empty line")
    elif len(summary) > MAX_SUMMARY:
        bad.append(f"the summary has {len(summary)} characters, at most {MAX_SUMMARY}")
    found, group = {}, None
    for line in body[1:]:
        if line.startswith("#"):
            group = line[4:].strip() if line.startswith("### ") else line
            if group != "Highlights" and group not in GROUPS:
                bad.append(f"unknown heading `{line}`: use ### Highlights, " + ", ".join(GROUPS))
            elif group in found:
                bad.append(f"two `### {group}` headings")
            elif group == "Highlights" and found:
                bad.append("Highlights must come first")
            found.setdefault(group, [])
        elif re.match(r"^[-*+]\s+", line):
            if group is None:
                bad.append(f"a change outside any heading: {line[:60]}")
            else:
                found[group].append(re.sub(r"^[-*+]\s+", "", line).strip())
        elif line.startswith(" ") and group and found[group]:
            found[group][-1] += " " + line.strip()
        elif line.strip():
            bad.append(f"text outside a list: {line[:60]}")
    lights = found.pop("Highlights", None)
    changes = sum(len(v) for v in found.values())
    if not changes:
        bad.append("no changes listed under Added, Changed, …")
    if lights is None and changes > FEW_CHANGES:
        bad.append(f"{changes} changes need a `### Highlights` list of 1 to {MAX_HIGHLIGHTS}")
    if lights is not None and not 1 <= len(lights) <= MAX_HIGHLIGHTS:
        bad.append(f"{len(lights)} highlights, use 1 to {MAX_HIGHLIGHTS}")
    bad += [f"a highlight has {len(h)} characters, at most {MAX_HIGHLIGHT}: {h[:60]}…" for h in lights or [] if len(h) > MAX_HIGHLIGHT]
    return bad


def folder_problems(folder, version=None):
    files = release_files(folder)
    bad = [f"{n}: not named X.Y.Z.md" for n in sorted(os.listdir(folder)) if n.endswith(".md") and not FILE_NAME.match(n)]
    bad += [f"{v}.md: {p}" for v, text in files for p in file_problems(v, text)]
    if version and version not in [v for v, _ in files]:
        bad.append(f"no notes for {version}: add {version}.md")
    return bad


def join(folder):
    out = ["# Changelog"]
    for version, text in release_files(folder):
        title, _, body = text.partition("\n")
        date = title.rpartition(" - ")[2]
        out.append(f"## [{version}] - {date}\n\n{body.strip()}")
    return "\n\n".join(out) + "\n"


def folder_notes(folder, version, commits=None):
    """A release's notes: its highlights (else its summary) first, for the update card, then its changes."""
    body = dict(release_files(folder))[version].partition("\n")[2].strip()
    summary, _, rest = body.partition("\n")
    lights = highlights(rest)
    rest = "".join(part for part in re.split(r"(?m)^(?=### )", rest) if not part.startswith("### Highlights"))
    out = "## Highlights\n" + (lights or f"- {summary}") + "\n\n" + rest.strip()
    if commits is not None:
        out += "\n\n" + dev_notes("", version, commits)
        return out
    return out.strip() + "\n\n" + END_MARKER + "\n"


def folder_main(a):
    if a.mode == "version":
        files = release_files(a.dir)
        m = TITLE.match(files[0][1].split("\n")[0]) if files else None
        if not m:
            print(f"::error::{a.dir} has no usable newest notes file", file=sys.stderr)
            return 1
        print(files[0][0], m.group(2))
        return 0
    if a.mode == "join":
        sys.stdout.write(join(a.dir))
        return 0
    problems = folder_problems(a.dir, a.version)
    for p in problems:
        print(f"::error::{a.dir}/{p}", file=sys.stderr)
    if problems:
        return 1
    if a.mode == "check":
        print(f"{len(release_files(a.dir))} notes files OK")
    elif a.mode == "dev":
        sys.stdout.write(folder_notes(a.dir, a.version, sys.stdin.read().split("\n")))
    else:
        sys.stdout.write(folder_notes(a.dir, a.version))
    return 0


def main(argv=None):
    p = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    p.add_argument("mode", choices=["dev", "stable", "check", "version", "join"])
    p.add_argument("--changelog")
    p.add_argument("--dir")
    p.add_argument("--version")
    a = p.parse_args(argv)
    if bool(a.changelog) == bool(a.dir):
        p.error("give --changelog or --dir")
    if a.changelog and a.mode in ("version", "join"):
        p.error(f"{a.mode} reads --dir")
    if not a.version and (a.changelog or a.mode in ("dev", "stable")):
        p.error("--version is missing")
    if a.dir:
        return folder_main(a)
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
