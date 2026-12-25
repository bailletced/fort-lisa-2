package fortlisa.battle.domain.combat

import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World

/** engine.md §5.2: the unit notices [enemy], or has not given it up yet if it is its target and [keepsTarget]. */
internal fun UnitState.perceives(enemy: UnitState, keepsTarget: Boolean): Boolean {
    if (keepsTarget && enemy.id == targetId) return withinLeash(enemy)
    val perception = def.perception
    return perception == null || edge(this, enemy) <= perception.radius
}

private fun UnitState.withinLeash(enemy: UnitState): Boolean {
    val perception = def.perception
    return perception == null || edge(this, enemy) <= perception.leash
}

/** engine.md §5.2: [unit] was struck by an enemy that is still alive and within its leash. */
internal fun World.hasValidAttacker(unit: UnitState): Boolean {
    val attacker = unit.attackerId?.let { unit(it) }
    return attacker != null && attacker.alive && unit.withinLeash(attacker)
}
