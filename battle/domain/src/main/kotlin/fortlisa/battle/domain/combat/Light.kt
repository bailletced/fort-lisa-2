package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.Gift
import fortlisa.battle.domain.core.DwellingState
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.core.standAt
import fortlisa.battle.domain.core.unitOf
import fortlisa.battle.domain.def.Place
import fortlisa.battle.domain.def.PlaceDef
import fortlisa.battle.domain.def.SiegeDef
import fortlisa.battle.domain.math.EngineMath
import fortlisa.battle.domain.nav.distance
import fortlisa.battle.domain.tuning.Tuning

/** The light of a dwelling, which is the banner of its siege (engine.md §12); null once it is lost. */
internal fun World.light(): UnitState? = units.firstOrNull { it.isBanner && it.alive }

/** DwellingsAreCompleteRule guarantees that the place exists. */
internal fun World.hearth(dwelling: DwellingState): PlaceDef =
    checkNotNull(Place.find(arena, dwelling.def.hearth, SiegeDef.DEFENDERS)) { "no hearth in ${arena.id}" }

/** A living hero is near [guide]; true as well when nobody plays: it then goes alone. */
internal fun World.isFollowed(guide: UnitState): Boolean {
    val heroes = siege?.heroes.orEmpty()
    return heroes.isEmpty() || heroes.any { hero ->
        unitOf(hero)?.let { distance(it.x, it.z, guide.x, guide.z) <= Tuning.LEAD_NEAR } ?: false
    }
}

/** At every tick: it settles once in the hearth, where each hero with PATIENCE mends it (engine.md §12). */
internal fun World.keepLight(dwelling: DwellingState) {
    val light = light() ?: return
    val hearth = hearth(dwelling)
    if (dwelling.isLightSet) {
        val patientHeroes = siege?.heroes.orEmpty().count { Gift.PATIENCE in it.gifts }
        light.mend(patientHeroes * Tuning.PATIENCE_MENDING)
    } else if (distance(light.x, light.z, hearth.x, hearth.z) <= Tuning.ADVANCE_ARRIVED) {
        setLight(dwelling, light)
    }
}

/** For good: the castle wakes up. */
private fun World.setLight(dwelling: DwellingState, light: UnitState) {
    val hearth = hearth(dwelling)
    dwelling.isLightSet = true
    dwelling.shards += dwelling.def.shards
    light.standAt(hearth.x, hearth.z, nav.pathsOf(light.def).grid)
    for (entry in dwelling.def.garrison) reinforce(entry, SiegeDef.DEFENDERS)
}

internal fun UnitState.mend(hp: Double) {
    this.hp = EngineMath.min(this.hp + hp, def.hp)
}
