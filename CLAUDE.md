# CLAUDE.md — fort-lisa

Team auto-battler ("Castle Fight-like") displayed in Minecraft. Modular monolith, clean
architecture + DDD: the `battle` context has a pure deterministic domain (the engine),
an application layer (use cases, ports, `MatchSession`), infra adapters (YAML content,
JSONL traces/replays) and entry points (`apps/cli`, `apps/server` on Minestom). A Three.js
visualizer replays traces. Milestone J1 = TABS-like sandbox, 100v100.

Docs in French (`docs/`); code, comments, commits, PRs, agent files in English.
Root package `fortlisa`, Gradle group `dev.fortlisa`.

**Everything runs in Docker** (ADR 0018): every `./gradlew …` or `npm …` in the docs runs in the
`dev` container. From the host, prefix it with `scripts/dc` (`scripts/dc ./gradlew check`), or use
the `Makefile` (`make check`). Gradle refuses to run outside the container.

## Start here

Starting any work → load the `start-dev` skill. Always read this file and
`docs/contracts.md` (stream E: only its §C3). Then only what your stream needs:

| Stream | Read |
|---|---|
| J0 foundations | `docs/roadmap.md` §J0, `docs/tooling.md`, `docs/architecture.md` §Garde-fous, `docs/engine.md` (all: `Tuning` needs every constant), `docs/data-formats.md` §Unité/§Trace, `docs/test-strategy.md`, ADR 0017 |
| A — combat | `docs/roadmap.md` §J1, `docs/engine.md` §1–7, §9, `docs/data-formats.md` §Unité |
| B — movement | `docs/roadmap.md` §J1, `docs/engine.md` §1–3, §8, `docs/test-strategy.md` §Arènes ASCII |
| C — content | `docs/roadmap.md` §J1, `docs/data-formats.md`, `docs/engine.md` §1, §4 |
| D — application/headless | `docs/roadmap.md` §J1, `docs/data-formats.md` §Scénario/Empreintes/Replay/Trace, `docs/engine.md` §2–3.4, `docs/tooling.md` §CLI/§Tâches Gradle, `docs/test-strategy.md`, ADR 0013 |
| E — visualizer | `docs/roadmap.md` §J1, `docs/visualizer.md`, `docs/data-formats.md` §Trace, `docs/engine.md` §1, §8 (Grille) |
| F — server | `docs/roadmap.md` §J1, `docs/architecture.md` §Serveur, `docs/engine.md` §1–2, `docs/data-formats.md` §Règles communes/§Arène, `docs/tooling.md` §Dépendances/§Tâches Gradle, `docs/test-strategy.md`, ADR 0013 |
| G — WSEE / H — models | `docs/roadmap.md` §J1, `docs/decisions/0006-*.md`, `docs/architecture.md` §Serveur, `docs/tooling.md` §Dépendances (G) and §Modèles Blockbench (`bbview`, to see a model), `docs/data-formats.md` §Validation des modèles |

Why things are as they are: `docs/vision.md`, `docs/architecture.md`, `docs/decisions/`.
Names: `docs/ubiquitous-language.md`. Feature maps: `docs/battle/features/`.

## Skills

| Skill | When |
|---|---|
| `start-dev` | Starting any stream, feature or fix |
| `conventions` | Before writing or reviewing Kotlin |
| `test-strategy` | Before writing or reviewing a test; surviving mutant; diverging golden |
| `feature-doc` | A feature's purpose, rule, observable contract or entry point changes |
| `auto-review` | Light for a prototype; full before a PR |

Path-scoped rules in `.claude/rules/` load automatically.

## Non-negotiable rules

1. **The engine is sovereign.** Only `battle/domain` decides positions, states, hits, deaths.
   Nothing computed by Minestom flows back into it.
2. **Only `Command`s enter the engine** (J1: `StartBattle`). Loading/resetting creates a new
   session. Entry points use `MatchSession` (which exposes only `MatchView`); `apps` never import
   `Match` or `fortlisa.battle.domain.core`. Renderers are write-only.
3. **Layers.** domain ← application ← infra ← apps; the Gradle graph and Konsist enforce it.
   The domain is pure: forbidden APIs in `docs/engine.md` §3.2; never suppress detekt/Konsist.
4. **Determinism.** Same inputs ⇒ same state hash every tick.
5. **Data over code.** Content is YAML in `data/`; a new unit needs no engine change unless it
   needs a new ability kind.
6. **Damage lands at `windupTicks`**, never "when the animation ends".
7. **Unknown is an error** (YAML key, unit, kind, tag, reference; blocks from J3). Only
   tolerated gap: a missing `.bbmodel` while `requireModels=false`.
8. **Generic names** (`footman`, `archer`, `pikeman`, `troll`); names from the ubiquitous language.
9. **Specs are normative.** Ambiguous or wrong spec: take the most conservative reading, write
   it under "Spec questions" in the PR (or ask, in an interactive session), keep going.
