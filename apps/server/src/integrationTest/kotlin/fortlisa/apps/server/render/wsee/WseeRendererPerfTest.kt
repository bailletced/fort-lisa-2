package fortlisa.apps.server.render.wsee

import fortlisa.apps.server.ServerTestData
import fortlisa.battle.domain.api.DamageType
import fortlisa.battle.domain.api.Damaged
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.api.UnitView
import net.minestom.server.network.ConnectionState
import net.minestom.server.network.packet.PacketWriting
import net.minestom.server.network.packet.server.ServerPacket
import net.minestom.server.network.packet.server.play.EntityMetaDataPacket
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.lang.management.ManagementFactory
import java.nio.file.Path
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * ADR 0015 measurement: 200 models of 8 bones seen by one player, under a synthetic load (stream F's RenderDriver
 * and stress-100v100 are not merged yet). A measured tick is the renderer calls (C4 order) plus the Minestom tick,
 * which runs WSEE's animation tasks and hands the bone packets to the connection. The test connection keeps packets
 * as objects, so their encoding is measured apart (median of [RUNS] passes). The `WSEE_BENCH` line is what
 * ADR 0015 quotes: the median of [RUNS] runs, as ADR 0013 does. The gate checks that the work happened and a loose
 * bound on the mean only: the p99 depends on the machine's load.
 */
@EnvTest
@Tag("perf")
internal class WseeRendererPerfTest {
    @Test
    fun `200 animated models are rendered in a few milliseconds per tick`(env: Env, @TempDir packDir: Path) {
        val scene = WseeScene(env, packDir)
        val viewer = scene.connect()
        var tick = 0
        repeat(WARMUP_TICKS) {
            scene.play(tick, armyAt(tick), hitsAt(tick))
            tick++
        }

        val runs = List(RUNS) {
            val run = measureRun(scene, firstTick = tick)
            tick += MEASURED_TICKS
            run
        }
        // One collector per tick: the test connection copies its whole list on every packet it records.
        val packets = List(PACKET_SAMPLE_TICKS) {
            val received = viewer.received(ServerPacket::class.java) { scene.play(tick, armyAt(tick), hitsAt(tick)) }
            tick++
            received
        }.flatten()
        val kinds = packets.groupingBy { it.javaClass.simpleName }.eachCount().entries.sortedByDescending { it.value }
            .joinToString(",") { "${it.key}:${it.value / PACKET_SAMPLE_TICKS}" }
        val metadataPerTick = packets.count { it is EntityMetaDataPacket } / PACKET_SAMPLE_TICKS
        val bytesPerTick = packets.sumOf(::encodedSize) / PACKET_SAMPLE_TICKS // also warms the encoder up
        val encodeMs = List(RUNS) {
            val encodeStart = System.nanoTime()
            packets.forEach(::encodedSize)
            (System.nanoTime() - encodeStart) / NANOS_PER_MS / PACKET_SAMPLE_TICKS
        }.sorted()[RUNS / 2]

        fun median(measure: (Run) -> Double) = runs.map(measure).sorted()[RUNS / 2]
        val meanMs = median(Run::meanMs)
        println(
            "WSEE_BENCH models=$UNITS bones=${SpikeUnits.BONES} runs=$RUNS ticks_per_run=$MEASURED_TICKS " +
                "mean_ms=${meanMs.ms()} p50_ms=${median(Run::p50Ms).ms()} p95_ms=${median(Run::p95Ms).ms()} " +
                "p99_ms=${median(Run::p99Ms).ms()} max_ms=${median(Run::maxMs).ms()} " +
                "renderer_calls_ms=${median(Run::rendererMs).ms()} gc_pause_ms=${median(Run::gcPauseMs).ms()} " +
                "entities=${scene.instance.entities.size} packets_per_tick=${packets.size / PACKET_SAMPLE_TICKS} " +
                "metadata_per_tick=$metadataPerTick bytes_per_tick=$bytesPerTick " +
                "encode_ms_per_tick=${encodeMs.ms()} kinds=$kinds",
        )
        // Every model is still in the world (one entity per bone, plus the root), with the viewer.
        assertEquals(UNITS * (SpikeUnits.BONES + 1) + 1, scene.instance.entities.size)
        assertTrue(metadataPerTick >= MIN_METADATA_PER_TICK, "bone metadata packets per tick: $metadataPerTick")
        // CI runners are slower and shared: the bound there only catches a regression of an order of magnitude.
        val maxMeanMs = if (System.getenv("CI") == "true") MAX_MEAN_MS_CI else MAX_MEAN_MS
        assertTrue(meanMs < maxMeanMs, "mean tick $meanMs ms")
    }

    private fun measureRun(scene: WseeScene, firstTick: Int): Run {
        val tickNanos = LongArray(MEASURED_TICKS)
        var rendererNanos = 0L
        val gcBefore = gcPauseMillis()
        for (slot in 0 until MEASURED_TICKS) {
            val tick = firstTick + slot
            val output = ServerTestData.output(tick, armyAt(tick), hitsAt(tick))
            val start = System.nanoTime()
            scene.driver.apply(output, scene.unitTypes)
            val applied = System.nanoTime()
            scene.tickServer()
            tickNanos[slot] = System.nanoTime() - start
            rendererNanos += applied - start
        }
        tickNanos.sort()
        return Run(tickNanos, rendererNanos / NANOS_PER_MS / MEASURED_TICKS, (gcPauseMillis() - gcBefore).toDouble())
    }

