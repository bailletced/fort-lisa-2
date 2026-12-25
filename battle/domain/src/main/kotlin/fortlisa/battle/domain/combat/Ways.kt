package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.BehaviorKind
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.def.AbilityDef
import fortlisa.battle.domain.def.ChargeParams
import fortlisa.battle.domain.def.PlaceDef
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
private fun footingFor(unit: UnitState, enemy: UnitState, ability: AbilityDef): Footing? =
    if (ability.params.isAtArmsLength) footingToStrike(unit, enemy) else null

/** An enemy on a ladder is struck from its foot, or from the top of the wall once it is too high. */
private fun footingToStrike(unit: UnitState, enemy: UnitState): Footing? = when {
    unit.def.flies || enemy.def.flies -> null
    enemy.elevation < Tuning.BODY_HEIGHT -> Footing.GROUND
    else -> Footing.TOP
}

/** What [place] stands on, for a unit of this type. */
private fun World.footingAt(unit: UnitState, place: PlaceDef): Footing =
    nav.pathsOf(unit.def).grid.footingAt(place.x, place.z)

/** [unit] has nothing left to climb or to go down to be at [place]. */
internal fun World.isAsHighAs(unit: UnitState, place: PlaceDef): Boolean = footingAt(unit, place) == unit.footing

/** engine.md §5.1: a path leads [unit] to [place]. */
internal fun World.canGoTo(unit: UnitState, place: PlaceDef): Boolean =
    nav.pathsOf(unit.def).leads(
        unit.x,
        unit.z,
        nav.goal.set(place.x, place.z, Tuning.ADVANCE_ARRIVED, footingAt(unit, place)),
        unit.footing,
    )

/**
 * [unit] perceives every enemy and can reach them all. When its behavior is HOLD, no enemy is left: it decides at every
 * tick, since that does not last.
 */
internal fun World.seesEveryWay(unit: UnitState): Boolean = unit.def.perception == null && nav.pathsOf(unit.def).isOpen

/** engine.md §8, "Chemin": after each decision, the way to where the unit goes. AVOID runs straight away. */
internal fun World.planRoute(unit: UnitState) {
    val route = unit.route
    val target = if (unit.behavior == BehaviorKind.ENGAGE) livingTargetOf(unit) else null
    val place = if (unit.behavior == BehaviorKind.ADVANCE) unit.destination else null
    when {
        target != null -> {
            val ability = pendingAbility(unit)
            // A charge needs a clear way: the route leads to the target itself.
            val range = if (ability.params is ChargeParams) 0.0 else ability.range
            val distance = arrivalDistance(unit, target, range)
            route.goal.set(target.x, target.z, distance, footingFor(unit, target, ability))
        }

        place != null -> route.goal.set(place.x, place.z, Tuning.ADVANCE_ARRIVED, footingAt(unit, place))

        else -> return route.clear()
    }
    nav.pathsOf(unit.def).plan(route, unit.x, unit.z, unit.footing)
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
    val isHighEnough = !ability.params.isAtArmsLength || unit.isAtArmsLengthInHeight(target)
    return unit.footing != Footing.LADDER && isHighEnough && edge(unit, target) <= ability.range
}

/** Nothing stops [unit] on the straight line to [target]. */
internal fun World.hasClearWay(unit: UnitState, target: UnitState): Boolean =
    nav.pathsOf(unit.def).isWayClear(unit.x, unit.z, target.x, target.z, unit.footing)

/** Between centres. */
private fun arrivalDistance(unit: UnitState, enemy: UnitState, range: Double): Double =
    unit.def.radius + range + enemy.def.radius

private fun pendingAbility(unit: UnitState): AbilityDef =
    unit.def.abilities[checkNotNull(unit.pendingAbility) { "unit ${unit.id} engages without ability" }]

/** Of the abilities that strike at arm's length, or of the others. A charge needs a clear way: it only reaches contact. */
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
