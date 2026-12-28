package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.ArmyOrder
import fortlisa.battle.domain.api.BehaviorKind
import fortlisa.battle.domain.api.ScoredId
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.def.BehaviorDef
import fortlisa.battle.domain.def.EnemyCondition
import fortlisa.battle.domain.def.SiegeDef
import fortlisa.battle.domain.math.EngineMath
import fortlisa.battle.domain.tuning.Tuning

/** engine.md §5.1: the first valid behavior of the unit's list, and the enemy it is about. */
internal class BehaviorChoice {
    private val targetChoice = TargetChoice()

    /** Set by [choose]. HOLD when no behavior of the list is valid. */
    var kind = BehaviorKind.HOLD
        private set

    /** Set by [choose]: the enemy to attack or to run from; null for the other behaviors. */
    var enemy: UnitState? = null
        private set

    /** Debug only: the enemies compared by the last [choose]. */
    val topCandidates: List<ScoredId> get() = targetChoice.topCandidates

    fun choose(world: World, unit: UnitState) {
        forgetLostAttacker(world, unit)
        targetChoice.clear()
        keep(BehaviorKind.HOLD)
        val behaviors = unit.def.behaviors
        for (i in 0 until behaviors.size) if (keepIfValid(world, unit, behaviors[i])) return
    }

    /** True if [behavior] is valid: the choice is then made. */
    private fun keepIfValid(world: World, unit: UnitState, behavior: BehaviorDef): Boolean = when (behavior) {
        is BehaviorDef.Engage -> keepIfEnemy(world, unit, BehaviorKind.ENGAGE, behavior.condition)
        is BehaviorDef.Avoid -> keepIfEnemy(world, unit, BehaviorKind.AVOID, behavior.condition)
        is BehaviorDef.Advance -> advance(world, unit, Tuning.ADVANCE_ARRIVED, Tuning.ADVANCE_AGAIN)
        is BehaviorDef.Lead -> lead(world, unit)
        BehaviorDef.Obey -> obey(world, unit)
        BehaviorDef.Hold -> keep(BehaviorKind.HOLD)
    }

    /**
     * engine.md §11. The army comes or stands whoever is on its way: that is how a player pulls it out of a fight. In
     * an assault, it attacks who it meets.
     */
    private fun obey(world: World, unit: UnitState): Boolean {
        val siege = world.siege
        val place = siege?.orderPlace?.takeIf { unit.team == SiegeDef.DEFENDERS } ?: return false
        unit.destination = place
        val attacks = siege.order == ArmyOrder.ASSAULT &&
            keepIfEnemy(world, unit, BehaviorKind.ENGAGE, EnemyCondition.ENEMY_PERCEIVED)
        return attacks || advance(world, unit, Tuning.ORDER_ARRIVED, Tuning.ORDER_AGAIN)
    }

    /**
     * engine.md §12: it waits for its followers, and stays with them while they fight. One distance, not
     * two: having waited just short of its place, it must still reach it, or the light would never be set.
     */
    private fun lead(world: World, unit: UnitState): Boolean {
        val isThreatened = targetChoice.choose(world, unit, keepsTarget = false, approaches = false) != null
        return !isThreatened && world.isFollowed(unit) &&
            advance(world, unit, Tuning.ADVANCE_ARRIVED, Tuning.ADVANCE_ARRIVED)
    }

    private fun advance(world: World, unit: UnitState, arrived: Double, again: Double): Boolean =
        hasWayToGo(world, unit, arrived, again) && keep(BehaviorKind.ADVANCE)

    private fun keepIfEnemy(world: World, unit: UnitState, kind: BehaviorKind, condition: EnemyCondition): Boolean {
        val enemy = when (condition) {
            EnemyCondition.ENEMY_PERCEIVED -> perceivedEnemy(world, unit, kind)
            EnemyCondition.ATTACKED -> attacker(world, unit, kind)
            EnemyCondition.BANNER -> world.bannerAgainst(unit)?.takeIf { it.canBeMet(world, unit, kind) }
        }
        return enemy != null && keep(kind, enemy)
    }

    /** Always true: the choice is made. */
    private fun keep(kind: BehaviorKind, enemy: UnitState? = null): Boolean {
        this.kind = kind
        this.enemy = enemy
        return true
    }

    /** Only ENGAGE needs a way to the enemy. A target chosen by another behavior may be unnoticed: no leash for it. */
    private fun perceivedEnemy(world: World, unit: UnitState, kind: BehaviorKind): UnitState? = targetChoice.choose(
        world,
        unit,
        keepsTarget = unit.chosenBehavior == kind,
        approaches = kind == BehaviorKind.ENGAGE,
    )

    private fun attacker(world: World, unit: UnitState, kind: BehaviorKind): UnitState? = unit.attackerId
        ?.let { world.unit(it) }
        ?.takeIf { it.canBeMet(world, unit, kind) }

    /** At every decision, even if no condition reads it: otherwise an attacker that comes back would still count. */
    private fun forgetLostAttacker(world: World, unit: UnitState) {
        if (!world.hasValidAttacker(unit)) unit.attackerId = null
    }

    /** Two distances, so that a unit does not hesitate when its allies push it or when it leaves to fight. */
    private fun hasWayToGo(world: World, unit: UnitState, arrived: Double, again: Double): Boolean {
        val place = checkNotNull(unit.destination) { "unit ${unit.id} advances to no place" }
        val dx = place.x - unit.x
        val dz = place.z - unit.z
        val near = if (unit.chosenBehavior == BehaviorKind.ADVANCE) arrived else again
        val isThere = EngineMath.sqrt(dx * dx + dz * dz) <= near && world.hasFootingOf(unit, place)
        return !isThere && world.canGoTo(unit, place)
    }
}

/** Wherever it is: who hunts it knows the way. */
private fun World.bannerAgainst(unit: UnitState): UnitState? =
    units.firstOrNull { it.isBanner && it.alive && it.team != unit.team }

private fun UnitState.canBeMet(world: World, unit: UnitState, kind: BehaviorKind): Boolean =
    kind != BehaviorKind.ENGAGE || world.canApproach(unit, this)
