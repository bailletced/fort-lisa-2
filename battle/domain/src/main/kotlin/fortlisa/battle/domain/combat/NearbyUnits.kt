package fortlisa.battle.domain.combat

import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World

/**
 * The living units that may stand within [range] of [unit], edge to edge, by id: a superset, which the caller filters
 * with [edge]. The buffer of SpatialQuery.near: read it at once, never keep it.
 */
internal fun World.unitsNear(unit: UnitState, range: Double): List<UnitState> {
    val unitTypes = definition.unitTypes
    var largestRadius = 0.0
    for (i in 0 until unitTypes.size) if (unitTypes[i].radius > largestRadius) largestRadius = unitTypes[i].radius
    // near() excludes its bound while a range includes it, hence the margin.
    return spatial.near(unit.x, unit.z, range + unit.def.radius + largestRadius + BOUND_MARGIN)
}

/** Blocks: far above the rounding error of a distance. */
private const val BOUND_MARGIN = 0.001
