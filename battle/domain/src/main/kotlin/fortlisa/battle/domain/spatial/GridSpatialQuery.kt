package fortlisa.battle.domain.spatial

import fortlisa.battle.domain.core.SpatialQuery
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World

/**
 * SpatialQuery over a [Photo] that SpatialSystem retakes in phase 2. Same results as [BruteForceSpatialQuery]
 * while positions and the unit list stay those of the photo, which holds until phase 6 (the only phase that writes
 * x and z): life and distance are read at query time, only the bucketing dates from the photo.
 */
class GridSpatialQuery : SpatialQuery {
    private val photo = Photo()
    private var units: List<UnitState> = emptyList()
    private val buffer = ArrayList<UnitState>()

    /** Indexes the living units of [world] at their current positions. */
    fun rebuild(world: World) {
        units = world.units
        photo.take(world)
    }

    override fun near(x: Double, z: Double, radius: Double): List<UnitState> {
        buffer.clear()
        val r2 = radius * radius
        val n = photo.near(x, z, radius)
        for (k in 0 until n) { // indices ascend and units are sorted by id: the buffer is sorted by id
            val u = units[photo.neighbour(k)]
            if (!u.alive) continue
            val dx = u.x - x
            val dz = u.z - z
            if (dx * dx + dz * dz < r2) buffer += u
        }
        return buffer
    }
}
