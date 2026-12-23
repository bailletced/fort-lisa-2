---
paths:
  - "battle/**/*.kt"
  - "apps/**/*.kt"
  - "architecture-tests/**/*.kt"
---

Kotlin code of fort-lisa: full conventions in the `conventions` skill (tests: `test-strategy` skill). On every edit:

- A concept absent from `docs/ubiquitous-language.md` is added there before being named in code.
- Prefer `when` and early returns over `else if` chains.
- A variable is named after its type (`contentCatalog: ContentCatalog`, `traceSink: TraceSink`), never a vague word (`data`, `info`, `manager`); a name does not promise more than its type (`unitId`, not `unit`, for an `Int` id).
- No `Impl`, `Manager`, `Helper`, `Util` suffixes; no mock library.
- Comments in English, only for what the code does not say; cite the spec section when implementing one.
- Report dead code you find; do not delete it outside your scope.
