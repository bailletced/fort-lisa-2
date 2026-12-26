package fortlisa.battle.domain.rule

import fortlisa.battle.domain.api.InvalidMatchDefinition
import fortlisa.battle.domain.def.DwellingDef
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.def.Place
import fortlisa.battle.domain.def.SiegeDef
import fortlisa.battle.domain.nav.Navigation

/** A dwelling has a hearth and a next door in its arena, an altar per gift of an offer, and few enough ruins. */
class DwellingsAreCompleteRule : MatchDefinitionRule {
    override fun check(definition: MatchDefinition, nav: Navigation) {
        val dwelling = definition.scenario.siege?.dwelling ?: return
        if (Place.find(definition.arena, dwelling.hearth, SiegeDef.DEFENDERS) == null) {
            refuse("the hearth '${dwelling.hearth}' is unknown in arena ${definition.arena.id}")
        }
        if (DwellingDef.DOOR !in definition.arena.places) {
            refuse("the place '${DwellingDef.DOOR}' is missing in arena ${definition.arena.id}")
        }
        if (dwelling.altars.size != DwellingDef.ALTARS) {
            refuse("${DwellingDef.ALTARS} altars are needed, there are ${dwelling.altars.size}")
        }
        if (dwelling.ruins.size > DwellingDef.MAX_RUINS) {
            refuse("${DwellingDef.MAX_RUINS} ruins at most, there are ${dwelling.ruins.size}")
        }
    }

    private fun refuse(message: String): Nothing =
        throw InvalidMatchDefinition(rule = "DwellingsAreCompleteRule", message = message)
}
