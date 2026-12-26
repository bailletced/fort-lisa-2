package fortlisa.battle.domain.rule

import fortlisa.battle.domain.api.InvalidMatchDefinition
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.def.BlazeParams
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.nav.Navigation

/**
 * Of the deployed units, only the hero of a siege launches fires: they are part of the view of the siege
 * (engine.md §6.6).
 */
class OnlyHeroesLaunchBlazesRule : MatchDefinitionRule {
    override fun check(definition: MatchDefinition, nav: Navigation) {
        val deployed = Team.entries.flatMap(definition.scenario::deployments).map { it.unit }
        val soldiers = deployed - setOfNotNull(definition.scenario.siege?.hero?.unit)
        val launcher = definition.unitTypes.firstOrNull { unitDef ->
            unitDef.id in soldiers && unitDef.abilities.any { it.params is BlazeParams }
        } ?: return
        throw InvalidMatchDefinition(
            rule = "OnlyHeroesLaunchBlazesRule",
            message = "'${launcher.id}' launches a fire, and is not the hero of a siege",
        )
    }
}
