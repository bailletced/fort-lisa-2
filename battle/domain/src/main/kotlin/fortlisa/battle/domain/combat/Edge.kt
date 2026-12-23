package fortlisa.battle.domain.combat

import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.math.EngineMath

/** Edge-to-edge distance, the unit of every range (engine.md §1): distance between centres minus both radii. */
fun edge(a: UnitState, b: UnitState): Double {
    val dx = b.x - a.x
    val dz = b.z - a.z
    return EngineMath.sqrt(dx * dx + dz * dz) - a.def.radius - b.def.radius
}
