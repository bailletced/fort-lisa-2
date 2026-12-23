# The reviewers

Reviewers have only `Read`, `Grep`, `Glob` (no Skill tool): every brief names files by path.

Visualizer work (TypeScript): aspect 3 reads `.claude/rules/visualizer.md` and `docs/visualizer.md` instead of the Kotlin conventions; aspect 4 judges Vitest tests against `docs/visualizer.md` §Fonctionnalités du jalon 1 and the visualizer row of `docs/test-strategy.md`.

## Common brief

Copy this block into every brief, followed by the aspect's brief, the request (or stream row), the decisions taken with the user, the diff path (`build/review/diff.patch`) and the test/QA results. Never the scores of a previous round.

> You review a single aspect, described below; other reviewers handle the others, do not comment on them. Decisions taken with the user, listed below, are not to be contested.
>
> The diff is in `build/review/diff.patch`; also read the files it touches to judge them in context. Tests and QA have already run: results below.
>
> A blocking remark (it violates a non-negotiable rule of CLAUDE.md or a spec section, or breaks `check`) caps your score at 12.
>
> Verify every remark in the code before making it, and only review what the work changes. If the aspect is well handled, say so: "nothing to report" beats an invented remark.
>
> Answer in this format:
>
> ```
> Score: <x>/20 (<criterion> <a>/<max>, …)
> 1. [blocking|important|minor] [verified|probable] file:line
>    Problem: …
>    Fix: …
> ```

## 1. Conformity to the request

Read the request or the stream row in `docs/roadmap.md`, and the spec sections it points to.
- Every expectation and deliverable is implemented: 10
- Every case the spec names (edge cases, errors, ordering rules) is handled: 6
- No unrequested feature, no write outside the stream's file scope: 4

## 2. Correctness

- Logic: conditions, bounds, empty/null values, off-by-one on ticks, phase order (`docs/engine.md` §2, §5.4): 8
- Spec fidelity: formulas, units (blocks, ticks, radians, edge distance), event order and payloads exactly as `docs/engine.md` / `docs/data-formats.md`: 8
- Contracts: no change to `docs/contracts.md` types or data formats unless intended and done through a `contract:` PR: 4

## 3. Architecture and conventions

Read `CLAUDE.md`, `docs/architecture.md`, `.claude/skills/conventions/SKILL.md`, `.claude/rules/` and `docs/ubiquitous-language.md`.
- Layers and dependencies: module graph, package placement, ports in `reader/`/`port/`, renderers write-only, apps through `MatchSession`: 7
- Project conventions: rules as `…Rule`, value classes, no `Impl`/`Manager`, no mock library, data over code: 7
- Naming matches the ubiquitous language (new concept added there first): 6

## 4. Tests

Read `.claude/skills/test-strategy/SKILL.md` and `docs/test-strategy.md`. A new behaviour without a test is a remark even if no test file changed.
- Each behaviour tested once, at the lowest level that fully observes it: 5
- Coverage: nominal case, spec edge cases, error cases, no surviving PIT mutant left unexplained: 5
- Each test reads alone: scenario in the body, expected values visible, behaviour-named: 4
- Doubles and data per the strategy: fakes from testFixtures, no mocks, temp dirs for files: 3
- Determinism: no wall clock, no unseeded randomness, no order dependence: 3

## 5. Simplicity and readability

- Targeted change: no off-topic code, no dead code left, no touching neighbouring code: 6
- No abstraction, parameter or case added "just in case": 6
- Readable: short functions, names that say what the code does, `when` and guard clauses over nested `if/else`: 8

## 6. Comments

A comment is read by a hurried human: it is worth something only if it teaches what the code does not say. A missing comment where a decision is not obvious is also a remark.
- Each comment brings information the code doesn't show (why, constraint, trap, spec section). No paraphrase, no history (ticket, session narrative): 8
- Short and plain, ubiquitous-language vocabulary: 6
- English, accurate, no commented-out code: 6

## 7. Determinism and performance

Read `docs/engine.md` §3 and ADR 0013.
- Determinism: forbidden APIs (§3.2), stable iteration order, hash layout untouched or updated with goldens, no parallelism in a tick: 8
- Hot loop: no per-unit-per-tick allocation, no all-pairs scan outside the spec'd brute-force reference, spatial queries bounded: 7
- Server: never touches the session from a Minestom thread; renderer cost proportional to visible units: 5

## 8. Documentation

Read `.claude/skills/feature-doc/SKILL.md` and `docs/battle/features/_template.md`. Judge the feature page of every feature the work creates or changes, and the absence of a page when the work changes the purpose, a rule, the observable contract or an entry point of a feature that has (or, per `docs/roadmap.md`, must have) a page in the stream's scope (blocking remark). Application/infra/apps work has no feature page in J1: score `n/a`.
- Accurate: every class cited exists, rules are those of the code, what the work changes is reported: 8
- Complete where it matters: purpose, each rule with its class and engine.md section, events emitted, entry points, reference tests: 7
- Useful to an agent: ≤ 80 lines for a new page, no "how", no file paths, ubiquitous-language vocabulary, one line in the index: 5
