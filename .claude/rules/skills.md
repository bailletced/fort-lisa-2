---
paths:
  - ".claude/skills/**"
  - ".claude/agents/**"
  - ".claude/rules/**"
---

Agent instructions are in English, short, and point to the normative docs instead of repeating them (a fact lives in one place). When a skill gets an `evals/` folder (skill-creator format: `prompt.md`, `case.yaml`, `graders/`, `files/`), rerun its cases after every change before presenting it as done; these are billed model runs: ask first. A changed behaviour gets a case or a grader criterion.
