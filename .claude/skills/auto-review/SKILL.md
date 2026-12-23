---
name: auto-review
description: Have a just-finished piece of work in fort-lisa reviewed by up to eight independent read-only reviewers launched in parallel, scoring /20; triage their remarks, apply the safe fixes, ask the user when in doubt, and relaunch until every aspect scores at least 17. Use it as soon as a feature, a fix, a plan step or a stream deliverable is finished, before presenting it as done or proposing a commit/PR, and when the user asks to review the work just done. Not for someone else's PR, and not instead of /code-review when the user asks for that.
---

# Review of a finished piece of work

The agent that did the work orchestrates. Reviewers (`.claude/agents/reviewer.md`) only have `Read`, `Grep`, `Glob`: they score and report. Only the orchestrator decides what changes, because only it knows the request and the decisions taken with the user.

## 1. Ask before launching

A review launches up to 8 agents per round, up to 3 rounds. In an interactive session, summarise the work in at most three lines and ask "Shall I launch the review?". If the user declines, stop and propose the commit message. Skip the question if the user just asked for the review, or if you run as a delegated stream (no human in the loop): then launch directly.

## 2. Prepare the brief

Reviewers run nothing; the orchestrator runs tests and QA before every round and passes the results.

- Run the tests of the touched modules (`./gradlew :<module>:test`), then `./gradlew qa`; the whole `./gradlew check` if a contract file, `Tuning`, `data/` or a golden changed; plus every other Definition of Done command that applies (`:apps:server:integrationTest`, `npm run lint && npm run build && npm test` in `visualizer/`, `:<module>:pitest` with its score). Fix until green; note commands and results.
- Gather the request (or the stream row of `docs/roadmap.md`) and the decisions already made with the user — without them a reviewer re-litigates them every round.
- If the work creates a feature or changes its purpose, a rule, its observable contract or an entry point: write/update its page with the `feature-doc` skill **before** producing the diff, so the Documentation reviewer judges it.
- Write the full diff to `build/review/diff.patch` (gitignored): `git diff $(git merge-base main HEAD)` (committed and uncommitted work, counted once), plus `git diff --no-index /dev/null <file>` for each untracked new file (exit code 1 is normal there).
- Do not launch a reviewer without an object (Tests for a docs-only change, Documentation when no feature is touched, Determinism & performance when `battle/domain` and `apps/server` are untouched): its aspect is `n/a`.

## 3. Launch the reviewers in parallel

Send the reviewers of [reviewers.md](reviewers.md) in one message, one fresh `reviewer` agent per aspect, each brief composed as `reviewers.md` says. A reviewer that fails or ignores the format is relaunched once; otherwise say so in the report.

## 4. Triage

Verify every remark in the code before deciding. Each remark ends in exactly one pile:

- **Apply**: verified, within the scope of the work, and the fix leaves no choice.
- **Set aside**, with the reason: wrong, pure taste, contrary to a decision already taken (quote it), or about code the work does not touch (note it for the user if it reveals a real defect).
- **Ask the user**, applying nothing:
  - it contradicts `CLAUDE.md`, an ADR, or another reviewer;
  - the fix changes a contract (`docs/contracts.md`), a data format, or the goldens;
  - several fixes are defensible (design choice);
  - it could not be verified.

Ask all questions of a round at once, each with the remark, your recommendation and its reason, and wait for the answers before relaunching. In a delegated stream, "ask" means: list them under "Spec questions" in the PR and take the most conservative option.

## 5. Relaunch or stop

After fixes, rerun the tests and `./gradlew qa` until green. Relaunch fresh reviewers, without their previous scores (a reviewer who sees its old score anchors on it): those under 17, and those a fix concerns (changed code → Conformity, Correctness, Architecture, Simplicity, Comments; a test → Tests; tick-loop or server code → Determinism & performance; a feature page or the code it cites → Documentation).

Stop when every aspect is ≥ 17. Otherwise, when all remaining remarks are set aside, or after 3 rounds:
- interactive: present what blocks (which aspect stays under 17, why) and ask the user to accept the stop or ask for another round;
- delegated: open the PR anyway with the table, each aspect < 17 listed under "Spec questions" (`CLAUDE.md` DoD 7).

## 6. Report

Always in this short format:

```
Review: <N> round(s)
| Aspect | Round 1 | Round 2 |
|---|---|---|
| Conformity | 18 | — |
| Correctness | 15 | 18 |

Applied: <one line per fix, with file>
Set aside: <one line per remark, with reason>
Questions: <one per pending remark, with recommendation>
Proposed commit: type(scope): summary
```

One column per round; `—` = carried over, `n/a` = not applicable.

Commit message rules: ADR 0017. In an interactive session, do not commit or touch the index: the user does. In a delegated stream, commit on the stream branch.
