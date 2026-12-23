package fortlisa.apps.cli

import fortlisa.battle.application.reader.ResolvedScenario
import fortlisa.battle.application.session.MatchSession
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.StartBattle
import java.util.Locale

/** Times a scenario through MatchSession, without trace (docs/tooling.md §CLI, ADR 0013). */
internal class Bench(
    private val scenario: ResolvedScenario,
    private val engineVersion: String,
    private val ticks: Int,
) {
    data class Measure(val ticksPlayed: Int, val msPerTickMedian: Double)

    /** One timed battle. */
    private data class Run(val ticksPlayed: Int, val nanos: Long) {
        val msPerTick: Double get() = nanos / NANOS_PER_MS / ticksPlayed
    }

    /** [warmup] untimed runs, then the median of [runs] timed ones. */
    fun measure(warmup: Int, runs: Int): Measure {
        repeat(warmup) { play() }
        val timed = List(runs) { play() }
        val msPerTick = timed.map { it.msPerTick }.sorted()
        val median = if (runs % 2 == 1) msPerTick[runs / 2] else (msPerTick[runs / 2 - 1] + msPerTick[runs / 2]) / 2
        return Measure(timed.first().ticksPlayed, median)
    }

    /** One battle from StartBattle up to [ticks] steps or its end. */
    private fun play(): Run {
        val session = MatchSession(scenario, scenario.definition.scenario.seed, engineVersion)
        session.submit(StartBattle(playerId = 0))
        var played = 0
        val start = System.nanoTime()
        while (played < ticks && session.match.phase != MatchPhase.ENDED) {
            session.step()
            played += 1
        }
        return Run(played, System.nanoTime() - start)
    }

    companion object {
        private const val NANOS_PER_MS = 1_000_000.0

        /** Four decimals, a dot whatever the locale. */
        fun format(msPerTick: Double): String = String.format(Locale.ROOT, "%.4f", msPerTick)
    }
}
