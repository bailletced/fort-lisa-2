package fortlisa.battle.domain.combat

import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World

/** engine.md §5.2: the unit notices [enemy], or has not given it up yet if it is its target. */
internal fun UnitState.perceives(enemy: UnitState): Boolean {
    val perception = def.perception
    return perception == null ||
        edge(this, enemy) <= if (enemy.id == targetId) perception.leash else perception.radius
}

/** engine.md §5.2: near enough for the unit to keep dealing with an [enemy] it knows. */
internal fun UnitState.withinLeash(enemy: UnitState): Boolean {
    val perception = def.perception
    return perception == null || edge(this, enemy) <= perception.leash
}

/** engine.md §5.2: the attacker of [unit] is still alive and within its leash. */
internal fun World.isAttackerKept(unit: UnitState, attackerId: Int): Boolean {
    val attacker = unit(attackerId)
    return attacker != null && attacker.alive && unit.withinLeash(attacker)
}
