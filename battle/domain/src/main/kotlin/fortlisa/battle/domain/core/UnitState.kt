package fortlisa.battle.domain.core

import fortlisa.battle.domain.api.BehaviorKind
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.def.PerceptionDef
import fortlisa.battle.domain.def.PlaceDef
import fortlisa.battle.domain.def.UnitDef
import fortlisa.battle.domain.math.EngineMath
import fortlisa.battle.domain.nav.Footing
import fortlisa.battle.domain.nav.Route
import fortlisa.battle.domain.tuning.Tuning

/** Mutable state of one unit. Initial values are those of engine.md §4; WorldFactory sets the position. */
class UnitState(
    val id: Int,
    val team: Team,
    val def: UnitDef,
    /** Where its `advance` leads, or the order it obeys; null without either. */
    var destination: PlaceDef? = null,
    /** The player who controls it: it then decides nothing by itself (engine.md §11). */
    val hero: Hero? = null,
    /** What the siege defends: neither a push, a knockback nor terror moves it (engine.md §11). */
    val isBanner: Boolean = false,
) {
    var x: Double = 0.0
    var z: Double = 0.0
    var y: Double = 0.0

    /** What it stands on; the GROUND in the air too (engine.md §8, "Hauteur"). */
    var footing: Footing = Footing.GROUND

    /** Blocks climbed: 0 at the foot of a wall, its height on its top. Neither altitude nor swimming depth counts. */
    var elevation: Double = 0.0

    /** Its centre is in the cell of a ladder, at any height. */
    var isAtALadder: Boolean = false
    var isInWater: Boolean = false
    var yaw: Double = 0.0
    var vx: Double = 0.0
    var vz: Double = 0.0
    var hp: Double = def.hp
    var state: UnitStateKind = UnitStateKind.IDLE
    var stateTicks: Int = 0

    /** Changed by World.adopt. */
    var behavior: BehaviorKind = BehaviorKind.HOLD

    /** The last choice from its list, resumed after a flight, a knockback or a recovery (engine.md §5.4). */
    var chosenBehavior: BehaviorKind = BehaviorKind.HOLD

    /** The enemy that ENGAGE attacks or AVOID runs from. */
    var targetId: Int? = null

    /** The first enemy that struck it, until a decision or a blow finds it dead or beyond the leash (§5.2, §7). */
    var attackerId: Int? = null

    /** Index in def.abilities. */
    var pendingAbility: Int? = null
    val cooldowns: IntArray = IntArray(def.abilities.size)
    var knockback: KnockbackMotion? = null

    /** Non-null iff CHARGING. */
    var charge: ChargeMotion? = null

    /** Non-null while frightened: the unit flees, or is KNOCKED_BACK and will flee after landing. */
    var fear: Fear? = null

    /** It perceives the whole arena, whatever its perception (engine.md §5.2). */
    var isAlerted: Boolean = false

    /** Null when it perceives the whole arena, by nature or once alerted. */
    val limitedPerception: PerceptionDef? get() = def.perception.takeUnless { isAlerted }

    /** Ticks during which it still suffers more from every blow; 0 when it is not marked (engine.md §12). */
    var markedTicks: Int = 0

    /** Ticks during which it still walks slowly; 0 when nothing slows it (engine.md §12). */
    var slowedTicks: Int = 0

    /** Mutated in place: no allocation per tick. */
    val intent: MovementIntent = MovementIntent()

    /**
     * The cells to go through (engine.md §8). Not hashed: it follows from past states, and a difference shows later, in
     * the positions.
     */
    val route: Route = Route()

    var animation: String = def.animations.idle
    var animationStartTick: Int = 0

    /** sourceId of the hit that took hp to ≤ 0. */
    var killerId: Int? = null
    val alive: Boolean get() = hp > 0.0

    /** Blocks per second. */
    val speed: Double get() = if (slowedTicks > 0) def.speed * Tuning.SLOW_FACTOR else def.speed

    /** Of its feet above the ground, in blocks: what the reach of an ability is measured from (engine.md §5.3). */
    val height: Double get() = elevation + def.altitude

    /** Their bodies are at the same height. A flying unit only meets another. */
    fun isLevelWith(other: UnitState): Boolean =
        def.flies == other.def.flies && EngineMath.abs(elevation - other.elevation) < Tuning.BODY_HEIGHT

    /** In range of the enemy it attacks, between two blows: MOVING, but it stays there. */
    val waitsInRange: Boolean get() = behavior == BehaviorKind.ENGAGE && intent.facesTarget

    /**
     * They push each other, except two allies at a ladder while one is on its way: in a single cell, one going up and
     * one coming down would block each other forever (engine.md §8, "Hauteur"). For the same reason, one that gives way
     * there lets pass who goes first. A hero goes through its allies.
     */
    fun pushes(other: UnitState): Boolean = isLevelWith(other) && !(team == other.team && letsPass(other))

    private fun letsPass(other: UnitState): Boolean =
        hero != null || other.hero != null || isCrossing(other) || givesWay(other) || other.givesWay(this)

    private fun isCrossing(other: UnitState): Boolean =
        (isAtALadder || other.isAtALadder) && (isOnItsWay || other.isOnItsWay)

    private fun givesWay(other: UnitState): Boolean =
        intent.givesWayAtALadder && other.isOnItsWay && !other.intent.givesWayAtALadder

    /** Terror does not take it away from its post, or from its player (engine.md §6.5). */
    val isFearless: Boolean get() = hero != null || isBanner

    private val isOnItsWay: Boolean get() = state == UnitStateKind.MOVING && !waitsInRange
}

/** A straight run (engine.md §6.4): [hitIds] are the enemies already struck, each only once per charge. */
class ChargeMotion(val dirX: Double, val dirZ: Double, val perTick: Double, val totalTicks: Int) {
    var elapsed: Int = 0
    val hitIds: MutableList<Int> = ArrayList()
}

/** What a unit flees from (engine.md §6.5): the last known position of the source, kept if it dies. */
class Fear(val sourceId: Int, var x: Double, var z: Double, var ticksRemaining: Int)

data class KnockbackMotion(
    val dirX: Double,
    val dirZ: Double,
    val perTick: Double,
    val height: Double,
    val totalTicks: Int,
    var elapsed: Int,
    /** It holds its target in ice: nothing else throws it meanwhile (engine.md §12). */
    val isFreeze: Boolean = false,
)
