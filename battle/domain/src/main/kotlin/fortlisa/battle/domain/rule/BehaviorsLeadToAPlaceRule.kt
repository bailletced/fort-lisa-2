package fortlisa.battle.domain.rule

import fortlisa.battle.domain.api.InvalidMatchDefinition
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.def.BehaviorDef
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.def.Place
import fortlisa.battle.domain.nav.Navigation

/** Every deployed unit that advances does so to a place of this arena, where it can stand (engine.md §5.1). */
class BehaviorsLeadToAPlaceRule : MatchDefinitionRule {
    override fun check(definition: MatchDefinition, nav: Navigation) {
        val unitDefs = definition.unitTypes.associateBy { it.id }
        for (team in Team.entries) {
            for (entry in definition.scenario.armies[team].orEmpty()) {
                val unitDef = unitDefs.getValue(entry.unit)
                for (advance in unitDef.behaviors.filterIsInstance<BehaviorDef.Advance>()) {
                    val place = Place.find(definition.arena, advance.to, team)
                        ?: refuse("${unitDef.id} advances to '${advance.to}', unknown in arena ${definition.arena.id}")
                    if (!nav.pathsOf(unitDef).isValid(place.x, place.z)) {
                        refuse("${unitDef.id} cannot stand at '${advance.to}' (${place.x}, ${place.z})")
                    }
                }
            }
        }
    }

    private fun refuse(message: String): Nothing =
        throw InvalidMatchDefinition(rule = "BehaviorsLeadToAPlaceRule", message = message)
}
