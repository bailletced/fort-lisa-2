package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.Command
import fortlisa.battle.domain.api.Match
import fortlisa.battle.domain.api.StartBattle
import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.api.UnitView
import fortlisa.battle.domain.def.ArmyEntry
import fortlisa.battle.domain.def.MatchDefinition

// What the siege tests share: how to play one, and how to read its outputs.

fun entry(unit: String, x: Double, z: Double = 20.0, count: Int = 1) =
    ArmyEntry(unit, atX = x, atZ = z, count = count, rows = 1, spacing = 1.0)

/** Its first step() is tick 0, in BATTLE, with [commands] applied. */
fun siegeMatch(definition: MatchDefinition, vararg commands: Command) = Match(definition, seed = 1).apply {
    submit(StartBattle(0))
    commands.forEach(::submit)
}

fun Match.play(ticks: Int): List<TickOutput> = List(ticks) { step() }

/** The unit of the hero of [playerId]; null from the tick after its fall until it comes back. */
fun TickOutput.hero(playerId: Int = 7): UnitView? =
    siege?.heroes?.first { it.playerId == playerId }?.unitId?.let { id -> units.first { it.id == id } }

fun TickOutput.type(unit: String): List<UnitView> = units.filter { it.type == unit }
