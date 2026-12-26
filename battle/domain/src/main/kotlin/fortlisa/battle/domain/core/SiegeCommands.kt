package fortlisa.battle.domain.core

import fortlisa.battle.domain.api.ArmyOrder
import fortlisa.battle.domain.api.HeroStrike
import fortlisa.battle.domain.api.Interact
import fortlisa.battle.domain.api.JoinSiege
import fortlisa.battle.domain.api.LeaveSiege
import fortlisa.battle.domain.api.MoveHero
import fortlisa.battle.domain.api.OrderArmy
import fortlisa.battle.domain.api.SiegeCommand
import fortlisa.battle.domain.def.Place
import fortlisa.battle.domain.def.PlaceDef
import fortlisa.battle.domain.def.SiegeDef
import fortlisa.battle.domain.math.EngineMath
import fortlisa.battle.domain.tuning.Tuning

/** Phase 1 (engine.md §11): notes what the player asks; the systems act on it. */
internal fun World.apply(command: SiegeCommand) {
    val siege = siege?.takeIf { command.playerId != Hero.COMPANION_ID } ?: return
    val hero = siege.heroOf(command.playerId)
    if (hero == null) {
        if (command is JoinSiege) siege.heroes += Hero(command.playerId)
        return
    }
    val unit = hero.unitId?.let { unit(it) }?.takeIf { it.alive }
    if (command is LeaveSiege) {
        unit?.hp = 0.0
        siege.heroes -= hero
    } else if (unit != null) {
        obey(command, siege, hero, unit)
    }
}

private fun World.obey(command: SiegeCommand, siege: SiegeState, hero: Hero, unit: UnitState) = when (command) {
    is JoinSiege, is LeaveSiege -> Unit
    is MoveHero -> move(hero, unit, command)
    is HeroStrike -> ask(hero, unit, command.ability)
    is Interact -> hero.usesHands = true
    is OrderArmy -> siege.give(command.order, unit, this)
}

private fun World.move(hero: Hero, unit: UnitState, command: MoveHero) {
    val isPlace = command.x.isFinite() && command.z.isFinite() && command.elevation.isFinite()
    // Written so that a NaN is refused.
    if (!isPlace || !(EngineMath.abs(command.yaw) <= EngineMath.PI)) return
    hero.yaw = command.yaw
    if (!standsSomewhere(unit, command)) return
    hero.x = command.x
    hero.z = command.z
    hero.elevation = command.elevation
}

/**
 * Whether the player stands on something there, give or take a jump: the ground, the top of a wall, or any height of a
 * ladder. The hero could not follow into the air. The place may still be too close to a wall for the unit, which then
 * stops before it.
 */
private fun World.standsSomewhere(unit: UnitState, command: MoveHero): Boolean {
    val isInside = command.x >= 0.0 && command.x < arena.sizeX && command.z >= 0.0 && command.z < arena.sizeZ
    if (!isInside) return false
    val footing = nav.pathsOf(unit.def).grid.footingAt(command.x, command.z)
    val isBelow = footing.isTop && command.elevation < footing.height - Tuning.HERO_JUMP
    return !isBelow && command.elevation <= footing.height + Tuning.HERO_JUMP
}

/**
 * The shockwave wins over a blow still waiting, and a basic blow does not replace the shockwave asked just before.
 */
private fun ask(hero: Hero, unit: UnitState, strike: Int) {
    if (strike != Hero.BLOW && strike != Hero.SHOCKWAVE) return
    if (unit.cooldowns[hero.abilityOf(strike)] > Tuning.HERO_STRIKE_WAIT) return
    if (strike >= (hero.strike ?: Hero.BLOW)) hero.strike = strike
}

private fun SiegeState.give(order: ArmyOrder, unit: UnitState, world: World) {
    this.order = order
    orderedBy = unit.hero
    orderPlace = when (order) {
        ArmyOrder.RALLY, ArmyOrder.STAND -> PlaceDef(unit.x, unit.z)
        ArmyOrder.ASSAULT -> Place.find(world.arena, Place.ENEMY_BASE, SiegeDef.DEFENDERS)
    }
}
