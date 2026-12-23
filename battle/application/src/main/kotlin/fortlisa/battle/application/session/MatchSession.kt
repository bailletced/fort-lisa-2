package fortlisa.battle.application.session

import fortlisa.battle.application.port.TraceSink
import fortlisa.battle.application.reader.ResolvedScenario
import fortlisa.battle.application.replay.Replay
import fortlisa.battle.domain.api.Command
import fortlisa.battle.domain.api.MatchView
import fortlisa.battle.domain.api.TickOutput

/** The only way, outside domain tests, to run a Match: used by the CLI and the server (contracts.md C5). */
class MatchSession(
    scenario: ResolvedScenario,
    seed: Long,
    engineVersion: String,
    debug: Boolean = false,
    trace: TraceSink? = null,
) {
    /** Never the aggregate itself. */
    val match: MatchView get() = TODO("stream D")

    /** Mid-match: header.firstTick = tick + 1; calls stopTrace() first; no effect after ENDED. */
    fun startTrace(sink: TraceSink): Unit = TODO("stream D")

    /** close() of the active sink, without an `end` line; no effect without one. */
    fun stopTrace(): Unit = TODO("stream D")

    /** Recorded with its application tick (tick + 1). */
    fun submit(command: Command): Unit = TODO("stream D")

    /**
     * match.step(); sink.tick(output); remembers the hash of ticks that are multiples of 100;
     * if the phase becomes ENDED: sink.end(result, stats) then sink.close().
     * TeamStats accumulate from the events, with an id → team table (removed units count).
     */
    fun step(): TickOutput = TODO("stream D")

    /** expected is filled when phase == ENDED. */
    fun toReplay(): Replay = TODO("stream D")
}
