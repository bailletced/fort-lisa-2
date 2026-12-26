package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.HandAction
import fortlisa.battle.domain.api.Interacted
import fortlisa.battle.domain.core.DwellingState
import fortlisa.battle.domain.core.Hero
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.core.unitOf

/** Does what was asked of the hands of [hero], at most once per tick. */
internal fun World.useHands(hero: Hero) {
    if (!hero.usesHands) return
    hero.usesHands = false
    val gesture = atHand(hero)?.takeIf { it.view.isReady } ?: return
    val unitId = checkNotNull(hero.unitId) { "a hero that is down has nothing at hand" }
    events += Interacted(unitId, gesture.view.action, gesture.view.subject)
    gesture.act()
}

/** The first action within the reach of [hero], in the order of [HandAction]; null without any, or while down. */
internal fun World.atHand(hero: Hero): HandGesture? {
    val dwelling = siege?.dwelling
    val unit = unitOf(hero)
    return when {
        dwelling == null || unit == null -> null

        // It leaves everything else to its player, above all the shards.
        hero.isCompanion -> hearthAtHand(dwelling, hero, unit) ?: lightAtHand(dwelling, hero, unit)

        else -> firstAtHand(dwelling, hero, unit)
    }
}

private fun World.firstAtHand(dwelling: DwellingState, hero: Hero, unit: UnitState): HandGesture? =
    giftAtHand(dwelling, hero, unit)
        ?: hearthAtHand(dwelling, hero, unit)
        ?: shardAtHand(dwelling, unit)
        ?: weaponAtHand(dwelling, hero, unit)
        // The companion follows its player: its light would always come before the shards and the weapons.
        ?: lightAtHand(dwelling, hero, unit)
        ?: ruinAtHand(dwelling, unit)
        ?: handGesture(HandAction.DROP_LIGHT) { dropLight(dwelling) }.takeIf { dwelling.bearer === hero }

private fun World.giftAtHand(dwelling: DwellingState, hero: Hero, unit: UnitState): HandGesture? {
    val altar = hero.offer.indices.firstOrNull { reaches(unit, dwelling.def.altars[it]) } ?: return null
    val gift = hero.offer[altar]
    return handGesture(HandAction.CHOOSE_GIFT, gift.name.lowercase()) {
        hero.gifts += gift
        hero.offer = emptyList()
    }
}

private fun World.hearthAtHand(dwelling: DwellingState, hero: Hero, unit: UnitState): HandGesture? {
    val light = light()?.takeIf { dwelling.bearer === hero && reaches(unit, hearth(dwelling)) } ?: return null
    return handGesture(HandAction.SET_LIGHT) { setLight(dwelling, light) }
}

private fun World.lightAtHand(dwelling: DwellingState, hero: Hero, unit: UnitState): HandGesture? {
    val isTakeable = !dwelling.isLightSet && dwelling.bearer !== hero
    val light = light()?.takeIf { isTakeable && reaches(unit, it.x, it.z, it.elevation) } ?: return null
    return handGesture(HandAction.TAKE_LIGHT) { dwelling.takeLight(hero, light) }
}

private fun World.shardAtHand(dwelling: DwellingState, unit: UnitState): HandGesture? {
    val shard = dwelling.shardsLeft.firstOrNull { reaches(unit, it) } ?: return null
    return handGesture(HandAction.TAKE_SHARD) {
        dwelling.shardsLeft -= shard
        dwelling.shards += 1
    }
}

private fun World.weaponAtHand(dwelling: DwellingState, hero: Hero, unit: UnitState): HandGesture? {
    val weapon = dwelling.def.weapons.firstOrNull {
        reaches(unit, it.at) && unit.def.indexOf(it.ability) != hero.weapon
    } ?: return null
    return handGesture(HandAction.TAKE_WEAPON, weapon.ability) { hero.weapon = unit.def.indexOf(weapon.ability) }
}
