package fortlisa.battle.domain.core

import fortlisa.battle.domain.nav.Footing
import fortlisa.battle.domain.nav.NavGrid

/** The y of a unit on what is under it (engine.md §8, "Hauteur"): on a ladder, how far it has climbed counts. */
internal fun UnitState.standingY(grid: NavGrid): Double {
    val cell = grid.cellAt(x, z)
    return cell.floorY + 1.0 + def.altitude + if (cell.footing == Footing.LADDER) elevation else 0.0
}
