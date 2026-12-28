package fortlisa.battle.domain.rule

import fortlisa.battle.domain.api.InvalidMatchDefinition
import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.def.CellRect
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.nav.Navigation

/** Raising a ruin changes nothing of the border of the arena, nor beyond. */
class RuinsStayInsideTheBorderRule : MatchDefinitionRule {
    override fun check(definition: MatchDefinition, nav: Navigation) {
        val ruins = definition.scenario.siege?.dwelling?.ruins.orEmpty()
        val arena = definition.arena
        val outside = ruins.firstOrNull { ruin -> ruin.terrain.any { !arena.holds(it.cells) } } ?: return
        throw InvalidMatchDefinition(
            rule = "RuinsStayInsideTheBorderRule",
            message = "the ruin '${outside.id}' goes beyond the border of arena ${arena.id}",
        )
    }

    private fun ArenaDef.holds(cells: CellRect): Boolean =
        cells.minX >= 1 && cells.maxX <= sizeX - 2 && cells.minZ >= 1 && cells.maxZ <= sizeZ - 2
}
