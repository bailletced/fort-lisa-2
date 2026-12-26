package fortlisa.battle.domain.rule

import fortlisa.battle.domain.api.HeroStrike
import fortlisa.battle.domain.api.InvalidMatchDefinition
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.nav.Navigation

/** A weapon to find is an ability of the hero, other than its blow and its shockwave. */
class WeaponsAreAbilitiesOfTheHeroRule : MatchDefinitionRule {
    override fun check(definition: MatchDefinition, nav: Navigation) {
        val siege = definition.scenario.siege ?: return
        val hero = definition.unitTypes.first { it.id == siege.hero.unit }
        val weapons = siege.dwelling?.weapons.orEmpty()
        val unusable = weapons.firstOrNull { hero.indexOf(it.ability) <= HeroStrike.SHOCKWAVE } ?: return
        throw InvalidMatchDefinition(
            rule = "WeaponsAreAbilitiesOfTheHeroRule",
            message = "the weapon '${unusable.ability}' is not an ability of '${hero.id}' after its first two",
        )
    }
}
