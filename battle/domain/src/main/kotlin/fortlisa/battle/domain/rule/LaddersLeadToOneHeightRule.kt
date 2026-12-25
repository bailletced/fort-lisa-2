package fortlisa.battle.domain.rule

import fortlisa.battle.domain.api.InvalidMatchDefinition
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.nav.Navigation

/** The walls beside a ladder all have the same height: a unit at its top could not step onto the others. */
class LaddersLeadToOneHeightRule : MatchDefinitionRule {
    override fun check(definition: MatchDefinition, nav: Navigation) {
        val arena = definition.arena
        val (i, j) = arena.ladderCells().firstOrNull { (i, j) ->
            arena.wallsBeside(i, j).distinctBy { arena.wallHeightAt(it.minX, it.minZ) }.size > 1
        } ?: return
        throw InvalidMatchDefinition(
            rule = "LaddersLeadToOneHeightRule",
            message = "walls of different heights beside the ladder at ($i, $j) in arena ${arena.id}",
        )
    }
}
