---
name: conventions
description: Load it before writing, changing, designing or reviewing any Kotlin class of fort-lisa, even a small one and even if the request names neither the module nor this skill. Not for tests (skill test-strategy) nor the visualizer (TypeScript). Covers the Kotlin modules (battle/domain, battle/application, battle/infra-*, apps/*): placement, naming, rules, value classes, events, ports, errors, hot-loop constraints, adding a bounded context.
---

# Kotlin conventions

`docs/architecture.md` states the principles (contexts, layers, building blocks, guardrails); `docs/engine.md` the simulation rules; `docs/contracts.md` the shared types; `docs/tooling.md` §Arborescence the modules and packages. This skill keeps what is not there, and the traps. Style rules applied on every edit are in `.claude/rules/kotlin-code.md`.

## Placement (beyond the package list of tooling.md)

- Domain: ability kinds in `fortlisa.battle.domain.combat.kinds`; test builders in the testFixtures package `fortlisa.battle.domain.fixtures`. `api`, `def`, `core` hold the contracts: frozen outside a `contract:` PR.
- Application: one class per use case with `operator fun invoke`; read-only ports (`…Reader`, `…Catalog`) in `reader/`, ports that write or send (`…Writer`, `…Sink`) in `port/` — the split tells at a glance which adapters have side effects.
- Infra: one adapter per port, named technology + port (`YamlContentCatalog`, `JsonlTraceSink`, `JsonReplayReader`, `JsonReplayWriter`). No game logic: an `if` about game rules in an adapter is a smell, because headless and server would then disagree.
- Apps: translate input into use cases / `MatchSession` calls; never import `Match` or `fortlisa.battle.domain.core` (`CLAUDE.md` rule 2).

## Conventions

- **Rules:** one class per invariant, named as a sentence, suffix `Rule`, in `rule/`, with `fun check(definition: MatchDefinition, nav: NavGrid)` (rules that need no grid ignore `nav`). The rule name is a literal, not reflection (`simpleName!!` would trip detekt, and suppression is forbidden):

  ```kotlin
  class UnitsDeployInsideTheirZoneRule {
      fun check(definition: MatchDefinition, nav: NavGrid) {
          for ((team, entries) in definition.scenario.armies) {
              val zone = definition.arena.deployZones.getValue(team)
              val outside = entries.firstOrNull { !zone.containsFormationOf(it) } ?: continue
              throw InvalidMatchDefinition(rule = "UnitsDeployInsideTheirZoneRule", message = "${outside.unit} deploys outside the $team zone")
          }
      }
  }
  ```
  Dynamic behaviour (anything that depends on the tick) is a system, not a rule.
- **Value classes:** `@JvmInline value class` when a primitive carries domain meaning in a new internal API. Not in contract types (C1/C2) without a `contract:` PR. In the hot loop, avoid them as nullable or generic types: they get boxed there.
- **Hot loop (phases 2–8):** 200 units × 20 ticks/s leaves no room for garbage (ADR 0013). No allocation per unit per tick: no `map`/`filter` chains, no boxing, no lambdas capturing per unit; reuse buffers owned by the system (as `SpatialQuery.near` does); iterate by index.

  ```kotlin
  for (i in 0 until world.units.size) {                   // index loop: no iterator allocated
      val unit = world.units[i]
      if (!unit.alive) continue
      val near = world.spatial.near(unit.x, unit.z, radius + margin)   // reused buffer: read now, never keep
      for (j in 0 until near.size) score(unit, near[j])
  }
  ```
  Outside the hot loop, idiomatic Kotlin is fine.
- **Constants:** every tunable number lives in `Tuning` with the engine.md name (`HYSTERESIS`), never inline — balancing then never needs a code search.
- **Errors:** construction errors throw `InvalidMatchDefinition`; an invalid argument throws `IllegalArgumentException` (`require`, e.g. `VerifyReplay` with `expected == null`); a call in a wrong state throws `IllegalStateException` (`check`, e.g. `step()` after `ENDED`); infra converts parsing problems into `ContentException(file, key, …)`. No `Result` wrapping and no swallowed exception: a bad definition must fail loudly at load time, not drift a battle.
- **Nullability:** `null` only where the contract types declare `?` (`docs/contracts.md`); never add nullability elsewhere.
- **Events:** a new or changed `BattleEvent` is a contract change (C1): `contract:` PR. Emit in the order of engine.md §2, because the trace and the hash depend on it.
- **Collections:** anything iterated is a `List` sorted by id, or a `mutableMapOf` (insertion-ordered): iteration order feeds the state hash. `Map` for lookup only; never `HashMap`/`HashSet` in the domain (engine.md §3.2).
- **Comments:** English, only for what the code does not say; cite the spec section (`// engine.md §5.4 step 3`).

The code samples show shape, not API: the real signatures are in `docs/contracts.md`.

## Adding a bounded context (J5+)

Every place that lists contexts must learn the new one, or the checks will silently skip it:
- build: `settings.gradle.kts`, PIT targets in `build-logic`;
- guardrails: Konsist layer rules in `:architecture-tests`; search roots (`battle apps`) of `scripts/doc-check.sh`, of the greps in the `feature-doc` and `test-strategy` skills, and of the exit criteria of `docs/roadmap.md`;
- docs: dependency table of `docs/tooling.md`, context table of `docs/architecture.md`, a new section of `docs/ubiquitous-language.md`, the reading table of `CLAUDE.md`;
- agent files: `paths` of `.claude/rules/kotlin-code.md`, `domain-determinism.md`, `features.md`; `.claude/skills/auto-review/reviewers.md`; the description of this skill.

Each context gets its own `domain`/`application`/`infra-*` modules; cross-context calls go only through integration events or OHS/ACL (`docs/architecture.md`).
