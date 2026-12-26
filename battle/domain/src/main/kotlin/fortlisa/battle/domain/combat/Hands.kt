package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.HandAction
import fortlisa.battle.domain.api.Interacted
import fortlisa.battle.domain.core.DwellingState
import fortlisa.battle.domain.core.Hero
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World

/** For the player who asked, at most once per tick. */
internal fun World.useHands(hero: Hero) {
    if (!hero.usesHands) return
    hero.usesHands = false
    val gesture = atHand(hero)?.takeIf { it.view.isReady } ?: return
    val unitId = checkNotNull(hero.unitId) { "a hero that is down has nothing at hand" }
    events += Interacted(unitId, gesture.view.action, gesture.view.subject)
    gesture.act()
}

/** The first action within the reach of [hero], in the order of [HandAction]; null without any, or while it is down. */
internal fun World.atHand(hero: Hero): Gesture? {
    val dwelling = siege?.dwelling
    val unit = unitOf(hero)
    return if (dwelling == null || unit == null) null else firstAtHand(dwelling, hero, unit)
}

private fun World.firstAtHand(dwelling: DwellingState, hero: Hero, unit: UnitState): Gesture? =
    giftAtHand(dwelling, hero, unit)
        ?: lightAtHand(dwelling, hero, unit)
        ?: shardAtHand(dwelling, unit)
        ?: weaponAtHand(dwelling, hero, unit)
        ?: ruinAtHand(dwelling, unit)
        ?: light()?.takeIf { dwelling.bearer === hero }
            ?.let { light -> gesture(HandAction.DROP_LIGHT) { dropLight(dwelling, light) } }

private fun World.giftAtHand(dwelling: DwellingState, hero: Hero, unit: UnitState): Gesture? {
    val altar = hero.offer.indices.firstOrNull { reaches(unit, dwelling.def.altars[it]) } ?: return null
    val gift = hero.offer[altar]
    return gesture(HandAction.CHOOSE_GIFT, gift.name.lowercase()) {
        hero.gifts += gift
        hero.offer = emptyList()
    }
}

private fun World.lightAtHand(dwelling: DwellingState, hero: Hero, unit: UnitState): Gesture? {
    val light = light()?.takeIf { !dwelling.isLightSet } ?: return null
    val isBearer = dwelling.bearer === hero
    return when {
        isBearer && reaches(unit, hearth(dwelling)) ->
            gesture(HandAction.SET_LIGHT) { setLight(dwelling, light) }

        !isBearer && reaches(unit, light.x, light.z, light.elevation) ->
            gesture(HandAction.TAKE_LIGHT) { dwelling.takeLight(hero, light) }

        else -> null
    }
}

private fun World.shardAtHand(dwelling: DwellingState, unit: UnitState): Gesture? {
    val shard = dwelling.shardsLeft.firstOrNull { reaches(unit, it) } ?: return null
    return gesture(HandAction.TAKE_SHARD) {
        dwelling.shardsLeft -= shard
        dwelling.shards += 1
    }
}

private fun World.weaponAtHand(dwelling: DwellingState, hero: Hero, unit: UnitState): Gesture? {
    val weapon = dwelling.def.weapons.firstOrNull {
        reaches(unit, it.at) && unit.def.indexOf(it.ability) != hero.weapon
    } ?: return null
    return gesture(HandAction.TAKE_WEAPON, weapon.ability) { hero.weapon = unit.def.indexOf(weapon.ability) }
}
