package fortlisa.apps.server

import fortlisa.battle.application.port.TeamStats
import fortlisa.battle.application.port.TraceHeader
import fortlisa.battle.application.port.TraceSink
import fortlisa.battle.domain.api.MatchResult
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.api.TickOutput

/**
 * Fake TraceSink that records every call. Stand-in, with the same members, for the `RecordingTraceSink` that stream D
 * adds to the testFixtures of battle:application (docs/test-strategy.md §Doublures): delete this file and import that
 * one once D has merged.
 */
internal class RecordingTraceSink(private val keepOutputs: Boolean = true) : TraceSink {
    sealed interface Call {
        data class Header(val header: TraceHeader) : Call

        data class Tick(val tick: Int, val stateHash: Long) : Call

        data class End(val result: MatchResult, val stats: Map<Team, TeamStats>) : Call

        data object Close : Call
    }

    private val recorded = ArrayList<Call>()
    private val recordedOutputs = ArrayList<TickOutput>()

    val calls: List<Call> get() = recorded.toList()
    val outputs: List<TickOutput> get() = recordedOutputs.toList()
    val header: TraceHeader? get() = recorded.filterIsInstance<Call.Header>().lastOrNull()?.header
    val end: Call.End? get() = recorded.filterIsInstance<Call.End>().lastOrNull()
    val hashes: List<Long> get() = recorded.filterIsInstance<Call.Tick>().map { it.stateHash }
    val ticks: List<Int> get() = recorded.filterIsInstance<Call.Tick>().map { it.tick }
    val closed: Boolean get() = recorded.lastOrNull() == Call.Close

    override fun header(header: TraceHeader) {
        recorded += Call.Header(header)
    }

    override fun tick(output: TickOutput) {
        recorded += Call.Tick(output.tick, output.stateHash)
        if (keepOutputs) recordedOutputs += output
    }

    override fun end(result: MatchResult, stats: Map<Team, TeamStats>) {
        recorded += Call.End(result, stats)
    }

    override fun close() {
        recorded += Call.Close
    }
}
