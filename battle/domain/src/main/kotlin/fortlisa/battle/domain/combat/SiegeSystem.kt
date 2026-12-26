package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.ArmyOrder
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.api.UnitSpawned
import fortlisa.battle.domain.core.Hero
import fortlisa.battle.domain.core.SiegeState
import fortlisa.battle.domain.core.TickSystem
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.core.deploy
import fortlisa.battle.domain.def.ArmyEntry
import fortlisa.battle.domain.def.PlaceDef
import fortlisa.battle.domain.def.SiegeDef
import fortlisa.battle.domain.def.WaveDef

/** End of phase 1: who joins the battle at this tick, and where the army rallies (engine.md §11). */
class SiegeSystem : TickSystem {
    override fun run(world: World) {
        val siege = world.siege ?: return
        for (i in 0 until siege.heroes.size) bringBack(world, siege, siege.heroes[i])
        follow(world, siege)
        val wave = siege.def.waves.getOrNull(siege.wavesSent)
        if (wave != null && !world.hasLivingUnit(SiegeDef.ATTACKERS)) awaitWave(world, siege, wave)
    }

    /** A hero falls, waits, then appears again; a new one appears at once. */
    private fun bringBack(world: World, siege: SiegeState, hero: Hero) {
        val unitId = hero.unitId
        if (unitId != null) {
            if (world.unit(unitId)?.alive == true) return
            hero.unitId = null
            hero.strike = null
            hero.respawnTicks = siege.def.hero.respawnTicks
        }
        if (hero.respawnTicks > 0) {
            hero.respawnTicks -= 1
        } else {
            appear(world, siege, hero)
        }
    }

    private fun appear(world: World, siege: SiegeState, hero: Hero) {
        world.reinforce(siege.def.hero.entry, SiegeDef.DEFENDERS, hero)
        val unit = world.units.last()
        hero.unitId = unit.id
        hero.x = unit.x
        hero.z = unit.z
        hero.elevation = unit.elevation
        hero.yaw = unit.yaw
    }

    /** The army rallies to where the hero is now, or where it fell. */
    private fun follow(world: World, siege: SiegeState) {
        if (siege.order != ArmyOrder.RALLY) return
        val unit: UnitState = siege.orderedBy?.unitId?.let { world.unit(it) } ?: return
        val place = siege.orderPlace
        if (place == null || place.x != unit.x || place.z != unit.z) siege.orderPlace = PlaceDef(unit.x, unit.z)
    }

    /** The rest starts when the last attacker is dead, and the wave arrives when it is over. */
    private fun awaitWave(world: World, siege: SiegeState, wave: WaveDef) {
        val isWaveBeaten = siege.restTicks == null
        if (isWaveBeaten) heal(world, siege)
        val left = siege.restTicks ?: wave.restTicks
        if (left > 0) {
            siege.restTicks = left - 1
        } else {
            siege.wavesSent += 1
            siege.restTicks = null
            for (entry in wave.army) world.reinforce(entry, SiegeDef.ATTACKERS)
        }
    }

    /** A wave beaten restores the heroes: otherwise, falling would be the way to heal. */
    private fun heal(world: World, siege: SiegeState) {
        for (hero in siege.heroes) hero.unitId?.let { world.unit(it) }?.let { it.hp = it.def.hp }
    }
}

/** Like [deploy], during the battle: the newcomers are announced. */
private fun World.reinforce(entry: ArmyEntry, team: Team, hero: Hero? = null) {
    val before = units.size
    deploy(entry, team, hero)
    for (i in before until units.size) events += UnitSpawned(units[i].id)
}

internal fun World.hasLivingUnit(team: Team): Boolean {
    for (i in 0 until units.size) if (units[i].alive && units[i].team == team) return true
    return false
}
