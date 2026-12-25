package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.BehaviorKind
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.def.AbilityDef
import fortlisa.battle.domain.def.ChargeParams
import fortlisa.battle.domain.def.UnitDef
import fortlisa.battle.domain.nav.Footing
import fortlisa.battle.domain.tuning.Tuning

/** engine.md §5.1: a path leads [unit] to where one of its abilities reaches [enemy]. */
internal fun World.canApproach(unit: UnitState, enemy: UnitState): Boolean =
    canReach(unit, enemy, largestRange(unit.def, atArmsLength = false), footing = null) ||
        canReach(unit, enemy, largestRange(unit.def, atArmsLength = true), footingToStrike(unit, enemy))

/** A path leads [unit] to where [ability] reaches [enemy]. */
internal fun World.canReach(unit: UnitState, enemy: UnitState, ability: AbilityDef): Boolean =
    canReach(unit, enemy, ability.range, footingFor(unit, enemy, ability))

private fun World.canReach(unit: UnitState, enemy: UnitState, range: Double, footing: Footing?): Boolean {
    if (range == NO_RANGE) return false
    val goal = nav.goal.set(enemy.x, enemy.z, arrivalDistance(unit, enemy, range), footing)
    return nav.pathsOf(unit.def).leads(unit.x, unit.z, goal, unit.footing)
}

/** What [unit] must stand on to use [ability] on [enemy]; null if it does not matter. */
internal fun World.footingFor(unit: UnitState, enemy: UnitState, ability: AbilityDef): Footing? =
    if (ability.params.isAtArmsLength) footingToStrike(unit, enemy) else null

/**
 * Where a blow reaches the height of [enemy], who may be on a ladder: from both ends of it if the wall is low. Two
 * units on ladders both go to the top: each following the other's height, they would turn round forever.
 */
private fun World.footingToStrike(unit: UnitState, enemy: UnitState): Footing? {
    val fromGround = enemy.elevation < Tuning.BODY_HEIGHT
    val fromTop = definition.arena.borderHeight - enemy.elevation < Tuning.BODY_HEIGHT
    val bothClimb = unit.footing == Footing.LADDER && enemy.footing == Footing.LADDER
    return when {
        unit.def.flies || enemy.def.flies || (fromGround && fromTop) -> null
        bothClimb -> Footing.TOP
        fromGround -> Footing.GROUND
        else -> Footing.TOP
    }
}

/** The unit attacks a living target, within the range of its pending ability and, for a charge, in a clear line. */
internal fun World.isInRange(unit: UnitState): Boolean {
    val abilityIndex = unit.pendingAbility
    val target = livingTargetOf(unit)
    if (unit.behavior != BehaviorKind.ENGAGE || abilityIndex == null || target == null) return false
    val ability = unit.def.abilities[abilityIndex]
    return reaches(unit, target, ability) && (ability.params !is ChargeParams || hasClearWay(unit, target))
}

/** [target] is within the range of [ability], and in height too. Nobody attacks from the middle of a ladder. */
internal fun reaches(unit: UnitState, target: UnitState, ability: AbilityDef): Boolean {
    val isWithinHeight = !ability.params.isAtArmsLength || unit.isAtArmsLengthInHeight(target)
    return unit.footing != Footing.LADDER && isWithinHeight && edge(unit, target) <= ability.range
}

/** Nothing stops [unit] on the straight line to [target]. */
internal fun World.hasClearWay(unit: UnitState, target: UnitState): Boolean =
    nav.pathsOf(unit.def).isWayClear(unit.x, unit.z, target.x, target.z, unit.footing)

/** Between centres. */
internal fun arrivalDistance(unit: UnitState, enemy: UnitState, range: Double): Double =
    unit.def.radius + range + enemy.def.radius

/** Of the abilities at arm's length, or of the others. A charge needs a clear way: it counts for a contact only. */
private fun largestRange(unitDef: UnitDef, atArmsLength: Boolean): Double {
    var largest = NO_RANGE
    for (i in 0 until unitDef.abilities.size) {
        val ability = unitDef.abilities[i]
        if (ability.params.isAtArmsLength != atArmsLength) continue
        largest = maxOf(largest, if (ability.params is ChargeParams) 0.0 else ability.range)
    }
    return largest
}

/** No ability of this sort. */
private const val NO_RANGE = -1.0
