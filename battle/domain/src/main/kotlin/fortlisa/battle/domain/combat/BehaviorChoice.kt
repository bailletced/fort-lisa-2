package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.BehaviorKind
import fortlisa.battle.domain.api.ScoredId
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.def.BehaviorDef
import fortlisa.battle.domain.def.EnemyCondition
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

    // The enemy perceived is searched at most once per decision, however many conditions ask for it.
    private var searched = false
    private var perceived: UnitState? = null

    fun choose(world: World, unit: UnitState) {
        searched = false
        targetChoice.clear()
        kind = BehaviorKind.HOLD
        enemy = null
        val behaviors = unit.def.behaviors
        for (i in 0 until behaviors.size) if (isValid(world, unit, behaviors[i])) return
    }

    /** Sets [kind] and [enemy] if [behavior] is valid. */
    private fun isValid(world: World, unit: UnitState, behavior: BehaviorDef): Boolean = when (behavior) {
        is BehaviorDef.Engage -> isAbout(enemyOf(world, unit, behavior.condition), BehaviorKind.ENGAGE)
        is BehaviorDef.Avoid -> isAbout(enemyOf(world, unit, behavior.condition), BehaviorKind.AVOID)
        is BehaviorDef.Advance -> hasWayToGo(unit).also { if (it) kind = BehaviorKind.ADVANCE }
        BehaviorDef.Hold -> true
    }

    private fun isAbout(found: UnitState?, behavior: BehaviorKind): Boolean {
        if (found == null) return false
        kind = behavior
        enemy = found
        return true
    }

    private fun enemyOf(world: World, unit: UnitState, condition: EnemyCondition): UnitState? = when (condition) {
        EnemyCondition.ENEMY_PERCEIVED -> {
            if (!searched) perceived = targetChoice.choose(world, unit)
            searched = true
            perceived
        }

        EnemyCondition.ATTACKED -> attackerOf(world, unit)
    }

    /** Forgets an attacker that is dead or beyond the leash. */
    private fun attackerOf(world: World, unit: UnitState): UnitState? {
        val attacker = unit.attackerId?.let { world.unit(it) }?.takeIf { it.alive && unit.withinLeash(it) }
        if (attacker == null) unit.attackerId = null
        return attacker
    }

    /** Not arrived yet; two distances, so that a unit pushed by its allies does not hesitate. */
    private fun hasWayToGo(unit: UnitState): Boolean {
        val place = checkNotNull(unit.destination) { "unit ${unit.id} advances to no place" }
        val dx = place.x - unit.x
        val dz = place.z - unit.z
        val near = if (unit.chosenBehavior == BehaviorKind.HOLD) Tuning.ADVANCE_AGAIN else Tuning.ADVANCE_ARRIVED
        return EngineMath.sqrt(dx * dx + dz * dz) > near
    }
}
