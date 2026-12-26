package fortlisa.battle.domain.combat

import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World

/** engine.md §5.2: the unit notices [enemy], or has not given it up yet if it is its target and [keepsTarget]. */
internal fun UnitState.perceives(enemy: UnitState, keepsTarget: Boolean): Boolean {
    if (keepsTarget && enemy.id == targetId) return withinLeash(enemy)
    val perception = def.perception
    return perception == null || isAlerted || edge(this, enemy) <= perception.radius
}

private fun UnitState.withinLeash(enemy: UnitState): Boolean {
    val perception = def.perception
    return perception == null || isAlerted || edge(this, enemy) <= perception.leash
}

/** engine.md §5.2: [unit] was struck by an enemy that is still alive and within its leash. */
internal fun World.hasValidAttacker(unit: UnitState): Boolean {
    val attacker = unit.attackerId?.let { unit(it) }
    return attacker != null && attacker.alive && unit.withinLeash(attacker)
}

/** engine.md §5.2: [unit] strikes or is struck, and those of its side near enough to notice are alerted with it. */
internal fun World.raiseAlarm(unit: UnitState) {
    val alarm = unit.def.perception?.alarm ?: return
    if (alarm <= 0.0) return
    for (i in 0 until units.size) {
        val ally = units[i]
        if (ally.team == unit.team && !ally.isAlerted && edge(unit, ally) <= alarm) ally.isAlerted = true
    }
}
