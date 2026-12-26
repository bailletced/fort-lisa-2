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
    /** Null outside a siege. */
    val siege: SiegeView? = null,
)

/** What the players of a siege are shown (engine.md §11). */
data class SiegeView(
    /** Waves that have arrived, out of [waveCount]. */
    val wave: Int,
    val waveCount: Int,
    /** Before the next wave; null before the battle, while attackers live, or when no wave is left. */
    val restTicks: Int?,
    /** The current one; null until the first. */
    val order: ArmyOrder?,
    /** In the order the players joined. */
    val heroes: List<HeroView>,
)

data class HeroView(
    val playerId: Int,
    /** Null until it first appears, and while it is fallen. */
    val unitId: Int?,
    /** Before a fallen hero comes back; 0 otherwise. */
    val respawnTicks: Int,
    /** In the order of its abilities; empty while it is fallen. */
    val cooldowns: List<Int>,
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
