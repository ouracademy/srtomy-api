# Sr. Tommy API Constitution

## Core Principles

### I. Quality Gates Are Never Weakened

Every change MUST pass `./mvnw verify` (Spotless format check, JaCoCo coverage check, full test
suite) before it is considered done, and CI MUST enforce the same gate. Changes MUST NOT add
`@Disabled`, lowered JaCoCo thresholds, `--no-verify` commits, or suppressed Sonar findings to make
a check pass without a documented reason. The JaCoCo coverage floor only ever moves up.
Rationale: gates only protect the codebase if they cannot be bypassed one exception at a time.

### II. Test at the Right Level

Every test MUST sit at the lowest level of the test pyramid that can catch the failure, and its name
MUST say its level, so that CI runs the fast levels first and checks enforce the names. A bug fix
MUST include a test that fails without the fix. The levels, names, test doubles and tools are the
testing standard in the `test-pyramid` skill (`.claude/skills/test-pyramid/SKILL.md`); this
principle does not repeat them.
Rationale: a test at a higher level than needed is slow and couples unrelated concerns together;
failing on the fast tests first saves minutes and points at where the error is.

### III. Security by Default

Every endpoint requires a valid Auth0 JWT except `/actuator/health/**`, which stays public for
container health probes. CSRF protection may stay disabled only because this API is a fully
stateless, Bearer-token-only resource server (`SessionCreationPolicy.STATELESS`, no cookies); if
that assumption ever changes, CSRF protection MUST be reconsidered, not silently left off. Secrets
(DB credentials, Auth0 client secret) MUST come from GCP Secret Manager (`sm://`), never be
committed, and local/test configuration MUST use disposable or fake credentials only. New
dependencies and CI steps MUST NOT weaken `gitleaks`/`osv-scanner` scanning in `ci.yml`.
Rationale: the app holds personal data of church members, including minors.

### IV. English Code, Spanish Only for End Users

File names, classes, methods, variables, and comments MUST be in English. The only exception is the
content of customer-facing strings (validation/error messages shown to the end user), which may be
in Spanish. Enforced in CI by `scripts/check-language.py`.
Rationale: consistent with `AGENTS.md`; keeps the codebase navigable regardless of contributor
language.

### V. Simplicity and Deliberate Dependencies

Prefer what Spring/the JDK already provide (e.g. `ProblemDetail` for RFC 9457 errors) over adding a
third-party library, especially one in maintenance mode or with unclear support for the current
Spring Boot major version. A new dependency MUST be justified in its PR. A dependency with zero
remaining usages MUST be removed, not left "just in case" (see: `net.logicsquad:recurring` removal).
Deploys target Cloud Run only — no App Engine-specific tooling.
Rationale: every dependency is maintenance burden and attack surface; unused or legacy ones compound
upgrade cost, as the Zalando `problem-spring-web` and App Engine history both showed.

### VI. Small, Traceable Changes

Work happens on a branch and reaches `main` through a pull request. Commits MUST follow Conventional
Commits (`<type>(<scope>): <description>`), enforced by `.githooks/commit-msg` and CI. Each
logical change (a rename, a dependency bump, a behavior change) MUST be its own small commit rather
than one large one. Non-trivial work (more than a one-line fix) MUST go through spec-kit (`specs/`)
for its spec and technical plan rather than ad-hoc notes or comments scattered across files.
Rationale: small, reviewed, well-described changes are easier to verify, revert, and explain later.

## Technical Constraints

- Postgres >= 14 (Flyway and Hibernate dropped older versions); the version used is the one in
  `docker-compose.yml` and CI.
- Database schema changes MUST go through Flyway migrations (`src/main/resources/db/migration`),
  never manual schema edits.
- A SonarCloud Security Hotspot needs a human "Safe" or "Fixed" review in the SonarCloud dashboard;
  a code comment alone does not resolve one.

The tools behind principle I (Spotless, JaCoCo, `gitleaks`, `osv-scanner`, Dependabot) are
configured in `pom.xml`, `.github/workflows/ci.yml` and `.github/dependabot.yml`; this document
does not repeat their settings.

## Development Workflow

- Setup, running the app and the git hooks: `README.md`. Working rules: `AGENTS.md`.
- Reviewers MUST verify compliance with this constitution; deviations MUST be justified in the PR.

## Governance

This constitution supersedes other project practices where they conflict; `AGENTS.md` and
`README.md` provide runtime guidance and MUST stay consistent with it. Amendments are made by a
pull request that updates this file, states the reason, and, for breaking changes, a migration
plan. Versioning follows semantic versioning: MAJOR for removed or redefined principles, MINOR for
added principles or materially expanded guidance, PATCH for clarifications. Compliance is reviewed
on every PR and revisited whenever a retrospective or incident shows a principle is missing or
wrong.

**Version**: 1.1.2 | **Ratified**: 2026-10-17 | **Last Amended**: 2026-11-28
