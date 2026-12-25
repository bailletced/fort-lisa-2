package fortlisa.battle.domain.rule

import fortlisa.battle.domain.api.InvalidMatchDefinition
import fortlisa.battle.domain.def.BehaviorDef
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.nav.Navigation

/** A unit has a single destination: its list holds at most one advance or obey (engine.md §5.1). */
class UnitsAdvanceToOnePlaceRule : MatchDefinitionRule {
    override fun check(definition: MatchDefinition, nav: Navigation) {
        val wanderer = definition.unitTypes.firstOrNull { unitDef ->
            unitDef.behaviors.count { it is BehaviorDef.Advance || it == BehaviorDef.Obey } > 1
        } ?: return
        throw InvalidMatchDefinition(
            rule = "UnitsAdvanceToOnePlaceRule",
            message = "${wanderer.id} advances to several places",
        )
    }
}
