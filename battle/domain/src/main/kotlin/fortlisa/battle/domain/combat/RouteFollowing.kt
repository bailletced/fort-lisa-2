package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.BehaviorKind
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.nav.Footing
import fortlisa.battle.domain.nav.distance
import fortlisa.battle.domain.tuning.Tuning

/** Towards the next cell of its route, if any, without slowing down there. */
internal fun World.followRoute(unit: UnitState) {
    val route = unit.route
    val paths = nav.pathsOf(unit.def)
    paths.follow(route, unit.x, unit.z, stride = unit.def.speed / Tuning.TICKS_PER_SECOND, unit.footing)
    if (!route.isActive) return
    val x = paths.nextX(route)
    val z = paths.nextZ(route)
    if (givesWay(unit, x, z)) {
        unit.intent.separateOnly()
    } else {
        unit.intent.approach(x, z, radius = 0.0, stop = -unit.def.radius - Tuning.ARRIVE_ZONE)
        unit.intent.climb = paths.climbOf(route)
    }
}

/**
 * engine.md §8, "Priorité": an ally beside the unit is nearer to the same cell, at (x, z). The unit then waits: both
 * would block each other at a ladder. On the ladder itself, it goes on.
 */
private fun World.givesWay(unit: UnitState, x: Double, z: Double): Boolean {
    if (unit.footing == Footing.LADDER) return false
    val own = distance(unit.x, unit.z, x, z)
    val near = unitsNear(unit, Tuning.SEP_MARGIN)
    for (i in 0 until near.size) {
        val ally = near[i]
        if (!isBeside(unit, ally) || !goesToTheSameCell(unit, ally)) continue
        val theirs = distance(ally.x, ally.z, x, z)
        if (theirs < own || (theirs == own && ally.id < unit.id)) return true
    }
    return false
}

private fun isBeside(unit: UnitState, other: UnitState): Boolean {
    val isAlly = other.team == unit.team && other.id != unit.id && other.alive
    return isAlly && other.isLevelWith(unit) && edge(unit, other) <= Tuning.SEP_MARGIN
}

/** An ally that attacks, waits in range or flees keeps its route but no longer follows it: it blocks nobody. */
private fun World.goesToTheSameCell(unit: UnitState, ally: UnitState): Boolean {
    val follows = ally.state == UnitStateKind.MOVING && ally.behavior != BehaviorKind.FLEE && ally.route.isActive
    return follows && ally.route.nextCell == unit.route.nextCell && !isInRange(ally)
}
