#!/usr/bin/env bash
# Shared check of a pull request description against .github/pull_request_template.md, sourced by:
#   - .claude/hooks/validate-pr-body.sh (Claude Code hook, blocks `gh pr create` and `gh pr edit`)
#   - .github/workflows/pr-body.yml (CI, for every pull request, however it was opened)
# The rule is the template's: the two sections, a ticket line, and the placeholders replaced.

# validate_pr_body <body text>
# Prints each problem to stderr and returns 1 if there is any; returns 0 otherwise.
validate_pr_body() {
  local body="$1" failed=0

  if ! grep -qE '^## What & why[[:space:]]*$' <<< "$body"; then
    echo "PR description: missing the section '## What & why' of .github/pull_request_template.md." >&2
    failed=1
  fi
  if ! grep -qE '^## How to verify[[:space:]]*$' <<< "$body"; then
    echo "PR description: missing the section '## How to verify' of .github/pull_request_template.md." >&2
    failed=1
  fi
  if ! grep -qE '(Part of|Closes) [A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+#[0-9]+' <<< "$body"; then
    echo "PR description: missing the ticket line, 'Part of owner/repo#<n>' or 'Closes owner/repo#<n>'." >&2
    failed=1
  fi
  if grep -qE '<!-- (What does this PR change|Steps to verify this works)' <<< "$body"; then
    echo "PR description: the template's placeholder comments are still there; replace them." >&2
    failed=1
  fi
  return "$failed"
}
