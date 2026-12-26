package fortlisa.battle.domain.rule

import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.nav.Navigation

/** One invariant of a match definition (engine.md §4). A violation throws InvalidMatchDefinition. */
interface MatchDefinitionRule {
    fun check(definition: MatchDefinition, nav: Navigation)
}

/** The rules, in the order engine.md §4 fixes: the first violation is the one reported. */
object MatchDefinitionRules {
    private val ordered: List<MatchDefinitionRule> = listOf(
        ScenarioUnitsExistRule(),
        UnitsDeployInsideTheirZoneRule(),
        UnitsStartOnValidPositionsRule(),
        AbilitiesMatchAKnownKindRule(),
        UnitsAdvanceToOnePlaceRule(),
        BehaviorsLeadToAPlaceRule(),
        UnitsFlyAboveTheWallsRule(),
        LaddersLeanOnAWallRule(),
        LaddersLeadToOneHeightRule(),
        SiegesDefendOneBannerRule(),
        HeroesHaveTwoAbilitiesRule(),
        ChainsLeadToAnAbilityOfTheUnitRule(),
        OnlyHeroesLaunchBlazesRule(),
        DwellingsAreCompleteRule(),
        RuinsStayInsideTheBorderRule(),
        WeaponsAreAbilitiesOfTheHeroRule(),
        RuinsKeepTheWaysOpenRule(),
    )

    fun checkAll(definition: MatchDefinition, nav: Navigation) {
        for (rule in ordered) rule.check(definition, nav)
    }
}
