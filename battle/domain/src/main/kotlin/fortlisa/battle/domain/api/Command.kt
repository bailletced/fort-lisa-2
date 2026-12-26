package fortlisa.battle.domain.api

/** The only inputs of the engine (CLAUDE.md rule 2). */
sealed interface Command {
    val playerId: Int
}

/** Ignored outside DEPLOY. */
data class StartBattle(override val playerId: Int) : Command

/** What a player asks of a siege (engine.md §11): ignored outside one, and without a living hero where it needs one. */
sealed interface SiegeCommand : Command

/** The player takes part: a hero appears for them once the battle has started. */
data class JoinSiege(override val playerId: Int) : SiegeCommand

/** Their hero leaves the battle for good. */
data class LeaveSiege(override val playerId: Int) : SiegeCommand

/**
 * Where the player stands, [elevation] blocks above the ground, and looks ([yaw], engine.md §1). The hero goes there at
 * its own speed, by a way that it can take: the engine alone decides where it is.
 */
data class MoveHero(override val playerId: Int, val x: Double, val z: Double, val elevation: Double, val yaw: Double) :
    SiegeCommand

/**
 * Asks for [BLOW] or [SHOCKWAVE], where the hero looks; anything else is ignored. Dropped if its cooldown is too long
 * to wait for, or if the shockwave already waits (engine.md §11).
 */
data class HeroStrike(override val playerId: Int, val ability: Int) : SiegeCommand {
    companion object {
        // The first two abilities of the unit; a weapon found replaces the first (engine.md §12).
        const val BLOW = 0
        const val SHOCKWAVE = 1
    }
}

/** To every unit that obeys. The last order replaces the one before, whoever gave it. */
data class OrderArmy(override val playerId: Int, val order: ArmyOrder) : SiegeCommand

/** Uses the hands of the hero on what is within their reach ([HeroView.atHand]). */
data class Interact(override val playerId: Int) : SiegeCommand
