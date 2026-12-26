package fortlisa.battle.domain.rule

import fortlisa.battle.domain.api.InvalidMatchDefinition
import fortlisa.battle.domain.core.Hero
import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.def.CellRect
import fortlisa.battle.domain.def.DwellingDef
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.def.Place
import fortlisa.battle.domain.def.SiegeDef
import fortlisa.battle.domain.nav.Navigation

/** A dwelling has a hearth and ruins in its arena, an altar per gift of an offer, and weapons that its hero can use. */
class DwellingsAreCompleteRule : MatchDefinitionRule {
    override fun check(definition: MatchDefinition, nav: Navigation) {
        val siege = definition.scenario.siege ?: return
        val dwelling = siege.dwelling ?: return
        val hero = definition.unitTypes.first { it.id == siege.hero.unit }
        if (Place.find(definition.arena, dwelling.hearth, SiegeDef.DEFENDERS) == null) {
            refuse("the hearth '${dwelling.hearth}' is unknown in arena ${definition.arena.id}")
        }
        if (dwelling.altars.size != DwellingDef.ALTARS) {
            refuse("${DwellingDef.ALTARS} altars are needed, there are ${dwelling.altars.size}")
        }
        val arena = definition.arena
        dwelling.ruins.firstOrNull { ruin -> ruin.terrain.any { !arena.holds(it.cells) } }
            ?.let { refuse("the ruin '${it.id}' goes beyond the border of arena ${arena.id}") }
        dwelling.weapons.firstOrNull { hero.indexOf(it.ability) <= Hero.SHOCKWAVE }
            ?.let { refuse("the weapon '${it.ability}' is not an ability of '${hero.id}' after its first two") }
    }

    private fun ArenaDef.holds(cells: CellRect): Boolean =
        cells.minX >= 1 && cells.maxX <= sizeX - 2 && cells.minZ >= 1 && cells.maxZ <= sizeZ - 2

    private fun refuse(message: String): Nothing =
        throw InvalidMatchDefinition(rule = "DwellingsAreCompleteRule", message = message)
}
