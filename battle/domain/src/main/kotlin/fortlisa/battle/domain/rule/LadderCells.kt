package fortlisa.battle.domain.rule

import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.def.Terrain

/** The cells (i, j) of every ladder, less those a later zone covers. */
internal fun ArenaDef.ladderCells(): List<Pair<Int, Int>> = buildList {
    for (zone in terrain.filter { it.terrain == Terrain.LADDER }) {
        for (i in zone.cells.minX..zone.cells.maxX) {
            for (j in zone.cells.minZ..zone.cells.maxZ) if (terrainAt(i, j) == Terrain.LADDER) add(i to j)
        }
    }
}
