package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.Gift
import fortlisa.battle.domain.api.HeroStrike
import fortlisa.battle.domain.core.DwellingState
import fortlisa.battle.domain.core.Hero
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.core.settleOn
import fortlisa.battle.domain.core.standAt
import fortlisa.battle.domain.core.unitOf
import fortlisa.battle.domain.def.Place
import fortlisa.battle.domain.def.PlaceDef
import fortlisa.battle.domain.def.SiegeDef
import fortlisa.battle.domain.math.EngineMath
import fortlisa.battle.domain.tuning.Tuning

/** The light of a dwelling, which is the banner of its siege (engine.md §12); null once it is lost. */
internal fun World.light(): UnitState? = units.firstOrNull { it.isBanner && it.alive }

/** DwellingsAreCompleteRule guarantees that the place exists. */
internal fun World.hearth(dwelling: DwellingState): PlaceDef =
    checkNotNull(Place.find(arena, dwelling.def.hearth, SiegeDef.DEFENDERS)) { "no hearth in ${arena.id}" }

/**
 * At every tick: it follows its bearer; on the ground, it fades once it has been taken; in the hearth, each hero with
 * PATIENCE mends it (engine.md §12).
 */
internal fun World.keepLight(dwelling: DwellingState) {
    val light = light() ?: return
    val bearer = dwelling.bearer
    val bearerUnit = bearer?.let { unitOf(it) }
    when {
        dwelling.isLightSet -> {
            val patientHeroes = siege?.heroes.orEmpty().count { Gift.PATIENCE in it.gifts }
            light.mend(patientHeroes * Tuning.PATIENCE_MENDING)
        }

        bearerUnit != null -> follow(light, bearerUnit)

        // Its bearer left the siege (one who fell dropped it in SiegeSystem): it fades from the next tick.
        bearer != null -> dropLight(dwelling)

        dwelling.hasLightMoved -> light.hp -= Tuning.LIGHT_FADE
    }
}

private fun World.follow(light: UnitState, bearer: UnitState) {
    light.x = bearer.x
    light.z = bearer.z
    light.footing = bearer.footing
    light.elevation = bearer.elevation
    light.settleOn(nav.pathsOf(light.def).grid)
}

internal fun DwellingState.takeLight(hero: Hero, light: UnitState) {
    bearer = hero
    hasLightMoved = true
    light.isSheltered = true
}

/** On the ground, or on the wall that its bearer stood on. */
internal fun World.dropLight(dwelling: DwellingState) {
    dwelling.bearer = null
    val light = light() ?: return
    light.isSheltered = false
    light.standAt(light.x, light.z, nav.pathsOf(light.def).grid)
}

/** For good: the castle wakes up. */
internal fun World.setLight(dwelling: DwellingState, light: UnitState) {
    val hearth = hearth(dwelling)
    dwelling.bearer = null
    dwelling.isLightSet = true
    dwelling.shards += dwelling.def.shards
    light.isSheltered = false
    light.standAt(hearth.x, hearth.z, nav.pathsOf(light.def).grid)
    for (entry in dwelling.def.garrison) reinforce(entry, SiegeDef.DEFENDERS)
}

/**
 * What [strike] costs the light that [hero] carries. False if it cannot strike so: the hands of a bearer are taken, and
 * a light too weak would go out.
 */
internal fun World.spendLight(hero: Hero, strike: Int): Boolean {
    if (siege?.dwelling?.bearer !== hero) return true
    val light = light()?.takeIf { strike == HeroStrike.SHOCKWAVE && it.hp > Tuning.LIGHT_FLASH_COST }
    if (light != null) light.hp -= Tuning.LIGHT_FLASH_COST
    return light != null
}

internal fun UnitState.mend(hp: Double) {
    this.hp = EngineMath.min(this.hp + hp, def.hp)
}
