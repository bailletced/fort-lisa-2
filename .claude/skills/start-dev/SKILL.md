---
name: start-dev
description: Load it whenever starting work on fort-lisa ("start stream B", "implement the cleave", "fix this bug", "let's do J0"), before reading code or writing anything. Drives a roadmap stream, a feature or a bug fix to a reviewed, green, committable state: scope and reading map, branch, behaviours list, TDD loop, Definition of Done, feature page, auto-review, commit/PR. Not for answering questions about the docs or the design.
---

# Starting a development

The point of this procedure is that every piece of work starts from the spec, stays inside its file scope, and ends green and reviewed — so parallel streams never step on each other and nobody merges a guess.

## 1. Frame the work

- Identify the unit of work: a **stream** (row of `docs/roadmap.md`), a **feature** inside a stream, or a **bug**. If it fits no stream, say which stream's file scope it would touch and ask (interactive) or stop and report (delegated).
- Read `CLAUDE.md` and `docs/contracts.md` (stream E: §C3 only), then **only** the docs of the reading map for your stream (table in `CLAUDE.md`): reading everything wastes context and invites you to act outside your scope. Read the feature page in `docs/battle/features/` if one exists, before any code.
- Write down, in your first message or the PR description: the deliverables, the file scope you may write, the spec sections you implement, and the exit criteria (named tests from `docs/test-strategy.md`).

## 2. Set up

- Check the environment: `bash scripts/check-env.sh` (also run by the SessionStart hook). Every Gradle/npm command below runs in the `dev` container: `scripts/dc <command>` from the host (ADR 0018). Pass no memory or worker flags: `gradle.properties` is sized and `scripts/dc` runs at most two builds at once on the machine, one per worktree; when it says it waits for a slot, wait (`docs/tooling.md` §Docker).
- Branch: `j0/foundations` for J0, `j<n>/<letter>-<slug>` for a stream, `fix/<slug>` or `feat/<slug>` otherwise, from an up-to-date `main`. Interactive: create it and say so; committing stays with the user (ADR 0017). Delegated: create it in your own git worktree (`CLAUDE.md` §Workflow), so parallel streams never share a working tree. A delegated agent is the `stream` agent (`.claude/agents/stream.md`), whose defaults the brief may override.
- `./gradlew check` must be green before you start; if it is not, report it rather than fix it — it is not your bug to hide.

## 3. Plan by behaviours

- List behaviours as "when X, then Y", each with its spec section. Load the `test-strategy` skill and place each at one level. Example:
  - when a footman dies during its own `WINDUP`, then no impact occurs and it still enters `RECOVER` (engine.md §5.5) — Unit/Domain;
  - when a scenario references an unknown unit, then loading fails with `ContentException` naming the file and key (data-formats.md §Règles communes) — Integration/Infra.
- Load the `conventions` skill before writing Kotlin. Stream E (visualizer) uses neither Kotlin skill: `.claude/rules/visualizer.md` and `docs/visualizer.md` instead, and the loop below runs `npm test` in `visualizer/`. New domain concept? Add it to `docs/ubiquitous-language.md` first, so code and docs share one name.
- Ambiguous spec: most conservative reading, noted under "Spec questions" (`CLAUDE.md` rule 9).
- The contract or a shared build file is insufficient: follow the single procedure of `CLAUDE.md` §Workflow ("Contract or shared-build change"); never work around it inside your stream.

## 4. Loop in small steps (XP)

For each behaviour: failing test → minimal code → green → refactor → `./gradlew :<module>:test qa` (server tests: `:apps:server:integrationTest --tests '*<Class>*'`), at the pace of `CLAUDE.md` §Verification pace. A bug starts with a failing test at the lowest level that reproduces it. Each step leaves the touched modules green and is worth a commit (message per ADR 0017; interactive: propose it, the user commits; delegated: commit). Small green steps keep a failure easy to locate and a review easy to read.

## 5. Close

A prototype stops earlier: once the checks of "Prototype ready to try" (`CLAUDE.md` §Verification pace) are green, run the light `auto-review` and hand it over. The steps below come when it goes to a PR.

- `make stage-pr`: the branch goes to a PR, its heavy checks are allowed.
- Go through `CLAUDE.md` §Definition of Done item by item (all 7; do not rely on memory of it).
- `make preflight` (`docs/tooling.md` §Préflight): Qodana, dependency verification and workflow linters, which CI would otherwise reject only after the push. Changed dependencies: `scripts/refresh-verification` once, at the end.
- Feature page created/updated with the `feature-doc` skill when purpose, rule, contract or entry point changed.
- Run the `auto-review` skill, full size.
- Hand back: what was done, the review table, spec questions, and the proposed commit message — or, delegated, open the PR with `gh` following `.claude/commands/pr.md`, with the same content. Never merge: the human owns `main`.
