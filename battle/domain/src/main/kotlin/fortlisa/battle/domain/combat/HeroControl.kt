package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.AttackStarted
import fortlisa.battle.domain.api.BehaviorKind
import fortlisa.battle.domain.api.HeroStrike
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.core.Hero
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.UnitTrigger
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.core.movingClip
import fortlisa.battle.domain.core.waitingClip
import fortlisa.battle.domain.math.EngineMath
import fortlisa.battle.domain.nav.Footing
import fortlisa.battle.domain.nav.UnitPaths
import fortlisa.battle.domain.nav.distance
import fortlisa.battle.domain.tuning.Tuning

/** engine.md §11, in place of the decision. At most one transition per tick: none if it has just [resumed]. */
internal fun World.control(unit: UnitState, hero: Hero, resumed: Boolean) {
    if (hero.chainTicks > 0) hero.chainTicks -= 1 else hero.chained = null
    if (!resumed) act(unit, hero)
    steer(unit, hero)
}

/** A hero is always on its way, and strikes when its player asks. */
private fun World.act(unit: UnitState, hero: Hero) {
    if (unit.state == UnitStateKind.IDLE) {
        unit.chosenBehavior = BehaviorKind.ADVANCE
        adopt(unit, BehaviorKind.ADVANCE)
        fire(unit, UnitTrigger.MOVE)
    } else {
        strike(unit, hero)
    }
}

private fun World.strike(unit: UnitState, hero: Hero) {
    val strike = hero.strike ?: return
    val ability = hero.abilityOf(strike)
    val canStrike = unit.state == UnitStateKind.MOVING && !unit.footing.isLadder
    if (!canStrike || unit.cooldowns[ability] > 0) return
    hero.strike = null
    start(unit, ability)
    if (strike == HeroStrike.BLOW) chain(unit, hero, ability)
}

/** What the next blow will be, if its player goes on. */
private fun chain(unit: UnitState, hero: Hero, ability: Int) {
    val def = unit.def.abilities[ability]
    hero.chained = def.next?.let(unit.def::indexOf)
    hero.chainTicks = if (def.next == null) 0 else def.windupTicks + def.recoverTicks + Tuning.CHAIN_TICKS
}

private fun World.start(unit: UnitState, ability: Int) {
    unit.pendingAbility = ability
    unit.cooldowns[ability] = unit.def.abilities[ability].cooldownTicks
    fire(unit, UnitTrigger.START_ATTACK)
    events += AttackStarted(unit.id, targetId = null, unit.def.abilities[ability].id)
}

/** Towards where its player stands, even during a blow; only a knockback holds it. */
private fun World.steer(unit: UnitState, hero: Hero) {
    if (unit.state == UnitStateKind.KNOCKED_BACK) return unit.intent.hold()
    val paths = nav.pathsOf(unit.def)
    val standsOn = paths.grid.footingAt(hero.x, hero.z)
    // In the middle of a ladder, whichever side of it the player holds: the hero does not fit elsewhere.
    val x = if (standsOn.isLadder) EngineMath.floor(hero.x) + HALF_CELL else hero.x
    val z = if (standsOn.isLadder) EngineMath.floor(hero.z) + HALF_CELL else hero.z
    val left = distance(unit.x, unit.z, x, z)
    val isNear = left <= Tuning.HERO_NEAR && standsOn == unit.footing
    // Never slowed down near its goal: it would trail behind its player.
    unit.intent.approach(x, z, radius = 0.0, stop = -unit.def.radius - Tuning.ARRIVE_ZONE)
    when {
        standsOn.isLadder && isInSameCell(unit, hero) -> unit.intent.climb = endOfTheLadder(unit, hero, standsOn)
        !isNear -> followPlayer(unit, hero, standsOn, paths)
    }
    if (unit.state == UnitStateKind.MOVING) {
        switchClip(unit, if (left <= Tuning.HERO_STILL) unit.waitingClip() else unit.movingClip())
    }
}

private const val HALF_CELL = 0.5

/** By the way that any unit would take: through the gate, or up a ladder. */
private fun World.followPlayer(unit: UnitState, hero: Hero, standsOn: Footing, paths: UnitPaths) {
    val goal = unit.route.goal.set(hero.x, hero.z, Tuning.CELL_REACHED)
    if (!standsOn.isLadder) goal.between(standsOn.height, standsOn.height)
    paths.plan(unit.route, unit.x, unit.z, unit.footing)
    followRoute(unit)
}

/** Up or down, whichever brings it nearer to the height of its player; up to stay if they stand at the very top. */
private fun endOfTheLadder(unit: UnitState, hero: Hero, ladder: Footing): Footing {
    val isUp = hero.elevation > unit.elevation || hero.elevation >= ladder.height
    return if (isUp) Footing.top(ladder.height) else Footing.GROUND
}

private fun isInSameCell(unit: UnitState, hero: Hero): Boolean =
    EngineMath.floor(unit.x) == EngineMath.floor(hero.x) && EngineMath.floor(unit.z) == EngineMath.floor(hero.z)
