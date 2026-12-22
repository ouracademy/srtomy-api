#!/usr/bin/env bash
# Two rules that keep parallel branches from clashing on a migration version (docs/adr/0011):
#   1. No two migrations share a version. Run on the merge of a PR with its base, it catches what
#      each branch could not see alone (two branches that both took the next number).
#   2. A migration this change adds is named by timestamp, V<yyyyMMddHHmmss>__description.sql
#      (tools/migration-lint/new.sh makes one), so two branches almost never pick the same version.
# The migrations already on main keep their sequential names (V1.x.0); only new ones are checked
# against rule 2. Used by pre-commit and by CI; it reads the index, like immutable.sh.
set -euo pipefail

root="${MIGRATION_LINT_ROOT:-$(git rev-parse --show-toplevel)}"
base="${MIGRATION_LINT_BASE:-origin/main}"
dir="src/main/resources/db/migration"
cd "$root"

status=0

duplicated="$(git ls-files -- "$dir" | sed -E 's|.*/||; s/__.*//' | sort | uniq -d)"
if [[ -n "$duplicated" ]]; then
  echo "More than one migration has the same version (Flyway would refuse to start):" >&2
  echo "$duplicated" >&2
  echo "Rename the one this change added with tools/migration-lint/new.sh." >&2
  status=1
fi

if point="$(git merge-base "$base" HEAD 2>/dev/null)"; then
  added="$(git diff --cached --no-renames --diff-filter=A --name-only "$point" -- "$dir")"
  while IFS= read -r file; do
    [[ -n "$file" ]] || continue
    if [[ ! "$(basename "$file")" =~ ^V[0-9]{14}__[a-z0-9_]+\.sql$ ]]; then
      echo "A new migration is named V<yyyyMMddHHmmss>__description.sql, not: $file" >&2
      echo "Use tools/migration-lint/new.sh <description>." >&2
      status=1
    fi
  done <<<"$added"
fi

exit "$status"
