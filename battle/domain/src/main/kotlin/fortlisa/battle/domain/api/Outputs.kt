package fortlisa.battle.domain.api

import fortlisa.battle.domain.def.PlaceDef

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
    /** Those of the waves still alive: the lurkers of a dwelling do not count. */
    val enemies: Int,
    /** Before the next wave; null before the battle, while attackers live, or when no wave is left. */
    val restTicks: Int?,
    /** The current one; null until the first. */
    val order: ArmyOrder?,
    /** In the order the players joined. */
    val heroes: List<HeroView>,
    /** Null for a siege that starts at once. */
    val dwelling: DwellingView?,
    val blazes: List<BlazeView> = emptyList(),
)

/** The front of a fire that runs along the ground (engine.md §6.6). */
data class BlazeView(
    val ownerId: Int,
    val x: Double,
    val y: Double,
    val z: Double,
    val dirX: Double,
    val dirZ: Double,
    val width: Double,
)

/** Where the escort of the light is at (engine.md §12). */
data class DwellingView(
    /** The unit; null once it is lost. */
    val lightId: Int?,
    val isLightSet: Boolean,
    /** A living hero is near it, or nobody plays: until then, it waits. */
    val isLightFollowed: Boolean,
    /** Of the whole team. */
    val shards: Int,
    /** Where the hidden ones not found yet lie. */
    val shardsLeft: List<PlaceDef>,
    /** Ids, in the order they were raised. */
    val raisedRuins: List<String>,
)

/** What [Interact] would do now. */
data class AtHand(
    val action: HandAction,
    /** As in [Interacted]. */
    val subject: String?,
    /** False if it would fail: no shard, or someone where a wall would rise. */
    val isReady: Boolean,
)

data class HeroView(
    val playerId: Int,
    /** Null until it first appears, and while it is fallen. */
    val unitId: Int?,
    /** Before a fallen hero comes back; 0 otherwise. */
    val respawnTicks: Int,
    /** In the order of its abilities; empty while it is fallen. */
    val cooldowns: List<Int>,
    /** Null when nothing is within reach. */
    val atHand: AtHand? = null,
    /** Index of the ability that replaces its basic blow; null until it finds one. */
    val weapon: Int? = null,
    /** In the order received. */
    val gifts: List<Gift> = emptyList(),
    /** The gifts to choose from, one per altar; empty without an offer. */
    val offer: List<Gift> = emptyList(),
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
