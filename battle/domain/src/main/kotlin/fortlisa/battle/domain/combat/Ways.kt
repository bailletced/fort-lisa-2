package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.BehaviorKind
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.def.ChargeParams
import fortlisa.battle.domain.def.PlaceDef
import fortlisa.battle.domain.def.UnitDef
import fortlisa.battle.domain.tuning.Tuning

/** engine.md §5.1: a path leads [unit] to where one of its abilities reaches [enemy]. */
internal fun World.canApproach(unit: UnitState, enemy: UnitState): Boolean =
    canReach(unit, enemy, largestRange(unit.def))

/** A path leads [unit] to where [enemy] is within [range], edge to edge. */
internal fun World.canReach(unit: UnitState, enemy: UnitState, range: Double): Boolean =
    nav.pathsOf(unit.def).leads(unit.x, unit.z, enemy.x, enemy.z, arrivalDistance(unit, enemy, range))

/** engine.md §5.1: a path leads [unit] to [place]. */
internal fun World.canGoTo(unit: UnitState, place: PlaceDef): Boolean =
    nav.pathsOf(unit.def).leads(unit.x, unit.z, place.x, place.z, Tuning.ADVANCE_ARRIVED)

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
        target != null -> route.headTo(target.x, target.z, arrivalDistance(unit, target, pendingRange(unit)))
        place != null -> route.headTo(place.x, place.z, Tuning.ADVANCE_ARRIVED)
        else -> return route.clear()
    }
    nav.pathsOf(unit.def).plan(route, unit.x, unit.z)
}

/** The unit attacks a living target, within the range of its pending ability and, for a charge, in a clear line. */
internal fun World.isInRange(unit: UnitState): Boolean {
    val abilityIndex = unit.pendingAbility
    val target = livingTargetOf(unit)
    if (unit.behavior != BehaviorKind.ENGAGE || abilityIndex == null || target == null) return false
    val ability = unit.def.abilities[abilityIndex]
    return edge(unit, target) <= ability.range && (ability.params !is ChargeParams || hasClearWay(unit, target))
}

/** Nothing stops [unit] on the straight line to [target]. */
internal fun World.hasClearWay(unit: UnitState, target: UnitState): Boolean =
    nav.pathsOf(unit.def).isWayClear(unit.x, unit.z, target.x, target.z)

/** Between centres. */
private fun arrivalDistance(unit: UnitState, enemy: UnitState, range: Double): Double =
    unit.def.radius + range + enemy.def.radius

/** From how far the pending ability can be used. A charge needs a clear way: the route leads to the target itself. */
private fun pendingRange(unit: UnitState): Double {
    val ability = unit.def.abilities[checkNotNull(unit.pendingAbility) { "unit ${unit.id} engages without ability" }]
    return if (ability.params is ChargeParams) 0.0 else ability.range
}

/** A charge does not count: it needs a clear way. */
private fun largestRange(unitDef: UnitDef): Double {
    var largest = 0.0
    for (i in 0 until unitDef.abilities.size) {
        val ability = unitDef.abilities[i]
        if (ability.params !is ChargeParams) largest = maxOf(largest, ability.range)
    }
    return largest
}
