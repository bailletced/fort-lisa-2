package fortlisa.battle.domain.movement

import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.math.EngineMath
import fortlisa.battle.domain.spatial.UniformGrid

/**
 * Positions of every unit of world.units, copied at one instant (engine.md §8) and indexed by a [UniformGrid] for
 * neighbour queries. Index p is the unit at world.units[p]: indices ascend with ids. Reused from photo to photo.
 */
class Photo {
    var x: DoubleArray = DoubleArray(0)
        private set
    var z: DoubleArray = DoubleArray(0)
        private set

    /** Living at the instant of the photo; only living units are indexed. */
    var alive: BooleanArray = BooleanArray(0)
        private set

    /** Largest radius among the living units: the margin a neighbour query needs. */
    var maxRadius: Double = 0.0
        private set
    private var grid: UniformGrid? = null
    private var gridArena: ArenaDef? = null

    fun take(world: World) {
        val units = world.units
        val count = units.size
        if (x.size < count) {
            x = DoubleArray(count)
            z = DoubleArray(count)
            alive = BooleanArray(count)
        }
        maxRadius = 0.0
        for (p in 0 until count) {
            val u = units[p]
            x[p] = u.x
            z[p] = u.z
            alive[p] = u.alive
            if (u.alive) maxRadius = EngineMath.max(maxRadius, u.def.radius)
        }
        val arena = world.definition.arena
        val current = grid?.takeIf { gridArena === arena } ?: UniformGrid(arena.sizeX, arena.sizeZ)
        grid = current
        gridArena = arena
        current.rebuild(x, z, alive, count)
    }

    /**
     * Collects, in ascending order, the living units that may lie within [radius] of unit p (a superset: the caller
     * filters by exact distance) and returns their number; read them with [neighbour] before the next query.
     */
    fun neighbours(p: Int, radius: Double): Int = checkNotNull(grid) { "no photo taken" }.query(x[p], z[p], radius)

    fun neighbour(k: Int): Int = checkNotNull(grid) { "no photo taken" }.candidate(k)
}
