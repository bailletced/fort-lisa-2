package fortlisa.apps.server.render.wsee

import fortlisa.battle.domain.api.DamageType
import fortlisa.battle.domain.api.Damaged
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.api.UnitView
import net.minestom.server.coordinate.Pos
import net.minestom.server.network.ConnectionState
import net.minestom.server.network.packet.PacketWriting
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.lang.management.ManagementFactory
import java.nio.file.Path
import java.util.Locale
import kotlin.test.assertTrue

/**
 * ADR 0015 measurement: 200 models of 8 bones, all animated and moving, seen by one player. A tick is the renderer
 * calls (C4 order) plus the Minestom server tick that runs WSEE's animation tasks and flushes the bone packets.
 * The budget is the 20 TPS of ADR 0013 (p99 < 50 ms); the line `WSEE_BENCH` is what ADR 0015 quotes. The test
 * connection keeps packets as objects: their encoding and the network are not in the measure.
 */
@EnvTest
internal class WseeRendererPerfTest {
    @Test
    fun `200 animated models fit in the tick budget`(env: Env, @TempDir packDir: Path) {
        WseeModelPack.load(SpikeUnits.bbmodelDir, packDir)
        val instance = env.createFlatInstance()
        val connection = env.createConnection()
        val player = connection.connect(instance, Pos(COLUMNS / 2.0, SpikeUnits.FLOOR_Y + 1.0, -4.0))
        val renderer = WseeRenderer(instance).also { it.addViewer(player) }
        val driver = SpikeRenderDriver(renderer, mapOf(SpikeUnits.TYPE to SpikeUnits.soldier))
        val tickNanos = LongArray(MEASURED_TICKS)
        val rendererNanos = LongArray(MEASURED_TICKS)
        fun play(tick: Int, slot: Int?) {
            val output = SpikeUnits.output(tick, armyAt(tick), hitsAt(tick))
            val start = System.nanoTime()
            driver.apply(output)
            val applied = System.nanoTime()
            env.tick()
            if (slot == null) return
            tickNanos[slot] = System.nanoTime() - start
            rendererNanos[slot] = applied - start
        }

        for (tick in 0 until WARMUP_TICKS) play(tick, slot = null)
        val gcMillisBefore = gcMillis()
        for (slot in 0 until MEASURED_TICKS) play(WARMUP_TICKS + slot, slot)
        val gcMillis = gcMillis() - gcMillisBefore
        // Counted after the measured ticks: collecting the packets costs as much as the tick itself. Their uncompressed
        // size and encoding time stand for what a real connection adds.
        val packets = connection.trackIncoming()
        for (tick in 0 until PACKET_SAMPLE_TICKS) play(WARMUP_TICKS + MEASURED_TICKS + tick, slot = null)

        val sample = packets.collect()
        val encodeStart = System.nanoTime()
        val sampleBytes = sample.sumOf { packet ->
            PacketWriting.allocateTrimmedPacket(ConnectionState.PLAY, packet, NO_COMPRESSION).writeIndex()
        }
        val encodeMs = (System.nanoTime() - encodeStart) / NANOS_PER_MS / PACKET_SAMPLE_TICKS
        val packetKinds = sample.groupingBy { it.javaClass.simpleName }.eachCount().entries
            .sortedByDescending { it.value }.joinToString(",") { "${it.key}:${it.value / PACKET_SAMPLE_TICKS}" }

        tickNanos.sort()
        val p99Ms = tickNanos.percentileMs(PERCENT_99)
        println(
            "WSEE_BENCH models=$UNITS bones=${SpikeUnits.BONES} ticks=$MEASURED_TICKS " +
                "mean_ms=${(tickNanos.average() / NANOS_PER_MS).ms()} " +
                "p50_ms=${tickNanos.percentileMs(PERCENT_50).ms()} " +
                "p95_ms=${tickNanos.percentileMs(PERCENT_95).ms()} p99_ms=${p99Ms.ms()} " +
                "max_ms=${(tickNanos.last() / NANOS_PER_MS).ms()} " +
                "renderer_calls_mean_ms=${(rendererNanos.average() / NANOS_PER_MS).ms()} gc_ms=$gcMillis " +
                "entities=${instance.entities.size} packets_per_tick=${sample.size / PACKET_SAMPLE_TICKS} " +
                "bytes_per_tick=${sampleBytes / PACKET_SAMPLE_TICKS} encode_ms_per_tick=${encodeMs.ms()} " +
                "kinds=$packetKinds",
        )
        assertTrue(p99Ms < TICK_BUDGET_MS, "p99 $p99Ms ms")
    }

    /**
     * 200 units on a 20 × 10 grid, 1.5 blocks apart, marching along +x. Every unit attacks for 15 ticks out of 40,
     * staggered by id so that some unit starts a slash on every tick, as in a melee.
     */
    private fun armyAt(tick: Int): List<UnitView> = List(UNITS) { index ->
        val id = index + 1
        val phase = (tick + id) % CYCLE_TICKS
        val attacking = phase < SpikeUnits.SLASH_TICKS
        SpikeUnits.view(id = id, x = (index % COLUMNS) * SPACING + tick * STEP, z = (index / COLUMNS) * SPACING).copy(
            state = if (attacking) UnitStateKind.WINDUP else UnitStateKind.APPROACH,
            animation = if (attacking) "slash" else "walk",
            animationStartTick = if (attacking) tick - phase else tick - phase + SpikeUnits.SLASH_TICKS,
        )
    }

    /** One unit in ten is damaged each tick. */
    private fun hitsAt(tick: Int) = (1..UNITS).filter { (it + tick) % HIT_PERIOD == 0 }.map {
        Damaged(sourceId = it, targetId = it, amount = 1.0, type = DamageType.HACK, hpAfter = 119.0)
    }

    private fun LongArray.percentileMs(percent: Int): Double = this[size * percent / 100] / NANOS_PER_MS

    private fun Double.ms() = String.format(Locale.ROOT, "%.2f", this)

    private fun gcMillis(): Long = ManagementFactory.getGarbageCollectorMXBeans().sumOf { it.collectionTime }

    private companion object {
        const val UNITS = 200
        const val COLUMNS = 20
        const val SPACING = 1.5
        const val STEP = 0.01 // blocks per tick: the army stays inside the loaded chunks
        const val CYCLE_TICKS = 40
        const val HIT_PERIOD = 10
        const val WARMUP_TICKS = 200
        const val MEASURED_TICKS = 1000
        const val PACKET_SAMPLE_TICKS = 100
        const val PERCENT_50 = 50
        const val PERCENT_95 = 95
        const val PERCENT_99 = 99
        const val NANOS_PER_MS = 1_000_000.0
        const val TICK_BUDGET_MS = 50.0
        const val NO_COMPRESSION = -1
    }
}
