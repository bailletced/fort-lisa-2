package fortlisa.apps.server

import fortlisa.apps.server.render.wsee.ConvertedModels
import fortlisa.battle.application.fixtures.InMemoryContentCatalog
import fortlisa.battle.application.reader.ResolvedScenario
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.def.ArmyEntry
import fortlisa.battle.infra.content.YamlContentCatalog
import net.minestom.server.coordinate.Pos
import net.minestom.server.network.ConnectionState
import net.minestom.server.network.packet.PacketWriting
import net.minestom.server.network.packet.server.ServerPacket
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import java.nio.file.Path
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.test.assertEquals

/**
 * `make stress` (docs/tooling.md §Stress test): how many units the server holds at 20 TPS. The battle of
 * stress-100v100 grows step by step, or the scenario asked for is played; each step prints a `STRESS` line, with the
 * ADR 0013 budget as its verdict. It reports and asserts no threshold: the figures are those of the machine. As in ServerPerfTest, one viewer. The test
 * connection keeps the packets as objects: their number, their size and the time to encode them are measured apart, on
 * [PACKET_SAMPLES] ticks spread over the battle, whose own duration is not counted. No network, no compression.
 */
@EnvTest
@Tag("stress")
internal class ServerStressTest {
    @Test
    fun `the largest battle the server holds`(env: Env) {
        val unitCounts = System.getProperty("fortlisa.stress.units").split(",").map { it.trim().toInt() }
        val renderer = System.getProperty("fortlisa.stress.renderer")
        require(unitCounts.all { it in UNIT_COUNTS && it % 2 == 0 }) { "even counts in $UNIT_COUNTS: $unitCounts" }
        val viewer = System.getProperty("fortlisa.stress.viewer")
        require(viewer in VIEWERS) { "viewer is one of $VIEWERS: $viewer" }
        require(renderer in RENDERERS) { "renderer is one of $RENDERERS: $renderer" }
        if (renderer == WSEE) ConvertedModels.ensureLoaded()
        val battles = battles(System.getProperty("fortlisa.stress.scenario"), unitCounts)
        val harness = ServerHarness(
            env,
            hasModel = { renderer == WSEE },
            contentCatalog = InMemoryContentCatalog(battles.distinct()),
        )

        val arena = battles.first().definition.arena
        // The harness player stays 35 blocks above the units, too far to see them closely; or over the point where the
        // armies meet.
        if (viewer == MELEE) {
            harness.player.teleport(Pos(arena.sizeX / 2.0, arena.floorY + MELEE_HEIGHT, arena.sizeZ / 2.0)).join()
        }

        measure(harness, battles.first()) // warms the JIT up
        val steps = battles.map { battle ->
            measure(harness, battle).also { println(it.line(renderer, viewer)) }
        }

        val maxUnits = steps.filter(Step::holds).maxOfOrNull(Step::units) ?: "none"
        println("STRESS renderer=$renderer viewer=$viewer max_units_within_budget=$maxUnits")
        assertEquals(emptyList(), harness.chatLines().filter { it.startsWith("ERROR") })
    }

    /** The scenario [id] of `data/` as it is, twice; without one, stress-100v100 grown to each of [unitCounts]. */
    private fun battles(id: String?, unitCounts: List<Int>): List<ResolvedScenario> {
        val catalog = YamlContentCatalog(Path.of("data"))
        if (id != null) return catalog.resolve(id).let { listOf(it, it) }
        val template = catalog.resolve("stress-100v100")
        return unitCounts.map { template.withUnits(it) }
    }

    /** Plays the first [MEASURED_TICKS] ticks of a battle: the march, the first contact and the thick of the melee. */
    private fun measure(harness: ServerHarness, battle: ResolvedScenario): Step {
        val scenario = battle.definition.scenario
        val loaded = harness.chatLines().count { it.startsWith("SCENARIO") }
        harness.type("scenario load ${scenario.id}")
        harness.tickUntil { harness.chatLines().count { it.startsWith("SCENARIO") } > loaded }
        harness.tick(SETTLING_TICKS)
        harness.type("battle start")
        val packets = mutableListOf<ServerPacket>()
        val tickNanos = LongArray(MEASURED_TICKS) { tick ->
            if (tick % (MEASURED_TICKS / PACKET_SAMPLES) == 0) packets += packetsOfATick(harness)
            val start = System.nanoTime()
            harness.tick()
            System.nanoTime() - start
        }
        val unitCount = scenario.armies.values.flatten().sumOf { it.count }
        return Step(unitCount, tickNanos.sortedArray(), PacketLoad.of(packets))
    }

    private fun packetsOfATick(harness: ServerHarness): List<ServerPacket> {
        val collector = harness.connection.trackIncoming(ServerPacket::class.java)
        harness.tick()
        return collector.collect()
    }

