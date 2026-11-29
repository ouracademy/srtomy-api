# Domain Docs

How the engineering skills should consume this repo's domain documentation when exploring the codebase. This repo is **single-context**: one glossary and one ADR folder at the root.

## Before exploring, read these

- **`GLOSSARY.md`** at the repo root: the domain terms (iglesia, sede, nodo, cargo, evento, inscripción…) and what each one means here.
- **`docs/adr/`**: read the ADRs that touch the area you're about to work in.

If one of these doesn't cover what you need, proceed. The `/domain-modeling` skill (reached via `/grill-with-docs` and `/improve-codebase-architecture`) adds terms and decisions when they actually get resolved.

## Use the glossary's vocabulary

When your output names a domain concept (in an issue title, a refactor proposal, a hypothesis, a test name), use the term as defined in `GLOSSARY.md`. Don't drift to synonyms the glossary explicitly avoids.

If the concept you need isn't in the glossary yet, that's a signal: either you're inventing language the project doesn't use (reconsider) or there's a real gap (note it for `/domain-modeling`).

## Flag ADR conflicts

If your output contradicts an existing ADR, surface it explicitly rather than silently overriding:

> _Contradicts ADR-0004 (Matt Pocock's skills), but worth reopening because…_
