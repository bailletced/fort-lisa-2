package fortlisa.battle.domain.core

import fortlisa.battle.domain.nav.Footing

/** Fire that runs straight along the ground (engine.md §6.6), launched by the ability [ability] of [owner]. */
class Blaze(val owner: UnitState, val ability: Int, var x: Double, var z: Double, val dirX: Double, val dirZ: Double) {
    /** What it was launched from: it neither climbs a wall nor falls from one. */
    val footing: Footing = owner.footing

    /** Blocks run so far. */
    var run: Double = 0.0

    /** The enemies already struck, each only once. */
    val hitIds: MutableList<Int> = ArrayList()
}
