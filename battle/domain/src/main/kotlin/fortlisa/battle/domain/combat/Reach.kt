package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.BehaviorKind
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.def.AbilityDef
import fortlisa.battle.domain.def.ChargeParams
import fortlisa.battle.domain.def.HeightRange
import fortlisa.battle.domain.nav.Goal

/** engine.md §5.1: a path leads [unit] to where one of its abilities reaches [enemy]. */
internal fun World.canApproach(unit: UnitState, enemy: UnitState): Boolean {
    val abilities = unit.def.abilities
    for (i in 0 until abilities.size) {
        // A charge needs a clear way: it counts for a contact only.
        val range = if (abilities[i].params is ChargeParams) 0.0 else abilities[i].range
        if (canReach(unit, enemy, abilities[i], range)) return true
    }
    return false
}

/** A path leads [unit] to where [ability] reaches [enemy], from [range] blocks. */
internal fun World.canReach(
    unit: UnitState,
    enemy: UnitState,
    ability: AbilityDef,
    range: Double = ability.range,
): Boolean {
    if (!ability.canHit(enemy)) return false
    val goal = nav.goal.set(enemy.x, enemy.z, arrivalDistance(unit, enemy, range)).inReach(unit, enemy, ability)
    return nav.pathsOf(unit.def).leads(unit.x, unit.z, goal, unit.footing)
}

/**
 * Where [unit] must stand to use [ability] on [enemy]. An enemy on a ladder is awaited at its top, unless a blow
 * reaches it from the ground. Two units on ladders both go to the top: each following the other's height, they would
 * turn round forever.
 */
internal fun Goal.inReach(unit: UnitState, enemy: UnitState, ability: AbilityDef): Goal {
    val heightRange = ability.heightRange
    if (heightRange == HeightRange.UNLIMITED) return this
    val inTheAir = enemy.def.altitude - unit.def.altitude
    val fromTheGround = enemy.elevation + inTheAir
    val isOutOfReach = fromTheGround > heightRange.up || -fromTheGround > heightRange.down
    val waitsOnTop = enemy.footing.isLadder && (unit.footing.isLadder || isOutOfReach)
    val height = inTheAir + if (waitsOnTop) enemy.footing.height else enemy.elevation
    return between(height - heightRange.up, height + heightRange.down)
}

/** engine.md §5.3: [target] is neither too high nor too low for [ability], nor in the air if only shots reach there. */
internal fun reachesInHeight(unit: UnitState, target: UnitState, ability: AbilityDef): Boolean {
    val above = target.height - unit.height
    return ability.canHit(target) && above <= ability.heightRange.up && -above <= ability.heightRange.down
}

private fun AbilityDef.canHit(target: UnitState): Boolean = params.hitsFlyingUnits || !target.def.flies

/** The unit attacks a living target, within the range of its pending ability and, for a charge, in a clear line. */
internal fun World.isInRange(unit: UnitState): Boolean {
    val abilityIndex = unit.pendingAbility
    val target = livingTargetOf(unit)
    if (unit.behavior != BehaviorKind.ENGAGE || abilityIndex == null || target == null) return false
    val ability = unit.def.abilities[abilityIndex]
    return reaches(unit, target, ability) && (ability.params !is ChargeParams || hasClearWay(unit, target))
}

/** [target] is within the range of [ability], and in height too. Nobody attacks from the middle of a ladder. */
internal fun reaches(unit: UnitState, target: UnitState, ability: AbilityDef): Boolean =
    !unit.footing.isLadder && reachesInHeight(unit, target, ability) && edge(unit, target) <= ability.range

/** Nothing stops [unit] on the straight line to [target]. */
internal fun World.hasClearWay(unit: UnitState, target: UnitState): Boolean =
    nav.pathsOf(unit.def).isWayClear(unit.x, unit.z, target.x, target.z, unit.footing)

/** Between centres. */
internal fun arrivalDistance(unit: UnitState, enemy: UnitState, range: Double): Double =
    unit.def.radius + range + enemy.def.radius
