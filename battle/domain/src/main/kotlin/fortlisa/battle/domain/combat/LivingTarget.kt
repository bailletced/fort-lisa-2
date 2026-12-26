package fortlisa.battle.domain.combat

import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World

/** The unit's target if it is still in the world, alive (engine.md §1, "Vivant") and exposed, else null. */
fun World.livingTargetOf(unit: UnitState): UnitState? =
    unit.targetId?.let { this.unit(it) }?.takeIf { it.alive && !it.isSheltered }
