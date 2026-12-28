package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.HandAction
import fortlisa.battle.domain.core.DwellingState
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.def.CellRect
import fortlisa.battle.domain.def.RuinDef
import fortlisa.battle.domain.def.SiegeDef
import fortlisa.battle.domain.def.Terrain

/** engine.md §12: the ruin that a hero could raise from where it stands. */
internal fun World.ruinAtHand(dwelling: DwellingState, unit: UnitState): HandGesture? {
    val ruin = dwelling.def.ruins.firstOrNull { it.id !in dwelling.raisedRuins && reaches(unit, it.at) } ?: return null
    val isReady = dwelling.shards > 0 && !isOccupied(ruin)
    return handGesture(HandAction.RAISE_RUIN, ruin.id, isReady) {
        dwelling.shards -= 1
        dwelling.raisedRuins += ruin.id
        reshape(ruin.terrain)
        for (entry in ruin.garrison) reinforce(entry, SiegeDef.DEFENDERS)
    }
}

/** Someone alive stands on a cell that would close to them. */
private fun World.isOccupied(ruin: RuinDef): Boolean = ruin.terrain.any { zone ->
    units.any { it.alive && it.overlaps(zone.cells) && it.isStoppedBy(zone.terrain) }
}

/** Who is on a wall or a ladder loses what they stand on, whatever comes; who flies is stopped by a tower only. */
private fun UnitState.isStoppedBy(terrain: Terrain): Boolean = when (terrain) {
    Terrain.GROUND -> footing.isTop || footing.isLadder
    Terrain.WALL -> !def.flies
    Terrain.LADDER -> footing.isTop || terrain !in def.crossings
    Terrain.WATER, Terrain.TOWER -> footing.isTop || footing.isLadder || terrain !in def.crossings
}

private fun UnitState.overlaps(cells: CellRect): Boolean {
    val isBesideX = x + def.radius <= cells.minX || x - def.radius >= cells.maxX + 1
    val isBesideZ = z + def.radius <= cells.minZ || z - def.radius >= cells.maxZ + 1
    return !isBesideX && !isBesideZ
}
