#!/usr/bin/env bash
# Lints the migrations a change ADDS, never the existing ones (an applied migration must not change).
# Used by CI, by the end-of-turn hook and by pre-commit (ouracademy/srtomy-studio#170).
#
#   tools/migration-lint/run.sh [--if-installed]
#
# New migrations = files added against $MIGRATION_LINT_BASE (default origin/main), plus staged and
# untracked ones. --if-installed makes it a no-op when `npm ci` has not been run (hooks use it; CI does
# not, so CI cannot skip the lint). Always runs with --no-inline-config: a migration cannot disable a rule.
set -euo pipefail

here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
root="${MIGRATION_LINT_ROOT:-$(git -C "$here" rev-parse --show-toplevel)}"
dir="src/main/resources/db/migration"
base="${MIGRATION_LINT_BASE:-origin/main}"

if [[ ! -x "$here/node_modules/.bin/eslint" ]]; then
  if [[ "${1:-}" == "--if-installed" ]]; then exit 0; fi
  echo "migration-lint: run 'npm ci' in tools/migration-lint first" >&2
  exit 1
fi

cd "$root"
added() { git diff --name-only --diff-filter=A "$@" -- "$dir"; }
files="$(
  {
    if git rev-parse --verify -q "$base" >/dev/null; then added "$base"...HEAD; fi
    added --cached
    git ls-files --others --exclude-standard -- "$dir"
  } | sort -u | grep -E '\.sql$' || true
)"

if [[ -z "$files" ]]; then
  echo "migration-lint: no new migrations"
  exit 0
fi

# shellcheck disable=SC2086 # the file names have no spaces (Flyway naming is validated)
"$here/node_modules/.bin/eslint" --no-inline-config --config "$here/eslint.config.js" $files
