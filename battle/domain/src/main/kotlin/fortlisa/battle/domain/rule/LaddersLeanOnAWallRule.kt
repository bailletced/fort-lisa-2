package fortlisa.battle.domain.rule

import fortlisa.battle.domain.api.InvalidMatchDefinition
import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.def.Terrain
import fortlisa.battle.domain.nav.Navigation

/** Every ladder of the arena has a wall beside it, to lean on and to lead to: a single height, if several touch it. */
class LaddersLeanOnAWallRule : MatchDefinitionRule {
    override fun check(definition: MatchDefinition, nav: Navigation) {
        val arena = definition.arena
        for (zone in arena.terrain.filter { it.terrain == Terrain.LADDER }) {
            for (i in zone.cells.minX..zone.cells.maxX) {
                for (j in zone.cells.minZ..zone.cells.maxZ) checkCell(arena, i, j)
            }
        }
    }

    private fun checkCell(arena: ArenaDef, i: Int, j: Int) {
        if (arena.terrainAt(i, j) != Terrain.LADDER) return // covered by a later zone
        val heights = listOf(i - 1 to j, i + 1 to j, i to j - 1, i to j + 1)
            .filter { (besideI, besideJ) -> arena.terrainAt(besideI, besideJ) == Terrain.WALL }
            .map { (besideI, besideJ) -> arena.wallHeightAt(besideI, besideJ) }
            .distinct()
        val fault = when (heights.size) {
            0 -> "no wall"
            1 -> return
            else -> "walls of different heights ($heights)"
        }
        throw InvalidMatchDefinition(
            rule = "LaddersLeanOnAWallRule",
            message = "$fault beside the ladder at ($i, $j) in arena ${arena.id}",
        )
    }
}
