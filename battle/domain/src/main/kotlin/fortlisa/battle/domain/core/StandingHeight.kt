package fortlisa.battle.domain.core

import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.def.Terrain
import fortlisa.battle.domain.nav.Footing
import fortlisa.battle.domain.nav.NavGrid
import fortlisa.battle.domain.nav.restingFootingAt

/** The y of a unit on what is under it (engine.md §8, "Hauteur"): on a ladder, how far it has climbed counts. */
internal fun UnitState.standingY(grid: NavGrid): Double {
    val cell = grid.cellAt(x, z)
    return cell.floorY + 1.0 + def.altitude + if (cell.footing == Footing.LADDER) elevation else 0.0
}

/** Puts the unit at (x, z): on top of a wall if it can stand there, else on the ground. */
internal fun UnitState.standAt(x: Double, z: Double, grid: NavGrid, wallHeight: Int) {
    this.x = x
    this.z = z
    footing = grid.restingFootingAt(x, z)
    elevation = if (footing == Footing.TOP) wallHeight.toDouble() else 0.0
    y = standingY(grid)
}

/** The y of a body that lies at (x, z), whether it walked, swam or flew: on the ground, on a wall, or in the water. */
internal fun ArenaDef.lyingY(x: Double, z: Double): Double =
    NavGrid.cellOf(terrainAt(x.toInt(), z.toInt()), this, OPEN_TO_A_BODY).floorY + 1.0

private val OPEN_TO_A_BODY = mapOf(Terrain.WATER to 1.0, Terrain.LADDER to 1.0)
