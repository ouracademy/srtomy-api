#!/usr/bin/env python3
"""What the API does, read from its story test classes without compiling or running them (the
testing skill): each class with @Story(value = "Módulo › Funcionalidad", issue = N) (or issue =
{N, M}), top-level or @Nested, is a feature and the @DisplayName of each of its tests is a
scenario. The same tree as `pnpm features` in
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


CLASS = re.compile(r"\b(?:class|record|interface|enum)\s+\w+")


def masked(source):
    """The source with its comments, strings and characters blanked out, so that braces and keywords
    inside them are not read as code; the offsets stay the same."""
    blank = lambda m: re.sub(r"[^\n]", " ", m.group(0))
    text_block = r'""".*?(?<!\\)"""'
    char = r"'(?:\\.|[^'\\])'"
    return re.sub(rf"//[^\n]*|/\*.*?\*/|{text_block}|{LITERAL}|{char}", blank, source, flags=re.S)


def classes(code):
    """The (declaration start, body start, body end) of each class of the masked source."""
    found = []
    for declaration in CLASS.finditer(code):
        start = code.index("{", declaration.end())
        depth = 0
        for end in range(start, len(code)):
            depth += {"{": 1, "}": -1}.get(code[end], 0)
            if depth == 0:
                break
        found.append((declaration.start(), start, end))
    return found


def stories(source):
    """The (title, issues, scenarios) of each story of a test class: the class itself or one of its
    @Nested classes with its own @Story. A test belongs to the innermost class around it that has a
    @Story; the @DisplayName of a class is not a scenario."""
    code = masked(source)
    spans = classes(code)
    story_of = {}
    for found in STORY.finditer(source):
        title, issue = (
            (found.group(1), found.group(2)) if found.group(1) else (found.group(4), found.group(3))
        )
        annotated = next((span for span in spans if span[0] >= found.end()), None)
        if annotated is not None:
            story_of[annotated] = (text_of(title), [int(n) for n in re.findall(r"\d+", issue)], [])
    for found in DISPLAY_NAME.finditer(source):
        body = code.find("{", found.end())
        if any(found.end() <= span[0] < body for span in spans):
            continue  # the name of a class, not of a test
        around = [span for span in spans if span[1] < found.start() < span[2] and span in story_of]
        if around:
            story_of[max(around, key=lambda span: span[1])][2].append(text_of(found.group(1)))
    return [story_of[span] for span in sorted(story_of)]


def catalog(sources):
    """The features, sorted by module and feature, from the source of each test class."""
    features = {}
    for source in sources:
        for title, issues, scenarios in stories(source):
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
