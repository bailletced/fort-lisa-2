package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.EndReason
import fortlisa.battle.domain.api.MatchEnded
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.MatchResult
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.core.TickSystem
import fortlisa.battle.domain.core.World

/** Phase 8: end of the match (engine.md §9). Elimination wins over timeout on the same tick. */
class EndSystem : TickSystem {
    override fun run(world: World) {
        var redAlive = false
        var blueAlive = false
        for (i in 0 until world.units.size) {
            val u = world.units[i]
            if (!u.alive) continue
            if (u.team == Team.RED) redAlive = true else blueAlive = true
        }
        val battleStart = checkNotNull(world.battleStartTick) { "EndSystem runs only in BATTLE" }
        val (winner, reason) = when {
            !redAlive || !blueAlive -> winnerOf(redAlive, blueAlive) to EndReason.ELIMINATION
            world.tick - battleStart == world.definition.scenario.maxTicks - 1 -> null to EndReason.TIMEOUT
            else -> return
        }
        world.phase = MatchPhase.ENDED
        world.events += MatchEnded(winner, reason)
        world.result = MatchResult(winner, world.tick, reason)
    }

    private fun winnerOf(redAlive: Boolean, blueAlive: Boolean): Team? = when {
        redAlive -> Team.RED
        blueAlive -> Team.BLUE
        else -> null
    }
}
