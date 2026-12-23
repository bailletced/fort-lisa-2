---
name: feature-doc
description: Write or update the page of a feature in docs/<context>/features/ (purpose, rules with their classes, observable contract, entry points, reference tests, decisions) — the map an agent reads before touching code. Load it when work creates a feature or changes its purpose, a rule, its observable contract (events, trace fields, YAML keys, player commands) or an entry point, and when the user asks to document a feature. Not for reading an existing page, nor for the other docs (engine.md, contracts.md, ubiquitous-language.md, test-strategy.md).
---

# Feature page

A page spares an agent from exploring code: in one read it finds what the code does not say (purpose, intended rules, observable contract, decisions) and where to start. It is useful only if accurate and short: a wrong map costs more than no map, because agents trust it.

Template: `docs/battle/features/_template.md`. This skill says where to find facts and how to check them.

A fix that changes neither purpose, rule, contract nor entry point needs no page.

## Where

- `docs/<context>/features/<feature>.md`, English kebab-case file name (`cleave-knockback.md`, `unit-lifecycle.md`); page content in French (ADR 0012).
- No file paths and no constants in the page (the code holds them; they rot in docs).
- At most 80 lines: beyond that, agents skim and miss the rule that matters.
- One line in `docs/<context>/features/README.md`: link, status, then the purpose in one sentence. J0 pre-fills the five J1 rows: update your row's status rather than adding one.
- Status (same value in the page header and the README row):
  - `à écrire` — no page yet;
  - `spécifiée` — purpose and rules written from the spec, before the code; the Points d'entrée table names no class yet (`docCheck` would fail on a class that does not exist), only the role and the engine.md section;
  - `implémentée` — the code exists and every class cited is checked.

## Where the facts are

Technical facts come from the code (for `implémentée`) or the normative docs (for `spécifiée`), never from memory:
- **Rules:** one line per rule, with its class and section — e.g. « Les dégâts tombent à `windupTicks`, pas à la fin du clip (`AbilitySystem`, engine.md §6). » Read them from the system/kind/rule classes (`…System`, `fortlisa.battle.domain.combat.kinds`, `…Rule`) and the `docs/engine.md` section each implements. A rule in code that contradicts engine.md is a bug to report, not a rule to document.
- **Observable contract:** the `BattleEvent`s the code emits and in which phase; the trace fields and YAML keys involved (`docs/data-formats.md`).
- **Tests:** `grep -rlE "<System>|<Rule>|<kind>" --include='*Test.kt' battle apps` — the level is read from the module and source set.
- **Decisions:** the request, ADRs, decisions taken with the user, and reasons written in code comments. Nothing known: no Decisions section rather than an invented one.

## Check before handing back

Every name cited must exist (`bash scripts/doc-check.sh` checks the entry-point table; CI too):
- a type: `grep -rnE "(class|interface|object|typealias) +<Name>\b" battle apps --include='*.kt'` (same pattern as `doc-check.sh`);
- a member: grep it in the type's file;
- an event: its class in `fortlisa.battle.domain.api`.

## Updating a page

Change what the work changes, in the same commit as the code, without restyling the rest. A renamed or deleted class is fixed everywhere the page cites it. An existing page longer than the template is not rewritten on principle.
