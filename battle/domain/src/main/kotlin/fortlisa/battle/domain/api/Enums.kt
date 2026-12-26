package fortlisa.battle.domain.api

// contracts.md C1. JSON/YAML names are the lowercase enum names.
enum class Team { RED, BLUE }
enum class MatchPhase { DEPLOY, BATTLE, ENDED }

/** Where a unit is in its action; [BehaviorKind] says why (ADR 0024). */
enum class UnitStateKind { IDLE, MOVING, WINDUP, RECOVER, KNOCKED_BACK, DEAD, CHARGING }

/** What a unit wants (engine.md §5.1). FLEE is forced by fear; the others come from the unit's list. */
enum class BehaviorKind { ENGAGE, FLEE, AVOID, ADVANCE, HOLD }

enum class DamageType { HACK, PIERCE, CRUSH }

/** Closed set: declaration order is the iteration order of engine.md §5.2 and §7. */
enum class UnitTag { INFANTRY, RANGED, LARGE }

/** A draw is `winner == null`. */
enum class EndReason { ELIMINATION, TIMEOUT, OBJECTIVE }

/** What a hero orders its army: come to me, hold where I stand, march on the enemy base (engine.md §11). */
enum class ArmyOrder { RALLY, STAND, ASSAULT }

/** What a hero may receive before a wave; each changes all its blows, and those of the army (engine.md §12). */
enum class Gift { COURAGE, JUSTICE, PATIENCE }

/** What a gift does to an enemy (engine.md §12): it suffers more, is struck by an arc, slows down or cannot move. */
enum class Affliction { MARKED, SHOCKED, SLOWED, FROZEN }

/** What the hands of a hero can do; the first one within reach wins (engine.md §12). */
enum class HandAction { CHOOSE_GIFT, TAKE_SHARD, TAKE_WEAPON, RAISE_RUIN }
