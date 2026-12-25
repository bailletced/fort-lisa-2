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
    when (command) {
        is JoinSiege -> if (hero == null) siege.heroes += Hero(command.playerId)
        is LeaveSiege -> if (hero != null) dismiss(siege, hero)
        is MoveHero -> livingUnitOf(hero)?.let { move(checkNotNull(it.hero), it, command) }
        is HeroStrike -> livingUnitOf(hero)?.let { ask(checkNotNull(it.hero), it, command.ability) }
        is OrderArmy -> livingUnitOf(hero)?.let { siege.give(command.order, it, this) }
    }
}

private fun World.livingUnitOf(hero: Hero?): UnitState? = hero?.unitId?.let { unit(it) }?.takeIf { it.alive }

private fun World.dismiss(siege: SiegeState, hero: Hero) {
    livingUnitOf(hero)?.hp = 0.0
    siege.heroes -= hero
}

/**
 * The place counts only if the unit could stand there: a player in the middle of a jump from the wall is nowhere the
 * hero can follow.
 */
private fun World.move(hero: Hero, unit: UnitState, command: MoveHero) {
    val arena = definition.arena
    val isInside = command.x >= 0.0 && command.x < arena.sizeX && command.z >= 0.0 && command.z < arena.sizeZ
    // Written so that a NaN is refused.
    if (!isInside || !(EngineMath.abs(command.yaw) <= EngineMath.PI)) return
    hero.yaw = command.yaw
    val footing = nav.pathsOf(unit.def).grid.footingAt(command.x, command.z)
    val isBelow = footing.isTop && command.elevation < footing.height - Tuning.HERO_JUMP
    if (isBelow || !(command.elevation <= footing.height + Tuning.HERO_JUMP)) return
    hero.x = command.x
    hero.z = command.z
    hero.elevation = command.elevation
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
