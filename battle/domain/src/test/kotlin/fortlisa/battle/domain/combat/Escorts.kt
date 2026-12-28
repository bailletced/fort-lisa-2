package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.AtHand
import fortlisa.battle.domain.api.DwellingView
import fortlisa.battle.domain.api.HeroView
import fortlisa.battle.domain.api.Interact
import fortlisa.battle.domain.api.Interacted
import fortlisa.battle.domain.api.JoinSiege
import fortlisa.battle.domain.api.Match
import fortlisa.battle.domain.api.MoveHero
import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.api.UnitView
import fortlisa.battle.domain.def.MatchDefinition
import kotlin.math.hypot
import kotlin.test.assertNotNull

// Escorts of a light (engine.md §12), as their players live them: player 7, and player 8.

fun soloEscort(definition: MatchDefinition): Match = siegeMatch(definition, JoinSiege(7)).apply { step() }

fun duoEscort(definition: MatchDefinition): Match = siegeMatch(definition, JoinSiege(7), JoinSiege(8)).apply { step() }

/** Until the hero stands there. */
fun Match.walk(x: Double, z: Double, playerId: Int = 7, elevation: Double = 0.0): TickOutput {
    submit(MoveHero(playerId, x, z, elevation, yaw = 0.0))
    return playUntil { out -> out.hero(playerId)?.let { hypot(it.x - x, it.z - z) < 0.01 } ?: false }
}

/** The first tick where [isReached] is true, or a failure after 1 500 ticks. */
fun Match.playUntil(isReached: (TickOutput) -> Boolean): TickOutput {
    repeat(1500) {
        val output = step()
        if (isReached(output)) return output
    }
    error("never reached, tick $tick")
}

fun Match.useHands(playerId: Int = 7): TickOutput {
    submit(Interact(playerId))
    return step()
}

/** Hero 7 goes ahead of the light, which comes to the hearth. */
fun Match.setTheLight(): TickOutput {
    submit(MoveHero(7, x = 50.0, z = 12.0, elevation = 0.0, yaw = 0.0))
    return playUntil { it.escort.isLightSet }
}

/** The gift of the first altar, for each of [playerIds]: the wave waits for them. */
fun Match.chooseGifts(vararg playerIds: Int): TickOutput {
    for (playerId in playerIds) walk(56.0, 4.0, playerId)
    for (playerId in playerIds) submit(Interact(playerId))
    return step()
}

val TickOutput.escort: DwellingView get() = assertNotNull(siege?.dwelling)

val TickOutput.light: UnitView get() = type("banner").single()

fun TickOutput.heroView(playerId: Int = 7): HeroView = assertNotNull(siege).heroes.single { it.playerId == playerId }

fun TickOutput.atHand(playerId: Int = 7): AtHand? = heroView(playerId).atHand

fun TickOutput.interactions(): List<Interacted> = events.filterIsInstance<Interacted>()
