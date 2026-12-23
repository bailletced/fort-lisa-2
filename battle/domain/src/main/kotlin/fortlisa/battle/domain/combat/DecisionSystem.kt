package fortlisa.battle.domain.combat

import fortlisa.battle.domain.core.TickSystem
import fortlisa.battle.domain.core.World

/** Phase 3: targets, abilities, transitions and intents (engine.md §5). Empty until stream A fills it. */
class DecisionSystem : TickSystem {
    override fun run(world: World) = Unit
}
