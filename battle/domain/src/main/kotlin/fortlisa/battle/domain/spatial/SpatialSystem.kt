package fortlisa.battle.domain.spatial

import fortlisa.battle.domain.core.TickSystem
import fortlisa.battle.domain.core.World

/** Phase 2: rebuilds world.spatial over the living units (engine.md §2, §8), reusing one index from tick to tick. */
class SpatialSystem : TickSystem {
    private val query = GridSpatialQuery()

    override fun run(world: World) {
        query.rebuild(world)
        world.spatial = query
    }
}
