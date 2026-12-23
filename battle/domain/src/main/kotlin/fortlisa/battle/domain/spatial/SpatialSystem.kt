package fortlisa.battle.domain.spatial

import fortlisa.battle.domain.core.TickSystem
import fortlisa.battle.domain.core.World

/** Phase 2: rebuilds world.spatial (engine.md §8). Empty until stream B fills it. */
class SpatialSystem : TickSystem {
    override fun run(world: World) = Unit
}
