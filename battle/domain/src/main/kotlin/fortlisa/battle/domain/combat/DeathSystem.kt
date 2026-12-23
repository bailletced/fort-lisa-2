package fortlisa.battle.domain.combat

import fortlisa.battle.domain.core.TickSystem
import fortlisa.battle.domain.core.World

/** Phase 7: deaths and removals (engine.md §5.5). Empty until stream A fills it. */
class DeathSystem : TickSystem {
    override fun run(world: World) = Unit
}
