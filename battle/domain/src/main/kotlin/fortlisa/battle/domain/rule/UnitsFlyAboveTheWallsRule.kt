package fortlisa.battle.domain.rule

import fortlisa.battle.domain.api.InvalidMatchDefinition
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.nav.Navigation

/** Every deployed unit that flies does so at least as high as the walls of this arena, which it crosses. */
class UnitsFlyAboveTheWallsRule : MatchDefinitionRule {
    override fun check(definition: MatchDefinition, nav: Navigation) {
        val deployed = Team.entries.flatMap(definition.scenario::deployments).map { it.unit }
        val wallHeight = definition.arena.highestWall
        val tooLow = definition.unitTypes.firstOrNull { it.id in deployed && it.flies && it.altitude < wallHeight }
            ?: return
        throw InvalidMatchDefinition(
            rule = "UnitsFlyAboveTheWallsRule",
            message = "${tooLow.id} flies at ${tooLow.altitude}, below the walls ($wallHeight)",
        )
    }
}
