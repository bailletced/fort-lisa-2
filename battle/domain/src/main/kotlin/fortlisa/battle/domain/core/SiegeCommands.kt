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
    when (command) {
        is JoinSiege -> Unit

        is LeaveSiege -> {
            unit?.hp = 0.0
            siege.heroes -= hero
        }

        is MoveHero -> unit?.let { move(hero, it, command) }

        is HeroStrike -> unit?.let { ask(hero, it, command.ability) }

        is OrderArmy -> unit?.let { siege.give(command.order, it, this) }
    }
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
    val arena = definition.arena
    val isInside = command.x >= 0.0 && command.x < arena.sizeX && command.z >= 0.0 && command.z < arena.sizeZ
    if (!isInside) return false
    val footing = nav.pathsOf(unit.def).grid.footingAt(command.x, command.z)
    val isBelow = footing.isTop && command.elevation < footing.height - Tuning.HERO_JUMP
    return !isBelow && command.elevation <= footing.height + Tuning.HERO_JUMP
}

/**
 * The later ability in the list wins over one still waiting: a basic blow must not replace the shockwave asked just
 * before.
 */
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
