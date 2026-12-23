package fortlisa.apps.server

import fortlisa.battle.infra.content.YamlContentCatalog
import fortlisa.battle.infra.trace.JsonReplayReader
import net.minestom.server.coordinate.Pos
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import org.junit.jupiter.api.Test
import java.nio.file.Path
import java.util.Locale
import kotlin.test.assertTrue

/**
 * ADR 0013, ServerPerfTest: `stress-100v100` in the Env with PlaceholderRenderer, up to 3 600 ticks (at least 1 000).
 * Each measure is a whole server tick (env.tick()): the MatchRunner task plus the entity ticks and the packets to one
 * viewer, a superset of the task alone, so the ADR thresholds hold a fortiori. The load tick (arena generation, 200
 * spawns) is not a battle tick and is left out. Same thresholds locally and on CI.
 */
@EnvTest
internal class ServerPerfTest {
    @Test
    fun `stress-100v100 runs at 20 TPS with the placeholder renderer`(env: Env) {
        val traceFiles = RecordingTraceFiles(keepOutputs = false) // its trace tells when the battle ends
        val server = FortLisaServer(
            env.process(),
            YamlContentCatalog(Path.of("data")),
            engineVersion = "test",
            replayReader = JsonReplayReader(),
            traceFiles = traceFiles,
        )
        env.createConnection().connect(server.instance, Pos(64.0, 90.0, 40.0)) // flat-large seen from above
        val sender = RecordingSender()
        for (command in listOf("scenario load stress-100v100", "trace record on", "battle start")) {
            env.process().command().execute(sender, command)
        }
        env.tick()
        val trace = traceFiles.sinks.single()

        val tickNanos = LongArray(MAX_TICKS)
        var played = 0
        while (played < MAX_TICKS && !trace.closed) {
            val start = System.nanoTime()
            env.tick()
            tickNanos[played++] = System.nanoTime() - start
        }

        val measured = tickNanos.copyOf(played).also { it.sort() }
        val meanMs = measured.average() / NANOS_PER_MS
        val p99Ms = measured[played * PERCENT_99 / 100] / NANOS_PER_MS
        println(
            "SERVER_BENCH scenario=stress-100v100 ticks=$played mean_ms=${meanMs.ms()} " +
                "p50_ms=${(measured[played / 2] / NANOS_PER_MS).ms()} p99_ms=${p99Ms.ms()} " +
                "max_ms=${(measured.last() / NANOS_PER_MS).ms()}",
        )
        assertTrue(played >= MIN_TICKS, "only $played ticks played")
        assertTrue(meanMs < MEAN_BUDGET_MS, "mean $meanMs ms")
        assertTrue(p99Ms < P99_BUDGET_MS, "p99 $p99Ms ms")
    }

    private fun Double.ms() = String.format(Locale.ROOT, "%.2f", this)

    private companion object {
        const val MAX_TICKS = 3600
        const val MIN_TICKS = 1000
        const val PERCENT_99 = 99
        const val NANOS_PER_MS = 1_000_000.0
        const val MEAN_BUDGET_MS = 25.0
        const val P99_BUDGET_MS = 50.0
    }
}
