package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.BehaviorKind
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.def.ChargeParams
import fortlisa.battle.domain.def.PlaceDef
import fortlisa.battle.domain.def.UnitDef
import fortlisa.battle.domain.nav.distance
import fortlisa.battle.domain.tuning.Tuning

/** engine.md §5.1: a path leads [unit] to where one of its abilities reaches [enemy]. */
internal fun World.canApproach(unit: UnitState, enemy: UnitState): Boolean =
    nav.pathsOf(unit.def).leads(unit.x, unit.z, enemy.x, enemy.z, reach(unit, enemy))

/** engine.md §5.1: a path leads [unit] to [place]. */
internal fun World.canGoTo(unit: UnitState, place: PlaceDef): Boolean =
    nav.pathsOf(unit.def).leads(unit.x, unit.z, place.x, place.z, Tuning.ADVANCE_ARRIVED)

/** engine.md §8, "Chemin": after each decision, the way to where the unit goes. AVOID runs straight away. */
internal fun World.planRoute(unit: UnitState) {
    val target = livingTargetOf(unit)
    val place = unit.destination
    val route = unit.route
    if (unit.behavior == BehaviorKind.ENGAGE && target != null) {
        route.headTo(target.x, target.z, reach(unit, target))
        nav.pathsOf(unit.def).plan(route, unit.x, unit.z)
    } else if (unit.behavior == BehaviorKind.ADVANCE && place != null) {
        route.headTo(place.x, place.z, Tuning.ADVANCE_ARRIVED)
        nav.pathsOf(unit.def).plan(route, unit.x, unit.z)
    } else {
        route.clear()
    }
}

/** Towards the next cell of its route, if any, without slowing down there. */
internal fun World.followRoute(unit: UnitState) {
    val route = unit.route
    val paths = nav.pathsOf(unit.def)
    paths.follow(route, unit.x, unit.z, stride = unit.def.speed / Tuning.TICKS_PER_SECOND)
    if (!route.isActive) return
    val x = paths.nextX(route)
    val z = paths.nextZ(route)
    if (givesWay(unit, x, z)) {
        unit.intent.separateOnly()
    } else {
        unit.intent.approach(x, z, radius = 0.0, stop = -unit.def.radius - Tuning.ARRIVE_ZONE)
    }
}

/** An ally beside the unit is nearer to the same cell, at (x, z). Otherwise two units would block a ladder. */
private fun World.givesWay(unit: UnitState, x: Double, z: Double): Boolean {
    val own = distance(unit.x, unit.z, x, z)
    val near = unitsNear(unit, Tuning.SEP_MARGIN)
    for (i in 0 until near.size) {
        val ally = near[i]
        if (!goesToTheSameCell(unit, ally)) continue
        val theirs = distance(ally.x, ally.z, x, z)
        if (theirs < own || (theirs == own && ally.id < unit.id)) return true
    }
    return false
}

private fun goesToTheSameCell(unit: UnitState, other: UnitState): Boolean {
    if (other.team != unit.team || other.id == unit.id || !other.alive) return false
    val moves = other.behavior == unit.behavior && other.route.isActive
    return moves && other.route.nextCell == unit.route.nextCell
}

/** Between centres. */
private fun reach(unit: UnitState, enemy: UnitState): Double =
    unit.def.radius + largestRange(unit.def) + enemy.def.radius

/** A charge does not count: it needs a clear way. */
private fun largestRange(unitDef: UnitDef): Double {
    var largest = 0.0
    for (i in 0 until unitDef.abilities.size) {
        val ability = unitDef.abilities[i]
        if (ability.params !is ChargeParams) largest = maxOf(largest, ability.range)
    }
    return largest
}
