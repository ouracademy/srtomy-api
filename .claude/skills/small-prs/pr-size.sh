#!/usr/bin/env bash
# Counts the lines a reviewer reads in the current branch against a base
# (default origin/main): added + deleted, without lockfiles, generated code and
# copied specs. Only committed changes count. PR_SIZE_LIMIT (default 300) is a
# reference, not a limit: above it the script warns and still exits 0, and the
# PR body says why in a section "## Por qué pasa de 300 líneas" (SKILL.md).
set -euo pipefail

base="${1:-origin/main}"
limit="${PR_SIZE_LIMIT:-300}"

# Files nobody reviews line by line.
ignored='(^|/)(pnpm-lock\.yaml|package-lock\.json|yarn\.lock|uv\.lock)$|(^|/)openapi/[^/]*\.json$|(^|/)generated/|\.snap$|(^|/)mvnw(\.cmd)?$|(^|/)\.mvn/'

merge_base="$(git merge-base "$base" HEAD)"

total=0
report=""
while IFS=$'\t' read -r added deleted path; do
  [[ -z "$path" ]] && continue
  if [[ "$path" =~ $ignored ]]; then
    report+="$(printf '%6s  %s (ignorado)' '-' "$path")"$'\n'
    continue
  fi
  # Binary files show "-": they count as zero lines.
  [[ "$added" = "-" ]] && added=0
  [[ "$deleted" = "-" ]] && deleted=0
  lines=$((added + deleted))
  total=$((total + lines))
  report+="$(printf '%6d  %s' "$lines" "$path")"$'\n'
done < <(git diff --numstat "$merge_base" HEAD)

printf '%s' "$report" | sort -rn
echo "Total: $total líneas cambiadas (referencia $limit) contra $base."

if [[ "$total" -gt "$limit" ]]; then
  echo "Aviso: pasa de $limit líneas. Si es una sola función usable, explica por qué en la" >&2
  echo "sección «## Por qué pasa de 300 líneas» del PR; parte solo en partes que se usen solas" >&2
  echo "(ver .claude/skills/small-prs/SKILL.md)." >&2
fi
