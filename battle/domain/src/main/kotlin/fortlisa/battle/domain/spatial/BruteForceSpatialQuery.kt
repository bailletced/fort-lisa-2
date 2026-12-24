package fortlisa.battle.domain.spatial

import fortlisa.battle.domain.core.SpatialQuery
import fortlisa.battle.domain.core.UnitState

/**
 * SpatialQuery that scans every unit: that of a new World, until SpatialSystem indexes the units in the first phase 2,
 * and the reference its tests compare the index with.
 */
class BruteForceSpatialQuery(private val units: List<UnitState>) : SpatialQuery {
    private val buffer = ArrayList<UnitState>()

    override fun near(x: Double, z: Double, radius: Double): List<UnitState> {
        buffer.clear()
        val r2 = radius * radius
        for (i in 0 until units.size) { // units are sorted by id, so the buffer is too
            val u = units[i]
            if (!u.alive) continue
            val dx = u.x - x
            val dz = u.z - z
            if (dx * dx + dz * dz < r2) buffer += u
        }
        return buffer
    }
}