    /**
     * Ids 1–150 march: on a 40-tick cycle staggered by id, 15 ticks of `slash` standing still (WINDUP then
     * RECOVER), then 25 ticks of `walk` at 0.2 block per tick (4 blocks/s), back and forth over 8 blocks so that the
     * army stays in the loaded chunks; their yaw changes on every tick. Ids 151–200 hold their ground and strike
     * every 20 ticks (8 of WINDUP, 12 of RECOVER), facing a fixed direction: their position never changes.
     */
    private fun armyAt(tick: Int): List<UnitView> = List(UNITS) { index ->
        val id = index + 1
        val home = SpikeUnits.view(id = id, x = (index % COLUMNS) * SPACING, z = (index / COLUMNS) * SPACING)
        if (id > MARCHING_UNITS) striking(home, tick) else marching(home, tick)
    }

    private fun marching(home: UnitView, tick: Int): UnitView {
        val phase = (tick + home.id) % MARCH_CYCLE
        val walkedTicks = (tick + home.id) / MARCH_CYCLE * WALK_TICKS + maxOf(0, phase - SpikeUnits.SLASH_TICKS)
        val distance = walkedTicks * STEP % (2 * LANE)
        val yaw = ((home.id * YAW_SPREAD + tick * YAW_TURN) % FULL_TURN - HALF_TURN) * PI / HALF_TURN
        val moved = home.copy(x = home.x + LANE - abs(distance - LANE), yaw = yaw)
        return when {
            phase < WINDUP_TICKS -> moved.attacking(UnitStateKind.WINDUP, tick - phase)
            phase < SpikeUnits.SLASH_TICKS -> moved.attacking(UnitStateKind.RECOVER, tick - phase)
            else -> moved.copy(animationStartTick = tick - phase + SpikeUnits.SLASH_TICKS)
        }
    }

    private fun striking(home: UnitView, tick: Int): UnitView {
        val phase = (tick + home.id) % STRIKE_CYCLE
        val state = if (phase < WINDUP_TICKS) UnitStateKind.WINDUP else UnitStateKind.RECOVER
        return home.attacking(state, tick - phase)
    }

    private fun UnitView.attacking(state: UnitStateKind, startTick: Int) =
        copy(state = state, animation = "slash", animationStartTick = startTick)

    /** One unit in ten is damaged each tick, by its neighbour. */
    private fun hitsAt(tick: Int) = (1..UNITS).filter { (it + tick) % HIT_PERIOD == 0 }.map { targetId ->
        val neighbourId = targetId % UNITS + 1
        Damaged(sourceId = neighbourId, targetId = targetId, amount = 1.0, type = DamageType.HACK, hpAfter = 119.0)
    }

    private fun encodedSize(packet: ServerPacket): Int =
        PacketWriting.allocateTrimmedPacket(ConnectionState.PLAY, packet, NO_COMPRESSION).writeIndex().toInt()

    /** Stop-the-world collections only: G1's concurrent cycle runs beside the tick thread. */
    private fun gcPauseMillis(): Long = ManagementFactory.getGarbageCollectorMXBeans()
        .filterNot { "Concurrent" in it.name }
        .sumOf { it.collectionTime }

    private fun Double.ms() = String.format(Locale.ROOT, "%.2f", this)

    /** One measured series: its tick durations (sorted), the renderer time per tick, the total of GC pauses. */
    private class Run(private val sortedTickNanos: LongArray, val rendererMs: Double, val gcPauseMs: Double) {
        val meanMs get() = sortedTickNanos.average() / NANOS_PER_MS
        val p50Ms get() = nearestRankMs(PERCENT_50)
        val p95Ms get() = nearestRankMs(PERCENT_95)
        val p99Ms get() = nearestRankMs(PERCENT_99)
        val maxMs get() = sortedTickNanos.last() / NANOS_PER_MS

        private fun nearestRankMs(percent: Int): Double =
            sortedTickNanos[ceil(sortedTickNanos.size * percent / 100.0).toInt() - 1] / NANOS_PER_MS
    }

    private companion object {
        const val UNITS = 200
        const val MARCHING_UNITS = 150
        const val COLUMNS = 20
        const val SPACING = 1.5
        const val STEP = 0.2 // blocks per tick: 4 blocks/s, a footman's speed
        const val LANE = 8.0
        const val MARCH_CYCLE = 40
        const val WALK_TICKS = MARCH_CYCLE - SpikeUnits.SLASH_TICKS
        const val STRIKE_CYCLE = 20
        const val WINDUP_TICKS = 8
        const val YAW_SPREAD = 37
        const val YAW_TURN = 11
        const val FULL_TURN = 360
        const val HALF_TURN = 180.0
        const val HIT_PERIOD = 10
        const val WARMUP_TICKS = 200
        const val RUNS = 5
        const val MEASURED_TICKS = 1000
        const val PACKET_SAMPLE_TICKS = 50
        const val PERCENT_50 = 50
        const val PERCENT_95 = 95
        const val PERCENT_99 = 99
        const val NANOS_PER_MS = 1_000_000.0
        const val NO_COMPRESSION = -1
        const val MIN_METADATA_PER_TICK = UNITS // about five bones per model per tick; only death moves the hip
        const val MAX_MEAN_MS = 10.0
        const val MAX_MEAN_MS_CI = 20.0
    }
}
