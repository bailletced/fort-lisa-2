package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.ArmyOrder
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.api.UnitSpawned
import fortlisa.battle.domain.core.DwellingState
import fortlisa.battle.domain.core.Hero
import fortlisa.battle.domain.core.SiegeState
import fortlisa.battle.domain.core.TickSystem
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.core.deploy
import fortlisa.battle.domain.def.ArmyEntry
import fortlisa.battle.domain.def.HeroDef
import fortlisa.battle.domain.def.PlaceDef
import fortlisa.battle.domain.def.SiegeDef
import fortlisa.battle.domain.def.WaveDef
import fortlisa.battle.domain.tuning.Tuning

/** End of phase 1: who joins the battle at this tick, and where the army rallies (engine.md §11 and §12). */
class SiegeSystem : TickSystem {
    override fun run(world: World) {
        val siege = world.siege ?: return
        val dwelling = siege.dwelling
        if (dwelling != null) world.keepCompanion(siege)
        for (i in 0 until siege.heroes.size) bringBack(world, siege, siege.heroes[i])
        if (dwelling != null) escort(world, siege, dwelling)
        follow(world, siege)
        val wave = siege.def.waves.getOrNull(siege.wavesSent)
        val isAwaited = dwelling == null || dwelling.isLightSet
        if (wave != null && isAwaited && !world.hasLivingAttacker()) awaitWave(world, siege, wave)
    }

    private fun escort(world: World, siege: SiegeState, dwelling: DwellingState) {
        world.driveCompanion(siege, dwelling)
        for (i in 0 until siege.heroes.size) world.useHands(siege.heroes[i])
        world.keepLight(dwelling)
    }

    /** A hero falls, waits, then appears again; a new one appears at once. */
    private fun bringBack(world: World, siege: SiegeState, hero: Hero) {
        val unitId = hero.unitId
        if (unitId != null) {
            if (world.unit(unitId)?.alive == true) return
            // Before it appears again, which may be at once: the light stays where it fell.
            siege.dwelling?.takeIf { it.bearer === hero }?.let { world.dropLight(it) }
            hero.unitId = null
            hero.strike = null
            hero.usesHands = false
            hero.respawnTicks = siege.defOf(hero).respawnTicks
        }
        if (hero.respawnTicks > 0) {
            hero.respawnTicks -= 1
        } else {
            appear(world, siege, hero)
        }
    }

    private fun SiegeState.defOf(hero: Hero): HeroDef =
        dwelling?.def?.companion?.takeIf { hero.isCompanion } ?: def.hero

    private fun appear(world: World, siege: SiegeState, hero: Hero) {
        world.reinforce(siege.defOf(hero).entry, SiegeDef.DEFENDERS, hero)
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
        siege.orderPlace = PlaceDef(unit.x, unit.z)
    }

    /** The rest starts when the last attacker is dead; the wave arrives once it is over and the gifts are chosen. */
    private fun awaitWave(world: World, siege: SiegeState, wave: WaveDef) {
        val isWaveBeaten = siege.restTicks == null
        if (isWaveBeaten) restore(world, siege)
        val left = siege.restTicks ?: wave.restTicks
        when {
            siege.heroes.any { it.offer.isNotEmpty() } -> siege.restTicks = left

            left > 0 -> siege.restTicks = left - 1

            else -> {
                siege.wavesSent += 1
                siege.restTicks = null
                for (entry in wave.army) world.reinforce(entry, SiegeDef.ATTACKERS)
            }
        }
    }

    /**
     * A wave beaten restores the heroes: otherwise, falling would be the way to heal. In a dwelling, it also mends the
     * light and brings gifts.
     */
    private fun restore(world: World, siege: SiegeState) {
        for (hero in siege.heroes) world.unitOf(hero)?.let { it.hp = it.def.hp }
        if (siege.dwelling == null || siege.wavesSent == 0) return
        world.light()?.let { it.mend(it.def.hp * Tuning.LIGHT_MENDING) }
        for (hero in siege.heroes) if (!hero.isCompanion) world.offerGifts(hero)
    }
}

/** Like [deploy], during the battle: the newcomers are announced. */
internal fun World.reinforce(entry: ArmyEntry, team: Team, hero: Hero? = null) {
    val before = units.size
    deploy(entry, team, hero)
    for (i in before until units.size) events += UnitSpawned(units[i].id)
}

internal fun World.hasLivingUnit(team: Team): Boolean {
    for (i in 0 until units.size) if (units[i].alive && units[i].team == team) return true
    return false
}

/** One that must die for the wave to be beaten: in a dwelling, those there from the start do not count. */
internal fun World.hasLivingAttacker(): Boolean {
    val lastLurkerId = siege?.dwelling?.lastLurkerId ?: 0
    for (i in 0 until units.size) {
        val unit = units[i]
        if (unit.id > lastLurkerId && unit.alive && unit.team == SiegeDef.ATTACKERS) return true
    }
    return false
}

/** Those of the current wave still alive. */
internal fun World.livingAttackers(): Int {
    val lastLurkerId = siege?.dwelling?.lastLurkerId ?: 0
    return units.count { it.id > lastLurkerId && it.alive && it.team == SiegeDef.ATTACKERS }
}
