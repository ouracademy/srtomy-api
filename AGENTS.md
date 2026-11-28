# Agent guide

@README.md
@.specify/memory/constitution.md
@docs/code-style.md

The README says how to set up and run the API, the constitution its principles, and `docs/code-style.md` how the code is organised and written. This file only adds the working rules that are in none of them.

## Checks

- Never add entries to the exception lists of `ArchitectureTests` (`PENDING_MIGRATION_EXCEPTIONS`, `ENTITIES_WITH_RAW_IDS`) to make it pass: fix the code.
- The Claude Code hooks in `.claude/` format on every edit (Spotless) and run the checks when a turn ends.

## Tests

Before writing, changing or reviewing a test, follow the `testing` skill (`.claude/skills/testing/SKILL.md`), the house testing standard. It complements Matt Pocock's `tdd` skill (the red→green cycle); if they disagree, `testing` wins. The integration and smoke tests need Postgres (`docker compose up -d`); in a Claude Code cloud session `.claude/hooks/session-start.sh` starts it.

## Docs

- Each fact lives in one place. Before you write something in a doc, look for whether another doc or a file already says it; if one does, link to it instead of copying it.
- Do not restate a config file (package.json, pom.xml, tsconfig.json, the CI workflows, the lint rules): name the file. A copy goes stale, and then two places disagree.
- When you change behaviour, update the one doc that describes it, and remove what no longer exists.
- In a review, a repeated or stale fact is a defect, like a bug.
- `scripts/check-docs.py` catches what needs no judgement (a path that does not exist, a package that is not a dependency, a sentence copied word for word); the rest is this rule.

## Pull requests

Keep each PR short enough to review in one sitting, and stack PRs when a change does not fit in one: the `small-prs` skill (`.claude/skills/small-prs/SKILL.md`).

## Dependencies

The product owner wants the latest versions at all times. When a dependency problem shows up (a vulnerability, a deprecation, a check failing because of an old library), update it and its parents (Spring Boot, plugins, the Maven wrapper) to the latest version, majors included, and fix what breaks; `./mvnw versions:display-dependency-updates` shows the rest to update while you are at it. A pin or override is the last resort: write it in the technical debt table with when to remove it.

## Pending work and cleanup

Anything left to do or to clean up goes into `docs/tech-debt-and-future-work.md`; what the product owner decided not to do goes into `docs/adr/` with the reason. Ask the product owner before doing any item of that list, especially cleanups; never remove things on your own initiative.

## Specs and plans

<!-- check-docs ignore: SPEC.md, tasks/plan.md (files this section says not to write) -->

Use spec-kit (the `speckit-*` skills). Do not use addy's `/spec` or `/planning` commands, the `spec-driven-development` and `planning-and-task-breakdown` skills, or write `SPEC.md` or `tasks/plan.md`: they write to a second place and split the plan. Other addy skills stay available for code review, TDD, security and performance.
