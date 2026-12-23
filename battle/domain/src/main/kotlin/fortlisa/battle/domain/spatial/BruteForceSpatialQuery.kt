package fortlisa.battle.domain.spatial

import fortlisa.battle.domain.core.SpatialQuery
import fortlisa.battle.domain.core.UnitState

/** Reference SpatialQuery (J0): scans every unit. Stream B replaces it with an index rebuilt in phase 2. */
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
