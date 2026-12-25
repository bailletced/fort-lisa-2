package fortlisa.battle.domain.core

import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.nav.NavGrid
import fortlisa.battle.domain.nav.restingFootingAt

/** The y of a unit on what is under it (engine.md §8, "Hauteur"): on a ladder, how far it has climbed counts. */
internal fun UnitState.standingY(grid: NavGrid): Double {
    val cell = grid.cellAt(x, z)
    return cell.floorY + 1.0 + def.altitude + if (cell.footing.isLadder) elevation else 0.0
}

/** What its new place changes, whatever moved it there. */
internal fun UnitState.settleOn(grid: NavGrid) {
    isAtALadder = grid.footingAt(x, z).isLadder
    isInWater = grid.cellAt(x, z).isDeep
    y = standingY(grid)
}

/** Puts the unit at (x, z): on top of a wall if it can stand there, else on the ground. */
internal fun UnitState.standAt(x: Double, z: Double, grid: NavGrid) {
    this.x = x
    this.z = z
    footing = grid.restingFootingAt(x, z)
    elevation = footing.height
    settleOn(grid)
}

/** The y of a body that lies at (x, z), whether it walked, swam or flew: on the ground, on a wall, or in the water. */
internal fun ArenaDef.lyingY(x: Double, z: Double): Double =
    NavGrid.cellOf(this, x.toInt(), z.toInt(), crossings = emptyMap()).floorY + 1.0
