package fortlisa.battle.domain.spatial

import fortlisa.battle.domain.core.SpatialQuery
import fortlisa.battle.domain.core.UnitState

/**
 * SpatialQuery over a [UniformGrid] that SpatialSystem rebuilds in phase 2. Same results as
 * [BruteForceSpatialQuery] as long as no unit has moved since the rebuild, which holds until phase 6: life and
 * distance are read at query time, only the bucketing dates from the rebuild.
 */
class GridSpatialQuery(private val units: List<UnitState>, sizeX: Int, sizeZ: Int) : SpatialQuery {
    private val grid = UniformGrid(sizeX, sizeZ)
    private val indexed = ArrayList<UnitState>()
    private var xs = DoubleArray(0)
    private var zs = DoubleArray(0)
    private var alive = BooleanArray(0)
    private val buffer = ArrayList<UnitState>()

    /** True if this query indexes exactly this list of units. */
    fun serves(units: List<UnitState>): Boolean = units === this.units

    /** Indexes the living units at their current positions. */
    fun rebuild() {
        val count = units.size
        if (xs.size < count) {
            xs = DoubleArray(count)
            zs = DoubleArray(count)
            alive = BooleanArray(count)
        }
        indexed.clear()
        for (i in 0 until count) {
            val u = units[i]
            indexed += u
            xs[i] = u.x
            zs[i] = u.z
            alive[i] = u.alive
        }
        grid.rebuild(xs, zs, alive, count)
    }

    override fun near(x: Double, z: Double, radius: Double): List<UnitState> {
        buffer.clear()
        val r2 = radius * radius
        val n = grid.query(x, z, radius)
        for (k in 0 until n) { // indices ascend and units were sorted by id: the buffer is sorted by id
            val u = indexed[grid.candidate(k)]
            if (!u.alive) continue
            val dx = u.x - x
            val dz = u.z - z
            if (dx * dx + dz * dz < r2) buffer += u
        }
        return buffer
    }
}
