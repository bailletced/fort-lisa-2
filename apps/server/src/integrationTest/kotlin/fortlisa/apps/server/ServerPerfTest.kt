package fortlisa.apps.server

import fortlisa.apps.server.render.wsee.WseeModelPack
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.util.Locale
import kotlin.test.assertTrue

/**
 * ADR 0013, ServerPerfTest: `stress-100v100` through MatchRunner and RenderDriver, up to 3 600 ticks (ADR 0013: the
 * scenario lasts at least 1 000 ticks), with PlaceholderRenderer. Each measure is a whole server tick (the MatchRunner
 * task, the entity ticks, the packets queued for one viewer), so the ADR's bound on the task alone holds a fortiori;
 * the test connection keeps the packets as objects, so their encoding and the network are not measured.
 *
 * A whole first battle warms the JIT up, first contact and deaths included; then `/battle reset` starts the measured
 * battle, from its session-start tick (200 spawns) to its end. Measured on the dev container: placeholder mean
 * ~0.2 ms and p99 ~0.5 ms, about 100 times under the ADR 0013 gate (mean < 25 ms, p99 < 50 ms), which it asserts.
 *
 * The same battle with the WSEE models of stream H (the ADR 0015 follow-up) only reports its figures and guards
 * against a regression of an order of magnitude, like WseeRendererPerfTest: mean ~1.2 ms and p99 ~5 ms, ten times
 * under the gate, but its session-start tick (200 models built) reaches ~120 ms and the WSEE animation tasks make it
 * noisier on a shared machine, so the ADR 0013 gate is asserted on the placeholder run only (ADR 0015 §Mesures).
 */
@EnvTest
@Tag("perf")
internal class ServerPerfTest {
    @Test
    fun `stress-100v100 runs at 20 TPS with the placeholder renderer`(env: Env) {
        val traceFiles = RecordingTraceFiles(keepOutputs = false)
        val bench = measure(ServerHarness(env, traceFiles), traceFiles, renderer = "placeholder")

        assertTrue(bench.meanMs < MEAN_BUDGET_MS, "mean ${bench.meanMs} ms")
        assertTrue(bench.p99Ms < P99_BUDGET_MS, "p99 ${bench.p99Ms} ms")
    }

    @Test
    fun `stress-100v100 with the WSEE models reports its figures and stays within a loose bound`(
        env: Env,
        @TempDir packDir: Path,
    ) {
        WseeModelPack.load(Path.of("assets/models"), packDir)
        val traceFiles = RecordingTraceFiles(keepOutputs = false)
        val bench = measure(ServerHarness(env, traceFiles, hasModel = { true }), traceFiles, renderer = "wsee")

        val maxMeanMs = if (System.getenv("CI") == "true") WSEE_MAX_MEAN_MS_CI else WSEE_MAX_MEAN_MS
        assertTrue(bench.meanMs < maxMeanMs, "mean ${bench.meanMs} ms")
    }

    private fun measure(harness: ServerHarness, traceFiles: RecordingTraceFiles, renderer: String): Bench {
        harness.type("scenario load stress-100v100", "battle start")
        harness.tickUntil { harness.chatLines().any { it.startsWith("RESULT") } } // the warm-up battle
        // The measured battle: its trace tells when it ends.
        harness.type("battle reset", "trace record on", "battle start")

        val tickNanos = LongArray(MAX_TICKS)
        var played = 0
        while (played < MAX_TICKS && traceFiles.sinks.singleOrNull()?.closed != true) {
            val start = System.nanoTime()
            harness.tick()
            tickNanos[played++] = System.nanoTime() - start
        }

        val measured = tickNanos.copyOf(played).also { it.sort() }
        val bench = Bench(
            meanMs = measured.average() / NANOS_PER_MS,
            p99Ms = measured[played * PERCENT_99 / 100] / NANOS_PER_MS,
        )
        println(
            "SERVER_BENCH scenario=stress-100v100 renderer=$renderer ticks=$played mean_ms=${bench.meanMs.ms()} " +
                "p50_ms=${(measured[played / 2] / NANOS_PER_MS).ms()} p99_ms=${bench.p99Ms.ms()} " +
                "max_ms=${(measured.last() / NANOS_PER_MS).ms()}",
        )
        assertTrue(played >= MIN_TICKS, "only $played ticks played")
        return bench
    }

    private fun Double.ms() = String.format(Locale.ROOT, "%.2f", this)

    private class Bench(val meanMs: Double, val p99Ms: Double)

    private companion object {
        const val MAX_TICKS = 3600
        const val MIN_TICKS = 1000
        const val PERCENT_99 = 99
        const val NANOS_PER_MS = 1_000_000.0
        const val MEAN_BUDGET_MS = 25.0
        const val P99_BUDGET_MS = 50.0
        const val WSEE_MAX_MEAN_MS = 10.0
        const val WSEE_MAX_MEAN_MS_CI = 20.0
    }
}
