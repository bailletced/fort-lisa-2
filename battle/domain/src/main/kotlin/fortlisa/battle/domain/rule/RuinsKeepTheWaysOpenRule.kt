package fortlisa.battle.domain.rule

import fortlisa.battle.domain.api.InvalidMatchDefinition
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.def.Place
import fortlisa.battle.domain.def.SiegeDef
import fortlisa.battle.domain.nav.Goal
import fortlisa.battle.domain.nav.Navigation
import fortlisa.battle.domain.nav.restingFootingAt
import fortlisa.battle.domain.spatial.Formation
import fortlisa.battle.domain.tuning.Tuning

/** Once every ruin is raised, the ladders are still sound, and every attacker of a wave has a way to the hearth. */
class RuinsKeepTheWaysOpenRule : MatchDefinitionRule {
    private val ladderRules = listOf(LaddersLeanOnAWallRule(), LaddersLeadToOneHeightRule())

    override fun check(definition: MatchDefinition, nav: Navigation) {
        val siege = definition.scenario.siege ?: return
        val dwelling = siege.dwelling ?: return
        val arena = definition.arena.copy(terrain = definition.arena.terrain + dwelling.ruins.flatMap { it.terrain })
        val raisedNav = Navigation.of(arena)
        for (rule in ladderRules) rule.check(definition.copy(arena = arena), raisedNav)
        // DwellingsAreCompleteRule comes first.
        val hearth = checkNotNull(Place.find(arena, dwelling.hearth, SiegeDef.DEFENDERS)) { "no hearth" }
        val goal = Goal().set(hearth.x, hearth.z, Tuning.ADVANCE_ARRIVED)
        val unitDefs = definition.unitTypes.associateBy { it.id }
        for (entry in siege.waves.flatMap { it.army }) {
            val paths = raisedNav.pathsOf(unitDefs.getValue(entry.unit))
            val isLocked = Formation.positions(entry, SiegeDef.ATTACKERS)
                .any { (x, z) -> !paths.leads(x, z, goal, paths.grid.restingFootingAt(x, z)) }
            if (!isLocked) continue
            throw InvalidMatchDefinition(
                rule = "RuinsKeepTheWaysOpenRule",
                message = "once every ruin is raised, no way leads ${entry.unit} from (${entry.atX}, ${entry.atZ}) " +
                    "to the hearth",
            )
        }
    }
}