    /** The armies of stress-100v100, 60 % of footmen before 40 % of archers, for [unitCount] units in all. */
    private fun ResolvedScenario.withUnits(unitCount: Int): ResolvedScenario {
        val footmen = (unitCount / 2 * FOOTMAN_SHARE).roundToInt()
        val archers = unitCount / 2 - footmen
        val footmanRanks = ranks(footmen)
        val archerRanks = ranks(archers)
        val footmanDepth = (footmanRanks - 1) / 2.0
        val archerDepth = footmanRanks + (archerRanks - 1) / 2.0
        val arena = definition.arena
        fun army(xAt: (depth: Double) -> Double) = listOf(
            ArmyEntry("footman", xAt(footmanDepth), arena.sizeZ / 2.0, footmen, footmanRanks, SPACING),
            ArmyEntry("archer", xAt(archerDepth), arena.sizeZ / 2.0, archers, archerRanks, SPACING),
        )
        val armies = mapOf(
            Team.RED to army { depth -> FRONT_X - depth },
            Team.BLUE to army { depth -> arena.sizeX - FRONT_X + depth },
        )
        val scenario = definition.scenario.copy(id = scenarioId(unitCount), armies = armies)
        return copy(definition = definition.copy(scenario = scenario))
    }

    private fun scenarioId(unitCount: Int) = "stress-$unitCount"

    private fun ranks(count: Int) = ceil(count / FILES).toInt()

    /** One battle size and its tick durations, sorted. */
    private class Step(val units: Int, private val sortedTickNanos: LongArray, private val load: PacketLoad) {
        private val meanMs = sortedTickNanos.average() / NANOS_PER_MS
        private val p99Ms = percentileMs(PERCENT_99)
        val holds = meanMs < MEAN_BUDGET_MS && p99Ms < TICK_MS

        fun line(renderer: String, viewer: String) = "STRESS units=$units renderer=$renderer viewer=$viewer " +
            "ticks=${sortedTickNanos.size} mean_ms=${meanMs.ms()} " +
            "p50_ms=${percentileMs(PERCENT_50).ms()} p99_ms=${p99Ms.ms()} " +
            "max_ms=${(sortedTickNanos.last() / NANOS_PER_MS).ms()} " +
            "late_ticks=${sortedTickNanos.count { it > TICK_MS * NANOS_PER_MS }} " +
            "packets=${load.packets} kbytes=${load.kbytes} encode_ms=${load.encodeMs.ms()} " +
            "budget=${if (holds) "held" else "exceeded"}"

        private fun percentileMs(percent: Int) = sortedTickNanos[sortedTickNanos.size * percent / 100] / NANOS_PER_MS

        private fun Double.ms() = String.format(Locale.ROOT, "%.1f", this)
    }

    /** What one viewer is sent per tick, on average. */
    private class PacketLoad(val packets: Int, val kbytes: Int, val encodeMs: Double) {
        companion object {
            fun of(sample: List<ServerPacket>): PacketLoad {
                val bytes = sample.sumOf(::encodedSize) // also warms the encoder up
                val start = System.nanoTime()
                sample.forEach(::encodedSize)
                val encodeMs = (System.nanoTime() - start) / NANOS_PER_MS / PACKET_SAMPLES
                return PacketLoad(sample.size / PACKET_SAMPLES, bytes / PACKET_SAMPLES / BYTES_PER_KB, encodeMs)
            }

            private fun encodedSize(packet: ServerPacket): Int =
                PacketWriting.allocateTrimmedPacket(ConnectionState.PLAY, packet, NO_COMPRESSION).writeIndex().toInt()
        }
    }

    private companion object {
        const val WSEE = "wsee"
        val RENDERERS = setOf(WSEE, "placeholder")
        const val MELEE = "melee"
        val VIEWERS = setOf("far", MELEE)
        const val MELEE_HEIGHT = 5.0

        /** Fewer would end the battle within the measure; more would not fit the deploy zones of flat-large. */
        val UNIT_COUNTS = 200..2000
        const val FOOTMAN_SHARE = 0.6
        const val FILES = 40.0
        const val SPACING = 1.0
        const val FRONT_X = 28.0
        const val SETTLING_TICKS = 20 // the spawn of hundreds of models is a pause before the battle, not its cost
        const val MEASURED_TICKS = 700
        const val PACKET_SAMPLES = 20
        const val NO_COMPRESSION = -1
        const val BYTES_PER_KB = 1024
        const val PERCENT_50 = 50
        const val PERCENT_99 = 99
        const val NANOS_PER_MS = 1_000_000.0
        const val MEAN_BUDGET_MS = 25.0 // ADR 0013, as TICK_MS for the p99
        const val TICK_MS = 50.0
    }
}
