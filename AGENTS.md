# Agent guide

@README.md
@docs/code-style.md

The README says how to set up and run the API and `docs/code-style.md` how the code is organised and written. This file only adds the working rules that are in none of them.

## Checks

- Never add entries to the exception list of `ArchitectureTests` (`PENDING_MIGRATION_EXCEPTIONS`) to make it pass: fix the code.
- The Claude Code hooks in `.claude/` format on every edit (Spotless) and run the checks when a turn ends. The migration lint (`tools/migration-lint/run.sh`) runs in that end-of-turn hook and in `.githooks/pre-commit`; both do nothing without that folder or its `npm ci`. A new migration is created with `tools/migration-lint/new.sh <description>` (a timestamp version, ADR 0011), never by picking the next number. A migration that is already on `main` is never edited: `tools/migration-lint/immutable.sh` refuses it, in pre-commit and in CI.

## Tests

Before writing, changing or reviewing a test, follow the `testing` skill (`.claude/skills/testing/SKILL.md`), the house testing standard. It complements Matt Pocock's `tdd` skill (the red→green cycle); if they disagree, `testing` wins. The integration and smoke tests need Postgres (`docker compose up -d`); in a Claude Code cloud session `.claude/hooks/session-start.sh` starts it.

## Docs

- Each fact lives in one place. Before you write something in a doc, look for whether another doc or a file already says it; if one does, link to it instead of copying it.
- Do not restate a config file (package.json, pom.xml, tsconfig.json, the CI workflows, the lint rules): name the file. A copy goes stale, and then two places disagree.
- When you change behaviour, update the one doc that describes it, and remove what no longer exists.
- In a review, a repeated or stale fact is a defect, like a bug.
- A diagram comes with a short paragraph next to it that says what it shows, what each box or arrow means and who or what causes each step; for a state diagram, whether the states are stored or computed. The rule is in [srtomy-studio](https://github.com/ouracademy/srtomy-studio/blob/main/docs/agents/evidence.md).
- `scripts/check-docs.py` catches what needs no judgement (a path that does not exist, a package that is not a dependency, a sentence copied word for word); the rest is this rule.

## Pull requests

The description follows `.github/pull_request_template.md` (both sections and the ticket line); the `validate-pr-body` hook of `.claude/` and the CI job `pr-body` check it. Each PR delivers one usable function, end to end, never one technical layer; about 300 lines is a reference a PR may pass if it says why: the `small-prs` skill (`.claude/skills/small-prs/SKILL.md`).

Every PR carries one origin label, added right after it is opened with `gh api -X POST repos/ouracademy/<repo>/issues/<n>/labels -f 'labels[]=origen:claude-code'`: `origen:claude-code` for a PR you open from a Claude Code session, or `origen:fabrica` when the role of the studio you were given says so. What each label means is in [srtomy-studio](https://github.com/ouracademy/srtomy-studio/blob/main/docs/agents/issue-tracker.md#origin-of-a-pr).

## Dependencies

The product owner wants the latest versions at all times. When a dependency problem shows up (a vulnerability, a deprecation, a check failing because of an old library), update it and its parents (Spring Boot, plugins, the Maven wrapper) to the latest version, majors included, and fix what breaks; `./mvnw versions:display-dependency-updates` shows the rest to update while you are at it. A pin or override is the last resort: write it in the technical debt table with when to remove it.

## Pending work and cleanup

Anything left to do or to clean up goes into `docs/tech-debt-and-future-work.md`; what the product owner decided not to do goes into `docs/adr/` with the reason. Ask the product owner before doing any item of that list, especially cleanups; never remove things on your own initiative.

## How we work

The skills come from Matt Pocock's plugin (`mattpocock-skills`, enabled in `.claude/settings.json`); from addy's `agent-skills` only the ones Matt has no counterpart for are installed, in `.claude/skills/`. Pick the flow by the size of the change:

| Change                               | Flow                                                                                                                                 |
| ------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------ |
| Small change                         | Claude's plan mode, then implement.                                                                                                  |
| Bug                                  | `/diagnosing-bugs` (or plan mode if the cause is obvious), with a test that fails without the fix.                                   |
| New feature or a change of behaviour | `/grill-me` → `/to-spec` (the spec goes to a GitHub issue, not to the repo) → plan mode → implement, or `/implement` with the issue. |
| A very large feature                 | As above, and `/to-tickets` to split the spec into issues. Do not use `/implement-spec`.                                             |
| Security or performance              | The matching addy skill: `security-and-hardening`, `performance-optimization`.                                                       |

What the API does is told by its tests (the story test classes, see the `testing` skill), why it is that way by the ADRs (`docs/adr/`), and how it got there by the issues.

**Recommend the flow first.** Every time someone asks for a change, before starting, tell them which flow you recommend and with which commands, and why: for example «this is small, use plan mode» or «this changes behaviour: let's start with `/grill-me` and then `/to-spec`». The command skills (`/grill-me`, `/to-spec`, `/to-tickets`, `/implement`) never run on their own: the person types them. The one exception is the agents of the studio ([srtomy-studio](https://github.com/ouracademy/srtomy-studio), issue 1): they run this whole flow alone, with the studio's own copies of the skills, and they leave what they decide in the issue or the PR.

**Name the loop.** Every time you recommend a flow, and in `/grill-me` and `/to-spec`, also say which loop (an issue labelled `loop` in [srtomy-studio](https://github.com/ouracademy/srtomy-studio); see the Loop entry of its `GLOSSARY.md`) the change serves and recommend one, or say that it is a bug or internal work, which need none. If no loop fits, say so and recommend opening one; do not let a ticket reach `ready-for-agent` without its `Loop:` line.

## Agent skills

### Issue tracker

Issues and specs live in this repo's GitHub Issues, handled with `gh`. See `docs/agents/issue-tracker.md`.

### Triage labels

The five default labels (`needs-triage`, `needs-info`, `ready-for-agent`, `ready-for-human`, `wontfix`). See `docs/agents/triage-labels.md`.

### Domain docs

Single-context: `GLOSSARY.md` at the root and `docs/adr/`. See `docs/agents/domain.md`.

## Rules that are not negotiable

The API holds personal data of church members, including minors. Review checks these rules; a PR that departs from one says so and why.

- **Quality gates are never weakened.** A change is done when `./mvnw verify` passes (Spotless, JaCoCo, the whole suite), and CI runs the same gate. No `@Disabled`, lower JaCoCo thresholds, `--no-verify` commits or suppressed Sonar findings to make a check pass without a documented reason. The JaCoCo floor only moves up. The tools behind this (Spotless, JaCoCo, `gitleaks`, `osv-scanner`, Dependabot) are configured in `pom.xml`, `.github/workflows/ci.yml` and `.github/dependabot.yml`.
- **Security by default.** Every endpoint requires a valid Auth0 JWT except `/actuator/health/**`, public for the container health probes. CSRF stays disabled only because the API is a stateless, Bearer-token-only resource server (`SessionCreationPolicy.STATELESS`, no cookies); if that changes, reconsider CSRF instead of leaving it off. Secrets (DB credentials, the Auth0 client secret) come from GCP Secret Manager (`sm://`) and are never committed; local and test configuration use disposable or fake credentials. No dependency or CI step weakens the `gitleaks` and `osv-scanner` scans.
- **English code, Spanish only for end users.** File names, classes, methods, variables and comments are in English; only the strings the end user reads (validation and error messages) may be in Spanish. `scripts/check-language.py` checks it in CI.
- **Deliberate dependencies.** Prefer what Spring and the JDK already give (`ProblemDetail` for RFC 9457 errors) over a third-party library, above all one in maintenance mode or unclear about the current Spring Boot major. A new dependency is justified in its PR; one with no usages left is removed, not kept just in case. Deploys target Cloud Run only, with no App Engine tooling.
- **Small, traceable changes.** Work happens on a branch and reaches `main` through a pull request. Commits follow Conventional Commits (`<type>(<scope>): <description>`), checked by `.githooks/commit-msg` and CI. Each logical change (a rename, a dependency bump, a behaviour change) is its own commit.
- **Postgres 14 or later** (Flyway and Hibernate dropped older ones); the version used is the one in `docker-compose.yml` and CI. Schema changes go through Flyway migrations (`src/main/resources/db/migration`), never by hand.
- **A SonarCloud Security Hotspot** needs a person to mark it Safe or Fixed in the SonarCloud dashboard; a code comment does not resolve one.
