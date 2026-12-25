package fortlisa.battle.domain.rule

import fortlisa.battle.domain.api.InvalidMatchDefinition
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.def.SiegeDef
import fortlisa.battle.domain.nav.Navigation

/** The army of the defenders holds exactly one banner (engine.md §11). */
class SiegesDefendOneBannerRule : MatchDefinitionRule {
    override fun check(definition: MatchDefinition, nav: Navigation) {
        val siege = definition.scenario.siege ?: return
        val banners = definition.scenario.armies[SiegeDef.DEFENDERS].orEmpty().filter { it.unit == siege.banner }
        val count = banners.sumOf { it.count }
        if (count == 1) return
        throw InvalidMatchDefinition(
            rule = "SiegesDefendOneBannerRule",
            message = "a siege defends one '${siege.banner}', the defenders have $count",
        )
    }
}
