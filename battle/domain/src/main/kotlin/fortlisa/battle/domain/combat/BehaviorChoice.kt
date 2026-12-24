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

    fun choose(world: World, unit: UnitState) {
        forgetLostAttacker(world, unit)
        targetChoice.clear()
        keep(BehaviorKind.HOLD)
        val behaviors = unit.def.behaviors
        for (i in 0 until behaviors.size) if (keepIfValid(world, unit, behaviors[i])) return
    }

    private fun keepIfValid(world: World, unit: UnitState, behavior: BehaviorDef): Boolean = when (behavior) {
        is BehaviorDef.Engage -> keepIfFound(BehaviorKind.ENGAGE, enemyOf(world, unit, behavior.condition))
        is BehaviorDef.Avoid -> keepIfFound(BehaviorKind.AVOID, enemyOf(world, unit, behavior.condition))
        is BehaviorDef.Advance -> hasWayToGo(unit) && keep(BehaviorKind.ADVANCE)
        BehaviorDef.Hold -> keep(BehaviorKind.HOLD)
    }

    private fun keepIfFound(kind: BehaviorKind, enemy: UnitState?): Boolean = enemy != null && keep(kind, enemy)

    /** Always true: the choice is made. */
    private fun keep(kind: BehaviorKind, enemy: UnitState? = null): Boolean {
        this.kind = kind
        this.enemy = enemy
        return true
    }

    private fun enemyOf(world: World, unit: UnitState, condition: EnemyCondition): UnitState? = when (condition) {
        EnemyCondition.ENEMY_PERCEIVED -> targetChoice.choose(world, unit)
        EnemyCondition.ATTACKED -> unit.attackerId?.let { world.unit(it) }
    }

    /** One that is dead, removed or beyond the leash. */
    private fun forgetLostAttacker(world: World, unit: UnitState) {
        val attackerId = unit.attackerId ?: return
        if (!world.isAttackerKept(unit, attackerId)) unit.attackerId = null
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
