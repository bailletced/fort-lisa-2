package fortlisa.battle.domain.combat

import fortlisa.battle.domain.core.UnitState

/** engine.md §5.2: the unit notices [enemy], or has not given it up yet if it is its target. */
internal fun UnitState.perceives(enemy: UnitState): Boolean =
    if (enemy.id == targetId) withinLeash(enemy) else isWithin(def.perception?.radius, enemy)

/** engine.md §5.2: near enough for the unit to keep dealing with an [enemy] it knows. */
internal fun UnitState.withinLeash(enemy: UnitState): Boolean = isWithin(def.perception?.leash, enemy)

/** Always true without a [distance]: the unit perceives the whole arena. */
private fun UnitState.isWithin(distance: Double?, enemy: UnitState): Boolean =
    distance == null || edge(this, enemy) <= distance
