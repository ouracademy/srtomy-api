#!/usr/bin/env bash
# Tests of validate-pr-body.sh. Run: bash .githooks/lib/validate-pr-body_test.sh
set -uo pipefail
source "$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/validate-pr-body.sh"

failures=0
expect() { # expect <pass|fail> <name> <body>
  local want="$1" name="$2" body="$3" got=pass
  validate_pr_body "$body" 2>/dev/null || got=fail
  if [[ "$got" != "$want" ]]; then
    echo "FAIL: $name (wanted $want, got $got)"
    failures=1
  fi
}

good=$'## What & why\n\nAdds X. Part of ouracademy/srtomy-studio#44.\n\n## How to verify\n\n`./mvnw verify`\n'
expect pass "a complete description" "$good"
expect pass "Closes also names the ticket" "${good/Part of/Closes}"
expect fail "no How to verify" $'## What & why\n\nPart of o/r#1\n'
expect fail "no What & why" $'## How to verify\n\nPart of o/r#1\n'
expect fail "no ticket line" $'## What & why\n\nAdds X.\n\n## How to verify\n\nran it\n'
expect fail "a bare #n is not a ticket line" $'## What & why\n\nPart of #44\n\n## How to verify\n\nran it\n'
expect fail "placeholder comment left" "${good}"$'\n<!-- What does this PR change, and why? -->\n'
expect fail "empty body" ""

exit "$failures"
