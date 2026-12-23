package fortlisa.battle.domain.rule

import fortlisa.battle.domain.api.InvalidMatchDefinition
import fortlisa.battle.domain.combat.kinds.AbilityKinds
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.nav.NavGrid

/** Every ability names a known kind and carries that kind's params (engine.md §6), so no impact can fail mid-battle. */
class AbilitiesHaveAKnownKindRule : MatchDefinitionRule {
    override fun check(definition: MatchDefinition, nav: NavGrid) {
        val kinds = AbilityKinds()
        for (unitDef in definition.unitTypes) {
            for (ability in unitDef.abilities) {
                val kind = kinds.find(ability.kind) ?: throw InvalidMatchDefinition(
                    rule = "AbilitiesHaveAKnownKindRule",
                    message = "unknown kind '${ability.kind}' for ability '${ability.id}' of '${unitDef.id}'",
                )
                if (kind.accepts(ability.params)) continue
                throw InvalidMatchDefinition(
                    rule = "AbilitiesHaveAKnownKindRule",
                    message = "ability '${ability.id}' of '${unitDef.id}' has ${ability.params}, " +
                        "which kind '${ability.kind}' does not read",
                )
            }
        }
    }
}
