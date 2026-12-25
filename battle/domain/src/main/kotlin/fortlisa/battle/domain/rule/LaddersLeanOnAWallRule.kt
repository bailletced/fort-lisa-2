package fortlisa.battle.domain.rule

import fortlisa.battle.domain.api.InvalidMatchDefinition
import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.def.Terrain
import fortlisa.battle.domain.nav.Navigation

/** Every ladder of the arena has a wall beside it, to lean on and to lead to. */
class LaddersLeanOnAWallRule : MatchDefinitionRule {
    override fun check(definition: MatchDefinition, nav: Navigation) {
        val arena = definition.arena
        for (zone in arena.terrain.filter { it.terrain == Terrain.LADDER }) {
            for (i in zone.cells.minX..zone.cells.maxX) {
                for (j in zone.cells.minZ..zone.cells.maxZ) if (arena.isLonelyLadder(i, j)) refuse(arena, i, j)
            }
        }
    }

    /** A later zone may cover a part of a ladder. */
    private fun ArenaDef.isLonelyLadder(i: Int, j: Int): Boolean =
        terrainAt(i, j) == Terrain.LADDER && wallBeside(i, j) == null

    private fun refuse(arena: ArenaDef, i: Int, j: Int): Nothing = throw InvalidMatchDefinition(
        rule = "LaddersLeanOnAWallRule",
        message = "no wall beside the ladder at ($i, $j) in arena ${arena.id}",
    )
}
