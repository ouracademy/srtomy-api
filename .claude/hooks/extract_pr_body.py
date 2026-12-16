#!/usr/bin/env python3
"""Reads a Claude Code PreToolUse hook payload from stdin and, if the Bash command runs
`gh pr create` or `gh pr edit`, prints the description it sets: the --body/-b text (also the
`$(cat <<'EOF' ... EOF)` form) or the content of the --body-file/-F file. Prints nothing when
there is no such command or when the body cannot be read from the command line (the CI check is
the net for those). Exit code 3 means "a pr create with no body at all".
"""
import json
import re
import shlex
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from extract_commit_subjects import split_on_control_operators  # noqa: E402

HEREDOC = re.compile(r"^\$\(\s*cat\s+<<-?\s*['\"]?(\w+)['\"]?\n(.*)\n\s*\1\s*\)$", re.DOTALL)


def body_of(tokens: list[str]) -> str | None:
    """The body this gh command sets, or None if it sets none or it cannot be read."""
    i = 0
    while i < len(tokens):
        token, value = tokens[i], None
        if token in ("--body", "-b", "--body-file", "-F") and i + 1 < len(tokens):
            value, i = tokens[i + 1], i + 1
        elif token.startswith(("--body=", "--body-file=")):
            token, value = token.split("=", 1)
        if value is not None:
            if token in ("--body", "-b"):
                match = HEREDOC.match(value)
                if match:
                    return match.group(2)
                return None if "$(" in value or "`" in value else value
            path = Path(value)
            return path.read_text() if value != "-" and path.is_file() else None
        i += 1
    return None


def main() -> int:
    try:
        command = json.load(sys.stdin).get("tool_input", {}).get("command", "")
        subcommands = split_on_control_operators(command)
    except (ValueError, json.JSONDecodeError):
        return 0
    for tokens in subcommands:
        if tokens[:3] not in (["gh", "pr", "create"], ["gh", "pr", "edit"]):
            continue
        body = body_of(tokens)
        if body is not None:
            sys.stdout.write(body)
        elif tokens[2] == "create" and not any(
            t in ("--body", "-b", "--body-file", "-F", "--fill", "-f", "--web", "-w") or t.startswith(("--body=", "--body-file="))
            for t in tokens
        ):
            return 3
    return 0


if __name__ == "__main__":
    sys.exit(main())
