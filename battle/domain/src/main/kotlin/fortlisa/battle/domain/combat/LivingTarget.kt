package fortlisa.battle.domain.combat

import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World

/** The unit's target if it is still in the world and alive (engine.md §1, "Vivant"), else null. */
fun World.livingTargetOf(unit: UnitState): UnitState? = unit.targetId?.let { this.unit(it) }?.takeIf { it.alive }
