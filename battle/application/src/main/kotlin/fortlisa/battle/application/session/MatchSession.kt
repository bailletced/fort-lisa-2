package fortlisa.battle.application.session

import fortlisa.battle.application.port.TraceHeader
import fortlisa.battle.application.port.TraceSink
import fortlisa.battle.application.reader.ResolvedScenario
import fortlisa.battle.application.replay.Expected
import fortlisa.battle.application.replay.RecordedCommand
import fortlisa.battle.application.replay.Replay
import fortlisa.battle.application.replay.ReplayFormat
import fortlisa.battle.domain.api.Command
import fortlisa.battle.domain.api.Match
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.MatchView
import fortlisa.battle.domain.api.StartBattle
import fortlisa.battle.domain.api.TickOutput

/** The only way, outside domain tests, to run a Match: used by the CLI and the server (contracts.md C5). */
class MatchSession(
    private val scenario: ResolvedScenario,
    private val seed: Long,
    private val engineVersion: String,
    debug: Boolean = false,
    trace: TraceSink? = null,
) {
    private val aggregate = Match(scenario.definition, seed, debug)
    private val commands = ArrayList<RecordedCommand>()
    private val hashes = LinkedHashMap<Int, Long>()
    private val teamStatsTally = TeamStatsTally()
    private var activeSink: TraceSink? = null

    init {
        if (trace != null) startTrace(trace)
    }

    /** Never the aggregate itself: a view that delegates to it, so that no cast reaches Match. */
    val match: MatchView = object : MatchView by aggregate {}

    /** Mid-match: header.firstTick = tick + 1; calls stopTrace() first; no effect after ENDED. */
    fun startTrace(sink: TraceSink) {
        if (aggregate.phase == MatchPhase.ENDED) return
        stopTrace()
        activeSink = sink
        val definition = scenario.definition
        writeTrace {
            header(
                TraceHeader(
                    engineVersion = engineVersion,
                    seed = seed,
                    scenarioId = definition.scenario.id,
                    scenarioSha256 = scenario.fingerprints.scenarioSha256,
                    definition = definition,
                    firstTick = aggregate.tick + 1,
                ),
            )
        }
    }

    /** A sink that fails is closed and dropped before its exception goes on: the battle can continue without it. */
    private fun writeTrace(write: TraceSink.() -> Unit) {
        val sink = activeSink ?: return
        activeSink = null
        var written = false
        try {
            sink.write()
            written = true
        } finally {
            if (!written) sink.close()
        }
        activeSink = sink
    }

    /** close() of the active sink, without an `end` line; no effect without one. */
    fun stopTrace() {
        activeSink?.close()
        activeSink = null
    }

    /** Recorded with its application tick (tick + 1). */
    fun submit(command: Command) {
        aggregate.submit(command)
        commands += RecordedCommand(tick = aggregate.tick + 1, playerId = command.playerId, type = typeOf(command))
    }

    /**
     * match.step(); sink.tick(output); remembers the hash of ticks that are multiples of 100;
     * if the phase becomes ENDED: sink.end(result, stats) then sink.close().
     * TeamStats accumulate from the events, with an id → team table (removed units count).
     */
    fun step(): TickOutput {
        val output = aggregate.step()
        teamStatsTally.record(output)
        writeTrace { tick(output) }
        if (output.tick % HASH_PERIOD == 0) hashes[output.tick] = output.stateHash
        if (output.phase == MatchPhase.ENDED) {
            writeTrace { end(checkNotNull(aggregate.result), teamStatsTally.stats(output)) }
            stopTrace()
        }
        return output
    }

    /** expected is filled when phase == ENDED. */
    fun toReplay(): Replay = Replay(
        format = ReplayFormat.VERSION,
        engineVersion = engineVersion,
        seed = seed,
        arenaId = scenario.definition.arena.id,
        fingerprints = scenario.fingerprints,
        scenarioId = scenario.definition.scenario.id,
        // Recorded in submission order with a non-decreasing tick: already sorted by tick, then origin.
        commands = commands.toList(),
        expected = aggregate.result?.let { result ->
            Expected(
                endTick = result.endTick,
                winner = result.winner,
                reason = result.reason,
                finalHash = aggregate.stateHash,
                hashes = LinkedHashMap(hashes),
            )
        },
    )

    private fun typeOf(command: Command): String = when (command) {
        is StartBattle -> ReplayFormat.START_BATTLE
    }
}

/** Expected.hashes holds the ticks 0, 100, 200… (docs/data-formats.md §Replay). */
internal const val HASH_PERIOD = 100
