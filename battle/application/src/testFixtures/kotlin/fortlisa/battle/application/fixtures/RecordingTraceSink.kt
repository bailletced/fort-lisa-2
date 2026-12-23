package fortlisa.battle.application.fixtures

import fortlisa.battle.application.port.TeamStats
import fortlisa.battle.application.port.TraceHeader
import fortlisa.battle.application.port.TraceSink
import fortlisa.battle.domain.api.MatchResult
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.api.TickOutput

/**
 * Fake of TraceSink: records every call in order. [keepOutputs] = false keeps only the tick numbers and hashes,
 * for long battles whose outputs would not fit in a test JVM.
 */
class RecordingTraceSink(private val keepOutputs: Boolean = true) : TraceSink {
    /** One entry per call, in call order. */
    sealed interface Call {
        data class Header(val header: TraceHeader) : Call

        data class Tick(val tick: Int, val stateHash: Long) : Call

        data class End(val result: MatchResult, val stats: Map<Team, TeamStats>) : Call

        data object Close : Call
    }

    private val recorded = ArrayList<Call>()
    private val recordedOutputs = ArrayList<TickOutput>()

    val calls: List<Call> get() = recorded.toList()

    /** The TickOutputs received, in order; empty when keepOutputs is false. */
    val outputs: List<TickOutput> get() = recordedOutputs.toList()

    val header: TraceHeader? get() = recorded.filterIsInstance<Call.Header>().lastOrNull()?.header

    val end: Call.End? get() = recorded.filterIsInstance<Call.End>().lastOrNull()

    /** The state hash of each tick line, in order. */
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
