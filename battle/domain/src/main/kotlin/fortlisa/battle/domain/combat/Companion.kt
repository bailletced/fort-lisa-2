package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.ArmyOrder
import fortlisa.battle.domain.api.HandAction
import fortlisa.battle.domain.core.DwellingState
import fortlisa.battle.domain.core.Hero
import fortlisa.battle.domain.core.SiegeState
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.def.PlaceDef
import fortlisa.battle.domain.math.EngineMath
import fortlisa.battle.domain.nav.distance
import fortlisa.battle.domain.tuning.Tuning

/** It leaves everything else to its player, above all the shards. */
private val COMPANION_ACTIONS = listOf(HandAction.TAKE_LIGHT, HandAction.SET_LIGHT)

/** The companion is there while at most one player is (engine.md §12). */
internal fun World.keepCompanion(siege: SiegeState) {
    val companion = siege.heroes.firstOrNull { it.isCompanion }
    val isNeeded = siege.heroes.count { !it.isCompanion } <= 1
    when {
        isNeeded && companion == null -> siege.heroes += Hero(Hero.COMPANION_ID)

        !isNeeded && companion != null -> {
            unitOf(companion)?.hp = 0.0
            siege.heroes -= companion
        }
    }
}

/** What a player would ask of it: where to go, and when to use its hands. */
internal fun World.driveCompanion(siege: SiegeState, dwelling: DwellingState) {
    val companion = siege.heroes.firstOrNull { it.isCompanion }
    val unit = companion?.let { unitOf(it) }
    val light = light()
    if (unit == null || light == null) return
    val work = placeToWork(dwelling, companion, light)
    val goal = when {
        dwelling.isLightSet || dwelling.bearer == null -> work
        siege.order == ArmyOrder.STAND -> siege.orderPlace
        work != null && isLedTo(work, siege) -> work
        else -> placeToFollow(siege, unit)
    }
    companion.goTo(goal ?: PlaceDef(unit.x, unit.z), unit)
    // Not to take the light back from its player.
    companion.usesHands = work != null && atHand(companion)?.view?.action in COMPANION_ACTIONS
}

/** Where it would use its hands: on the light that lies there, or on the hearth if it carries it. */
private fun World.placeToWork(dwelling: DwellingState, companion: Hero, light: UnitState): PlaceDef? = when {
    dwelling.isLightSet -> null
    dwelling.bearer == null -> PlaceDef(light.x, light.z)
    dwelling.bearer === companion -> hearth(dwelling)
    else -> null
}

private fun SiegeState.player(): Hero? = heroes.firstOrNull { !it.isCompanion }

/** Its player is near the [hearth], or nobody plays. */
private fun World.isLedTo(hearth: PlaceDef, siege: SiegeState): Boolean {
    val player = siege.player() ?: return true
    val unit = unitOf(player)
    return unit != null && distance(unit.x, unit.z, hearth.x, hearth.z) <= Tuning.COMPANION_HEARTH
}

/** Behind its player; null to stay: it is near enough, or it waits at the foot of the walls. */
private fun World.placeToFollow(siege: SiegeState, unit: UnitState): PlaceDef? = siege.player()
    ?.let { unitOf(it) }
    ?.takeIf { it.elevation == 0.0 && distance(unit.x, unit.z, it.x, it.z) > Tuning.COMPANION_NEAR }
    ?.let { PlaceDef(it.x, it.z) }

private fun Hero.goTo(place: PlaceDef, unit: UnitState) {
    val dx = place.x - unit.x
    val dz = place.z - unit.z
    if (dx != 0.0 || dz != 0.0) yaw = EngineMath.atan2(dz, dx)
    x = place.x
    z = place.z
    elevation = 0.0
}
