---
paths:
  - "battle/domain/**"
---

You are in the deterministic engine. Before writing:

- Forbidden APIs: `docs/engine.md` §3.2 (math via `EngineMath`, randomness via `world.rng`, no clock, no I/O, no threads, no `HashMap`/`HashSet` at all, no dependency outside the stdlib). detekt and Konsist enforce it: never suppress them.
- Iterate units and projectiles by ascending id; state changes only through `World.fire`, behavior changes only through `World.adopt`.
- Every tunable number goes to `Tuning` under its engine.md name.
- `api/`, `def/`, `core/` are contracts: change them only in a `contract:` PR (`docs/contracts.md`).
- Any change of behaviour or of the hash layout diverges the goldens: regenerate only per `docs/test-strategy.md` §Goldens.
- Hot loop (phases 2–8): no per-unit-per-tick allocation.
