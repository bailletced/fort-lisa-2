---
name: test-strategy
description: Load it before writing, changing, planning, reviewing or refactoring any Kotlin test of fort-lisa, even if the request only names one class to test, and when a PIT mutant survives or a golden diverges. Not for visualizer tests (Vitest: docs/visualizer.md). Covers docs/test-strategy.md: which level (Unit/Domain, Unit/Application, Integration/Infra, Acceptance, Integration/Server), which data (TestDefinitions, asciiArena, data/ scenarios), which doubles (fakes, never mocks), what not to test twice, goldens.
---

# Test strategy

Source of truth: `docs/test-strategy.md`, read it fully before writing a test. This skill adds the procedure and the project traps; it does not repeat the rules.

## Procedure

1. **List the behaviours** the change introduces or modifies, as "when X, then Y" — each anchored to a spec section (`docs/engine.md` §n, `docs/data-formats.md` §…).
2. **Place each behaviour at exactly one level** (table "Niveaux"). A use case that only delegates gets no test of its own.
3. **Check nobody already tests it**: `grep -rn <Name> --include='*Test.kt' battle apps` (covers nested modules and `integrationTest`). A duplicate at a higher level is deleted, not completed: two tests of one behaviour double the cost of every change for no extra safety.
4. **Write the tests** (behaviour-named with backticks), then go through the checklist.
5. **Run** `./gradlew :<module>:test` (Integration/Server: `./gradlew :apps:server:integrationTest`, which `test` does not run), then `./gradlew qa`. While working, only the touched class (`--tests`); see `CLAUDE.md` §Verification pace. Domain or application change → before the PR and not at each step, `./gradlew :<module>:pitest` (whole module; read the survivors in the touched packages) and kill them with behaviour tests.

## Checklist (what agents most often get wrong; the rules themselves are in the doc)

- [ ] No shared mutable fixture, no hard-coded id that depends on another test: each test builds its scenario in its body.
- [ ] Unit/Domain tests drive the domain only through `Match` (submit/step/`TickOutput`) or by running one system on a `World` built in the test — never by reflection or widened visibility, which would freeze internals.
- [ ] Positions are asserted with an explicit tolerance only where the spec is continuous; hashes, ticks and events exactly.
- [ ] A non-obvious expected number is derived in a comment from the spec formula: `// 14 × (1 − 0.5) × 3 = 21`.
- [ ] Time is ticks: no `Thread.sleep`, no wall clock, no unseeded randomness — any of them makes the test flaky and the goldens meaningless.

## Project traps

- **Off-by-one on ticks:** a unit entering `WINDUP` at tick t impacts at tick `t + windupTicks` (stateTicks is incremented in phase 0). Assert with the tick, not with a count of `step()` calls, when possible.
- **Decision cadence:** `(tick + id) % DECISION_PERIOD` (`Tuning`, 5 in J1) — a test that expects an immediate retarget must kill the target (forced decision) or pick ids/ticks on purpose; say so in a comment.
- **DEPLOY ticks:** nothing moves before `StartBattle`; submit it before the first `step()` unless the test is about DEPLOY.
- **Goldens:** a behaviour change that diverges goldens is regenerated only per `docs/test-strategy.md` §Goldens; a divergence you did not intend is a bug, never a regeneration.
- **Mirror tests** compare compositions, not ids: ids differ when teams are swapped.
- **Server tests:** never call `session.step()` yourself in `Env` tests of `MatchRunner`; let the scheduler tick, and enqueue commands like a player would: the scheduler owns the tick order (architecture.md §Serveur), and stepping by hand bypasses the queue drain and the `RenderDriver`.

## Readability and redundancy

- A test reads alone; duplicating setup between two tests is accepted.
- Delete a test only if it is composite (sum of two others), tautological, retests a library, or is a strict subset telling the same story.

## When the strategy does not cover the case

Do not improvise a rule: flag it (to the user, or under "Spec questions" in the PR) and propose an addition to `docs/test-strategy.md`.