10. **No baseline, no suppression.** Fix the cause; an exception needs an ADR.

## Verification pace

Checks grow with the maturity of the work: run the cheapest one that can catch the mistake just made.

| When | Run | Target |
|---|---|---|
| Each edit | the touched test class (`:<module>:test --tests '*<Class>*'`), `:<module>:qa` | < 1 min |
| Each commit | the tests and `qa` of the touched modules; `:apps:cli:verifyGoldens` if the engine or `data/` changed | 1–2 min |
| Prototype ready to try | `check`, plus `:apps:server:integrationTest` if the server changed, once; then the light review | 5–8 min |
| Before a PR | the whole Definition of Done, `make preflight`, the full review | CI, or overnight |

- **A prototype gets the light review,** unless the user asks for the full one: the full one, `pitest` and Qodana wait for the PR, as feedback
  often replaces the code. The user may try it before or after the review: never wait for their test.
- **Style first:** `qa` before any slow suite, so that a long line never costs a whole run.
- **Never repeat a slow suite for a change it cannot see** (comment, doc, style, another module).
- **The scripts hold you to it:** `make stage-pr` marks a branch that goes to a PR or whose full review the user asked
  for; before it, `pitest`, Qodana, `make preflight` and `scripts/refresh-verification` are refused; a whole suite already green on the same files is skipped. `FORTLISA_PACE=off`
  before a command lifts this once: say why. Never mark the branch only to get past a refusal.
- **One build at a time in a worktree** (`scripts/dc` makes the second wait), and no other heavy command beside
  it. After "daemon disappeared", stop the processes it orphaned in your own container before running again.
- **A game server keeps the build cache locked:** stop yours once nobody plays, or pass `--no-build-cache`.
- **Long runs on a Mac:** `caffeinate -i <command>`, or sleep stretches minutes into hours.

## Definition of Done

It applies to work that goes to a PR, once `make stage-pr` is run; before that, follow the pace above.

1. `./gradlew check` green (tests, detekt, Konsist, doc-check, goldens).
2. `apps/server/**` touched ⇒ `./gradlew :apps:server:integrationTest` green (the ADR 0013 gate, `perfTest`,
   runs in CI; run it locally when a change may cost server time).
3. `visualizer/**` touched ⇒ `npm run lint && npm run build && npm test` green in `visualizer/`.
4. Domain/application touched ⇒ `pitest` at the ADR 0017 threshold: the `mutation` job of the PR runs it. Locally,
   `./gradlew :<module>:pitest` at most once, at the end.
5. A fixed bug is covered by a test or golden; a changed feature has its page updated.
6. Goldens regenerated only per `docs/test-strategy.md` §Goldens — never to hide an
   unexplained failure: stop and report it.
7. `auto-review` done, every aspect ≥ 17 — or the user accepted the stop; delegated: after 3
   rounds, open the PR anyway with the table and each aspect < 17 under "Spec questions".

**Bootstrap:** a command that does not exist yet is N/A; the stream introducing it wires it
into `check` (or the listed task) in the same PR.

## Workflow

- **Interactive vs delegated:** you are *delegated* when your prompt assigns a roadmap stream
  and says no human is available, or you run non-interactively (headless, cloud, scheduled).
  Otherwise you are *interactive*. Delegated agents never wait for answers: they record
  questions under "Spec questions" and take the most conservative reading.
- **Delegating:** spawn the `stream` agent (`.claude/agents/stream.md`); the brief states only the task,
  branch, scope and exceptions to its defaults.
- Extreme programming: small steps, each green (at the pace above) and worth a commit. A bug starts with a
  failing test. Non-obvious design choices are explained (why, options rejected).
- Commits: `type(scope): summary`, ≤ 72 chars, scopes in ADR 0017. No `Co-Authored-By` trailer
  naming Claude (a hook refuses it). Interactive session:
  propose the message, the user commits. Delegated stream: work in your own git worktree,
  commit on the stream branch, open the PR with `gh` following `.claude/commands/pr.md`; never merge.
- Branches: `j0/foundations`, `j1/<letter>-<slug>`, `feat/…`, `fix/…`, `contract/<slug>`, `build/<slug>`;
  PR into `main`, CI green.
- Write only inside your stream's file scope (`docs/roadmap.md`). Shared build files
  (`gradle/libs.versions.toml`, `build-logic/`, `settings.gradle.kts`, workflows) change
  only in a separate minimal `build: …` PR.
- **Contract or shared-build change** (files listed at the top of `docs/contracts.md`; shared
  build files above) — the single rule: put the minimal change, doc and code together, on
  `contract/<slug>` (or `build/<slug>`) and open its PR titled `contract: …` (`build: …`).
  Interactive: ask the user first. Delegated: open it, list it under "Spec questions" in the
  stream PR, and continue the stream on top of that branch; the human merges it first.
- Report dead code; don't delete it outside your scope.
