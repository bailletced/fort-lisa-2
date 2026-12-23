package fortlisa.battle.application.port

import fortlisa.battle.domain.api.MatchResult
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.def.MatchDefinition

/** Implemented by battle:infra-trace (docs/data-formats.md §Trace). */
interface TraceSink {
    fun header(header: TraceHeader)

    fun tick(output: TickOutput)

    fun end(result: MatchResult, stats: Map<Team, TeamStats>)

    fun close()
}

data class TraceHeader(
    val engineVersion: String,
    val seed: Long,
    val scenarioId: String,
    val scenarioSha256: String,
    val definition: MatchDefinition,
    val firstTick: Int,
)

data class TeamStats(
    /** Living units at the end. */
    val survivors: Int,
    /** Sum of the Damaged.amount dealt by the team, overkill included. */
    val damageDealt: Double,
    /** Died events whose killerId belongs to the team. */
    val kills: Int,
)
