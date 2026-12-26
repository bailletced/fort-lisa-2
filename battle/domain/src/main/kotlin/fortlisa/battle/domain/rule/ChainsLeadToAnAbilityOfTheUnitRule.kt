package fortlisa.battle.domain.rule

import fortlisa.battle.domain.api.InvalidMatchDefinition
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.nav.Navigation

/** What follows an ability in a chain is an ability of the same unit (engine.md §11). */
class ChainsLeadToAnAbilityOfTheUnitRule : MatchDefinitionRule {
    override fun check(definition: MatchDefinition, nav: Navigation) {
        for (unitDef in definition.unitTypes) {
            val abilityIds = unitDef.abilities.map { it.id }
            val broken = unitDef.abilities.firstOrNull { it.next != null && it.next !in abilityIds } ?: continue
            throw InvalidMatchDefinition(
                rule = "ChainsLeadToAnAbilityOfTheUnitRule",
                message = "'${broken.next}', after '${broken.id}', is not an ability of '${unitDef.id}'",
            )
        }
    }
}
