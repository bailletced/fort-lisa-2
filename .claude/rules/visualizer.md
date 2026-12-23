---
paths:
  - "visualizer/**"
---

The visualizer only reads traces (`docs/visualizer.md`, format `docs/data-formats.md` §Trace, schema `battle/infra-trace/src/main/resources/trace-v1.schema.json`). It contains no game logic: never recompute targeting, damage or movement. Coordinate conversion per `docs/engine.md` §1 (`rotation.y = −yaw`). TypeScript strict; tests with Vitest; validate fixtures with ajv against the schema. Run `npm run build && npm test` before finishing.
