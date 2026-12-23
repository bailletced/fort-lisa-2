package fortlisa.battle.domain.core

import fortlisa.battle.domain.api.DecisionTrace
import fortlisa.battle.domain.api.SteeringTrace

interface SpatialQuery {
    /**
     * Living units whose centre is at < radius from (x, z), sorted by id. The caller adds its own margin
     * (target radii, at most 3.0) so that an edge-to-edge range tested with ≤ misses nothing.
     * Returns a buffer reused by the next call: the caller never keeps it.
     */
    fun near(x: Double, z: Double, radius: Double): List<UnitState>
}

interface DebugCollector {
    fun decision(trace: DecisionTrace)

    fun steering(trace: SteeringTrace)
}

fun interface TickSystem {
    fun run(world: World)
}
