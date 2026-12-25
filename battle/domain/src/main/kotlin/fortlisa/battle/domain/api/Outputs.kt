package fortlisa.battle.domain.api

/** rule = simple name of the rule class that failed (engine.md §4). */
class InvalidMatchDefinition(val rule: String, message: String) : RuntimeException(message)

data class MatchResult(val winner: Team?, val endTick: Int, val reason: EndReason)

/** A fresh object, with fresh lists, every tick: consumers may keep it. */
data class TickOutput(
    val tick: Int,
    val phase: MatchPhase,
    /** Sorted by id; includes DEAD units until their removal. */
    val units: List<UnitView>,
    /** Sorted by id. */
    val projectiles: List<ProjectileView>,
    /** Emission order (engine.md §2). */
    val events: List<BattleEvent>,
    val stateHash: Long,
    /** Non-null iff Match(debug = true). */
    val debug: DebugInfo?,
)

data class UnitView(
    val id: Int,
    val team: Team,
    val type: String,
    val x: Double,
    val y: Double,
    val z: Double,
    val yaw: Double,
    val state: UnitStateKind,
    val hp: Double,
    val maxHp: Double,
    val targetId: Int?,
    val animation: String,
    val animationStartTick: Int,
    val behavior: BehaviorKind,
)

data class ProjectileView(val id: Int, val ownerId: Int, val targetId: Int, val x: Double, val y: Double, val z: Double)
