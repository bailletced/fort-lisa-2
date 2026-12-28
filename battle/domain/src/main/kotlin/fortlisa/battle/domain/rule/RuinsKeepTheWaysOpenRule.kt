package fortlisa.battle.domain.rule

import fortlisa.battle.domain.api.InvalidMatchDefinition
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.def.Place
import fortlisa.battle.domain.def.RuinDef
import fortlisa.battle.domain.def.SiegeDef
import fortlisa.battle.domain.nav.Goal
import fortlisa.battle.domain.nav.Navigation
import fortlisa.battle.domain.nav.restingFootingAt
import fortlisa.battle.domain.spatial.Formation
import fortlisa.battle.domain.tuning.Tuning

/**
 * Whichever ruins are raised, the ladders are still sound, and every attacker of a wave has a way to the hearth. The
 * players choose: all the sets of ruins are checked, a few for the few ruins of a dwelling.
 */
class RuinsKeepTheWaysOpenRule : MatchDefinitionRule {
    private val ladderRules = listOf(LaddersLeanOnAWallRule(), LaddersLeadToOneHeightRule())

    override fun check(definition: MatchDefinition, nav: Navigation) {
        val ruins = definition.scenario.siege?.dwelling?.ruins.orEmpty().filter { it.terrain.isNotEmpty() }
        val sets = ruins.fold(listOf(emptyList<RuinDef>())) { sets, ruin -> sets + sets.map { it + ruin } }
        for (raised in sets) {
            if (raised.isEmpty()) continue // the arena as it is, which the other rules check
            val arena = definition.arena.with(raised.flatMap { it.terrain })
            val raisedNav = Navigation.of(arena)
            for (rule in ladderRules) rule.check(definition.copy(arena = arena), raisedNav)
            checkWays(definition, raised, raisedNav)
        }
    }

    private fun checkWays(definition: MatchDefinition, raised: List<RuinDef>, nav: Navigation) {
        val siege = checkNotNull(definition.scenario.siege) { "ruins without a siege" }
        val dwelling = checkNotNull(siege.dwelling) { "ruins without a dwelling" }
        // DwellingsAreCompleteRule comes first.
        val hearth = checkNotNull(Place.find(definition.arena, dwelling.hearth, SiegeDef.DEFENDERS)) { "no hearth" }
        val goal = Goal().set(hearth.x, hearth.z, Tuning.ADVANCE_ARRIVED)
        val unitDefs = definition.unitTypes.associateBy { it.id }
        val locked = siege.waves.flatMap { it.army }.firstOrNull { entry ->
            val paths = nav.pathsOf(unitDefs.getValue(entry.unit))
            Formation.positions(entry, SiegeDef.ATTACKERS).any { (x, z) ->
                !paths.isValid(x, z) || !paths.leads(x, z, goal, paths.grid.restingFootingAt(x, z))
            }
        } ?: return
        throw InvalidMatchDefinition(
            rule = "RuinsKeepTheWaysOpenRule",
            message = "once ${raised.joinToString { it.id }} raised, no way leads ${locked.unit} " +
                "from (${locked.atX}, ${locked.atZ}) to the hearth",
        )
    }
}
