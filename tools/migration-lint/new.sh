#!/usr/bin/env bash
# Creates an empty migration named by the current UTC timestamp:
#   tools/migration-lint/new.sh add_person_nickname
# Why a timestamp and not the next number: docs/adr/0011-timestamp-versions-for-migrations.md.
set -euo pipefail

if [[ $# -ne 1 || ! "$1" =~ ^[a-z0-9_]+$ ]]; then
  echo "usage: new.sh <description in snake_case>" >&2
  exit 1
fi
root="${MIGRATION_LINT_ROOT:-$(git rev-parse --show-toplevel)}"
file="$root/src/main/resources/db/migration/V$(date -u +%Y%m%d%H%M%S)__$1.sql"
: >"$file"
echo "$file"
