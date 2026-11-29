#!/usr/bin/env python3
"""What the API does, read from its story test classes without compiling or running them (the
testing skill): each class with @Story(value = "Módulo › Funcionalidad", issue = N) (or issue =
{N, M}) is a feature
and the @DisplayName of each of its tests is a scenario. The same tree as `pnpm features` in
srtomy-ui.

    python3 scripts/features.py         the tree module → feature → scenarios, for the terminal
    python3 scripts/features.py --md    the same tree in Markdown
"""

import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
TESTS = ROOT / "src" / "test" / "java"

SEPARATOR = " › "
LITERAL = r'"(?:\\.|[^"\\])*"'
# A string written as one literal or as several joined with +, as google-java-format splits it.
STRING = rf"((?:{LITERAL}\s*\+?\s*)+)"
# One issue number, or several between braces.
ISSUES = r"(\d+|\{[\d\s,]*\})"
STORY = re.compile(
    rf"@Story\(\s*(?:value\s*=\s*)?{STRING},\s*issue\s*=\s*{ISSUES}\s*\)"
    rf"|@Story\(\s*issue\s*=\s*{ISSUES}\s*,\s*value\s*=\s*{STRING}\)"
)
DISPLAY_NAME = re.compile(rf"@DisplayName\(\s*{STRING}\)")


def text_of(literals):
    """The value of one or more Java string literals joined with +."""
    parts = re.findall(LITERAL, literals)
    return "".join(part[1:-1].replace('\\"', '"').replace("\\\\", "\\") for part in parts)


def stories(source):
    """The (title, issues, scenarios) of a test class, or None if it is not a story."""
    found = STORY.search(source)
    if not found:
        return None
    title, issue = (
        (found.group(1), found.group(2)) if found.group(1) else (found.group(4), found.group(3))
    )
    scenarios = [text_of(m.group(1)) for m in DISPLAY_NAME.finditer(source, found.end())]
    return text_of(title), [int(n) for n in re.findall(r"\d+", issue)], scenarios


def catalog(sources):
    """The features, sorted by module and feature, from the source of each test class."""
    features = {}
    for source in sources:
        story = stories(source)
        if story is None:
            continue
        title, issues, scenarios = story
        module, _, feature = title.partition(SEPARATOR)
        entry = features.setdefault(
            (module, feature),
            {"module": module, "feature": feature, "issues": [], "scenarios": []},
        )
        entry["issues"].extend(n for n in issues if n not in entry["issues"])
        entry["scenarios"].extend(s for s in scenarios if s not in entry["scenarios"])
    return [features[key] for key in sorted(features, key=lambda k: (k[0].casefold(), k[1].casefold()))]


def render(features, markdown):
    """The catalog as a tree for the terminal, or as Markdown."""
    lines = []
    current = None
    for f in features:
        if f["module"] != current:
            current = f["module"]
            if lines and lines[-1] != "":
                lines.append("")
            lines.append(f"## {current}" if markdown else current)
            if markdown:
                lines.append("")
        issues = ", ".join(f"#{n}" for n in sorted(f["issues"]))
        lines.append(f"### {f['feature']} ({issues})" if markdown else f"  {f['feature']} ({issues})")
        if markdown:
            lines.append("")
        lines.extend(f"- {s}" if markdown else f"    - {s}" for s in f["scenarios"])
        if markdown:
            lines.append("")
    return "\n".join(lines).rstrip() + "\n"


def main(args):
    sources = (path.read_text(encoding="utf-8") for path in sorted(TESTS.rglob("*.java")))
    sys.stdout.write(render(catalog(sources), "--md" in args))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
