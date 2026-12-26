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
import kotlin.test.assertTrue

// Escorts of a light (engine.md §12), as their players live them: player 7, and player 8 when the companion must stay
// away.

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

/** Hero 7 takes the light where it lies, and sets it in the hearth. */
fun Match.setTheLight(): TickOutput {
    walk(53.0, 20.0)
    useHands()
    walk(50.0, 8.0)
    return useHands().also { assertTrue(it.escort.isLightSet) }
}

val TickOutput.escort: DwellingView get() = assertNotNull(siege?.dwelling)

val TickOutput.light: UnitView get() = type("banner").single()

fun TickOutput.heroView(playerId: Int = 7): HeroView = assertNotNull(siege).heroes.single { it.playerId == playerId }

fun TickOutput.atHand(playerId: Int = 7): AtHand? = heroView(playerId).atHand

fun TickOutput.interactions(): List<Interacted> = events.filterIsInstance<Interacted>()
