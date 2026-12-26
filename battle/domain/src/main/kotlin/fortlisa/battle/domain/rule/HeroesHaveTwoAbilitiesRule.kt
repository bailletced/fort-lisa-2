package fortlisa.battle.domain.rule

import fortlisa.battle.domain.api.InvalidMatchDefinition
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.nav.Navigation

/** The hero of a siege has at least a basic blow and a shockwave, which its player asks for (engine.md §11). */
class HeroesHaveTwoAbilitiesRule : MatchDefinitionRule {
    override fun check(definition: MatchDefinition, nav: Navigation) {
        val siege = definition.scenario.siege ?: return
        val hero = definition.unitTypes.first { it.id == siege.hero.unit }
        if (hero.abilities.size >= 2) return
        throw InvalidMatchDefinition(
            rule = "HeroesHaveTwoAbilitiesRule",
            message = "the hero '${hero.id}' needs two abilities, it has ${hero.abilities.size}",
        )
    }
}
