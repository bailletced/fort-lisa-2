package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.EndReason
import fortlisa.battle.domain.api.MatchEnded
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.MatchResult
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.core.TickSystem
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.def.SiegeDef

/** Phase 8: end of the match (engine.md §9). A lost banner wins over elimination, and elimination over timeout. */
class EndSystem : TickSystem {
    override fun run(world: World) {
        val redAlive = world.hasLivingUnit(Team.RED) || world.awaitsWave()
        val blueAlive = world.hasLivingUnit(Team.BLUE)
        val battleStart = checkNotNull(world.battleStartTick) { "EndSystem runs only in BATTLE" }
        val (winner, reason) = when {
            world.hasLostItsBanner() -> SiegeDef.ATTACKERS to EndReason.OBJECTIVE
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

    /** The attackers are not beaten while a wave is to come. */
    private fun World.awaitsWave(): Boolean = siege?.let { it.wavesSent < it.def.waves.size } ?: false

    private fun World.hasLostItsBanner(): Boolean {
        val banner = siege?.def?.banner ?: return false
        return units.none { it.alive && it.team == SiegeDef.DEFENDERS && it.def.id == banner }
    }
}
