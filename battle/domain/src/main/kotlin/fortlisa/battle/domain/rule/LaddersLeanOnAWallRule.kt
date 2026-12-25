package fortlisa.battle.domain.rule

import fortlisa.battle.domain.api.InvalidMatchDefinition
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.nav.Navigation

/** Every ladder of the arena has a wall beside it, to lean on and to lead to. */
class LaddersLeanOnAWallRule : MatchDefinitionRule {
    override fun check(definition: MatchDefinition, nav: Navigation) {
        val arena = definition.arena
        val (i, j) = arena.ladderCells().firstOrNull { (i, j) -> arena.wallBeside(i, j) == null } ?: return
        throw InvalidMatchDefinition(
            rule = "LaddersLeanOnAWallRule",
            message = "no wall beside the ladder at ($i, $j) in arena ${arena.id}",
        )
    }
}
