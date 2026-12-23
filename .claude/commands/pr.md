---
allowed-tools: Bash(git:*), Bash(gh:*)
disable-model-invocation: true
---

# /pr — open the pull request of the current branch

1. Refuse on `main`. Check `./gradlew check` was green in this session (rerun if unsure).
2. Push the branch (`git push -u origin HEAD`).
3. `gh pr create` with title = Conventional Commit summary (ADR 0017) — on a `contract/<slug>` or `build/<slug>` branch, `contract: …` or `build: …` (`CLAUDE.md` §Workflow) — and this body:

```
## Stream / scope
<stream row or feature, file scope respected: yes/no>

## What changed
<bullets>

## Spec sections implemented
<engine.md §…, data-formats.md §…>

## Tests
<named tests added/changed, levels; PIT score if domain/application touched>

## Review
<auto-review table>

## Spec questions
<ambiguities and the reading chosen, or "none">

## Goldens
<regenerated? which, first diverging tick, reason — or "untouched">
```

Never merge.
