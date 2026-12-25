package fortlisa.battle.domain.rule

import fortlisa.battle.domain.api.InvalidMatchDefinition
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.nav.Navigation
import fortlisa.battle.domain.spatial.Formation

/** Every deployed unit starts on a valid position for its type (engine.md §1). */
class UnitsStartOnValidPositionsRule : MatchDefinitionRule {
    override fun check(definition: MatchDefinition, nav: Navigation) {
        val unitDefs = definition.unitTypes.associateBy { it.id }
        for (team in Team.entries) {
            for (entry in definition.scenario.armies[team].orEmpty()) {
                val paths = nav.pathsOf(unitDefs.getValue(entry.unit))
                val invalid =
                    Formation.positions(entry, team).firstOrNull { !paths.isValid(it.x, it.z) } ?: continue
                throw InvalidMatchDefinition(
                    rule = "UnitsStartOnValidPositionsRule",
                    message = "${entry.unit} at (${invalid.x}, ${invalid.z}) is not on a valid position",
                )
            }
        }
    }
}
