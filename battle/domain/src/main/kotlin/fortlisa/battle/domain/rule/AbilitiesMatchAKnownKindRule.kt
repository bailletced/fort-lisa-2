package fortlisa.battle.domain.rule

import fortlisa.battle.domain.api.InvalidMatchDefinition
import fortlisa.battle.domain.combat.kinds.AbilityKinds
import fortlisa.battle.domain.def.AbilityDef
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.nav.Navigation

/**
 * Every ability names a known kind AND carries its params, with damage iff the kind deals some (engine.md §4, §6): no
 * impact can fail mid-battle.
 */
class AbilitiesMatchAKnownKindRule : MatchDefinitionRule {
    override fun check(definition: MatchDefinition, nav: Navigation) {
        val kinds = AbilityKinds()
        for (unitDef in definition.unitTypes) {
            for (ability in unitDef.abilities) {
                val problem = problemOf(ability, unitDef.id, kinds) ?: continue
                throw InvalidMatchDefinition(rule = "AbilitiesMatchAKnownKindRule", message = problem)
            }
        }
    }

    private fun problemOf(ability: AbilityDef, unitType: String, kinds: AbilityKinds): String? {
        val kind = kinds.find(ability.kind)
        return when {
            kind == null -> "unknown kind '${ability.kind}' for ability '${ability.id}' of '$unitType'"

            kind.dealsDamage != (ability.damage != null) ->
                "ability '${ability.id}' of '$unitType' has damage ${ability.damage}, " +
                    "which does not suit kind '${ability.kind}'"

            !kind.accepts(ability.params) ->
                "ability '${ability.id}' of '$unitType' has ${ability.params}, " +
                    "which kind '${ability.kind}' does not read"

            else -> null
        }
    }
}
