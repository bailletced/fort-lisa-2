package fortlisa.apps.server

import fortlisa.apps.server.render.wsee.WseeModelPack
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.util.Locale
import kotlin.test.assertTrue

/**
 * ADR 0013, ServerPerfTest: `stress-100v100` through MatchRunner and RenderDriver, up to 3 600 ticks (at least
 * 1 000), with PlaceholderRenderer, and with the WSEE models of stream H (the ADR 0015 follow-up). Each measure is a
 * whole server tick (the MatchRunner task, the entity ticks and WSEE's animation tasks, the packets queued for one
 * viewer): a superset of the task alone, so the ADR thresholds hold a fortiori. The test connection keeps the packets
 * as objects: their encoding and the network are not measured.
 *
 * A first session runs [WARMUP_TICKS] ticks so that the JIT has compiled the hot paths, which would otherwise weigh
 * on the first measured ticks; then `/battle reset` starts the measured battle, played to its end (1 311 ticks since
 * the J1 balancing; ADR 0013: the scenario lasts at least 1 000 ticks). Both renderers stay an order of magnitude
 * under the thresholds (mean < 25 ms, p99 < 50 ms): the margin absorbs a slower CI machine.
 */
@EnvTest
internal class ServerPerfTest {
    @Test
    fun `stress-100v100 runs at 20 TPS with the placeholder renderer`(env: Env) {
        val traceFiles = RecordingTraceFiles(keepOutputs = false)
        measure(ServerHarness(env, traceFiles), traceFiles, renderer = "placeholder")
    }

    @Test
    fun `stress-100v100 runs at 20 TPS with the WSEE models`(env: Env, @TempDir packDir: Path) {
        WseeModelPack.load(Path.of("assets/models"), packDir)
        val traceFiles = RecordingTraceFiles(keepOutputs = false)
        measure(ServerHarness(env, traceFiles, hasModel = { true }), traceFiles, renderer = "wsee")
    }

    private fun measure(harness: ServerHarness, traceFiles: RecordingTraceFiles, renderer: String) {
        harness.type("scenario load stress-100v100", "battle start")
        harness.tick(times = WARMUP_TICKS)
        // The measured battle: its trace tells when it ends.
        harness.type("battle reset", "trace record on", "battle start")
        harness.tickUntil { traceFiles.sinks.singleOrNull()?.ticks?.isNotEmpty() == true }
        val trace = traceFiles.sinks.single()

        val tickNanos = LongArray(MAX_TICKS)
        var played = 0
        while (played < MAX_TICKS && !trace.closed) {
            val start = System.nanoTime()
            harness.tick()
            tickNanos[played++] = System.nanoTime() - start
        }

        val measured = tickNanos.copyOf(played).also { it.sort() }
        val meanMs = measured.average() / NANOS_PER_MS
        val p99Ms = measured[played * PERCENT_99 / 100] / NANOS_PER_MS
        println(
            "SERVER_BENCH scenario=stress-100v100 renderer=$renderer ticks=$played mean_ms=${meanMs.ms()} " +
                "p50_ms=${(measured[played / 2] / NANOS_PER_MS).ms()} p99_ms=${p99Ms.ms()} " +
                "max_ms=${(measured.last() / NANOS_PER_MS).ms()}",
        )
        assertTrue(played >= MIN_TICKS, "only $played ticks played")
        assertTrue(meanMs < MEAN_BUDGET_MS, "mean $meanMs ms")
        assertTrue(p99Ms < P99_BUDGET_MS, "p99 $p99Ms ms")
    }

    private fun Double.ms() = String.format(Locale.ROOT, "%.2f", this)

    private companion object {
        const val WARMUP_TICKS = 100
        const val MAX_TICKS = 3600
        const val MIN_TICKS = 1000
        const val PERCENT_99 = 99
        const val NANOS_PER_MS = 1_000_000.0
        const val MEAN_BUDGET_MS = 25.0
        const val P99_BUDGET_MS = 50.0
    }
}
