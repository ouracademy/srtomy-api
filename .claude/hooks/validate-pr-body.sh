#!/usr/bin/env bash
# PreToolUse hook (matcher: Bash). Blocks `gh pr create` and `gh pr edit` tool calls whose
# description does not follow .github/pull_request_template.md, so Claude fixes it and retries
# instead of opening the PR and finding out in CI. Same rule as the CI job `pr-body`
# (.githooks/lib/validate-pr-body.sh). A body it cannot read from the command line passes here
# and is checked by CI.
set -euo pipefail

cd "${CLAUDE_PROJECT_DIR:-.}"

payload="$(cat)"

status=0
body="$(printf '%s' "$payload" | python3 "$CLAUDE_PROJECT_DIR/.claude/hooks/extract_pr_body.py" 2>/dev/null)" || status=$?

# shellcheck source=../../.githooks/lib/validate-pr-body.sh
source "$CLAUDE_PROJECT_DIR/.githooks/lib/validate-pr-body.sh"

if [ "$status" -eq 3 ]; then
  echo "gh pr create without --body or --body-file: write the description from .github/pull_request_template.md." >&2
  exit 2
fi

if [ -z "$body" ]; then
  exit 0
fi

validate_pr_body "$body" || exit 2
exit 0
