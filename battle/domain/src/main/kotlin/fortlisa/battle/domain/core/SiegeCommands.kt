package fortlisa.battle.domain.core

import fortlisa.battle.domain.api.ArmyOrder
import fortlisa.battle.domain.api.HeroStrike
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
    val siege = siege ?: return
    val hero = siege.heroOf(command.playerId)
    if (hero == null) {
        if (command is JoinSiege) siege.heroes += Hero(command.playerId)
        return
    }
    val unit = hero.unitId?.let { unit(it) }?.takeIf { it.alive }
    if (command is LeaveSiege) {
        unit?.hp = 0.0
        siege.heroes -= hero
    }
    if (unit != null) obey(command, siege, hero, unit)
}

private fun World.obey(command: SiegeCommand, siege: SiegeState, hero: Hero, unit: UnitState) = when (command) {
    is MoveHero -> move(hero, unit, command)
    is HeroStrike -> ask(hero, unit, command.ability)
    is OrderArmy -> siege.give(command.order, unit, this)
    is JoinSiege, is LeaveSiege -> Unit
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
 * At the height of the ground or of the wall there: a player in the middle of a jump from the
 * wall is nowhere the hero can follow. It may still be too close to a wall for the unit, which then stops before it.
 */
private fun World.standsSomewhere(unit: UnitState, command: MoveHero): Boolean {
    val arena = definition.arena
    val isInside = command.x >= 0.0 && command.x < arena.sizeX && command.z >= 0.0 && command.z < arena.sizeZ
    if (!isInside) return false
    val footing = nav.pathsOf(unit.def).grid.footingAt(command.x, command.z)
    val isBelow = footing.isTop && command.elevation < footing.height - Tuning.HERO_JUMP
    return !isBelow && command.elevation <= footing.height + Tuning.HERO_JUMP
}

/** The later ability in the list wins over one still waiting: a click must not swallow the skill asked just before. */
private fun ask(hero: Hero, unit: UnitState, ability: Int) {
    if (ability !in unit.cooldowns.indices || unit.cooldowns[ability] > Tuning.HERO_STRIKE_WAIT) return
    if (ability >= (hero.strike ?: 0)) hero.strike = ability
}

private fun SiegeState.give(order: ArmyOrder, unit: UnitState, world: World) {
    this.order = order
    orderedBy = unit.hero
    orderPlace = when (order) {
        ArmyOrder.RALLY, ArmyOrder.STAND -> PlaceDef(unit.x, unit.z)
        ArmyOrder.ASSAULT -> Place.find(world.definition.arena, Place.ENEMY_BASE, SiegeDef.DEFENDERS)
    }
}
