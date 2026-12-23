package fortlisa.battle.domain.spatial

import fortlisa.battle.domain.core.TickSystem
import fortlisa.battle.domain.core.World

/** Phase 2: rebuilds world.spatial over the living units (engine.md §2, §8), reusing its index from tick to tick. */
class SpatialSystem : TickSystem {
    private var query: GridSpatialQuery? = null

    override fun run(world: World) {
        val current = query?.takeIf { it.serves(world.units) }
            ?: GridSpatialQuery(world.units, world.definition.arena.sizeX, world.definition.arena.sizeZ)
        query = current
        current.rebuild()
        world.spatial = current
    }
}
