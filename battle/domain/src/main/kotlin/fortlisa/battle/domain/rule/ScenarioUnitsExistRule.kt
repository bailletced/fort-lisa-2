package fortlisa.battle.domain.rule

import fortlisa.battle.domain.api.InvalidMatchDefinition
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.nav.Navigation

/** Every army entry names a unit of unitTypes. */
class ScenarioUnitsExistRule : MatchDefinitionRule {
    override fun check(definition: MatchDefinition, nav: Navigation) {
        val known = definition.unitTypes.map { it.id }.toSet()
        for (team in Team.entries) {
            val unknown = definition.scenario.armies[team].orEmpty().firstOrNull { it.unit !in known } ?: continue
            throw InvalidMatchDefinition(
                rule = "ScenarioUnitsExistRule",
                message = "unknown unit '${unknown.unit}' in the ${team.name.lowercase()} army",
            )
        }
    }
}
