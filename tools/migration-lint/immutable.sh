#!/usr/bin/env bash
# Fails if a migration that already exists in the base branch was modified, deleted or renamed: Flyway
# has applied it, and a change is a new migration. Used by pre-commit and by CI. It reads the index, so
# it sees what is about to be committed; a migration added on this branch can still be edited.
set -euo pipefail

root="${MIGRATION_LINT_ROOT:-$(git rev-parse --show-toplevel)}"
base="${MIGRATION_LINT_BASE:-origin/main}"
cd "$root"

if ! point="$(git merge-base "$base" HEAD 2>/dev/null)"; then
  echo "immutable-migrations: no common commit with $base, nothing to compare" >&2
  [[ "${CI:-}" == "true" ]] && exit 1
  exit 0
fi
changed="$(git diff --cached --no-renames --diff-filter=MDT --name-only "$point" -- src/main/resources/db/migration)"
if [[ -n "$changed" ]]; then
  echo "These migrations already exist in $base and cannot be modified, deleted or renamed:" >&2
  echo "$changed" >&2
  echo "Add a new migration instead." >&2
  exit 1
fi
