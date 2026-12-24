package fortlisa.battle.domain.api

// contracts.md C1. JSON/YAML names are the lowercase enum names.
enum class Team { RED, BLUE }
enum class MatchPhase { DEPLOY, BATTLE, ENDED }
enum class UnitStateKind { IDLE, APPROACH, WINDUP, RECOVER, KNOCKED_BACK, DEAD, CHARGING, FLEEING }
enum class DamageType { HACK, PIERCE, CRUSH }

/** Closed set: declaration order is the iteration order of engine.md §5.2 and §7. */
enum class UnitTag { INFANTRY, RANGED, LARGE }

/** A draw is `winner == null`. */
enum class EndReason { ELIMINATION, TIMEOUT }
