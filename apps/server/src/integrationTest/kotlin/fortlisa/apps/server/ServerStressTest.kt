package fortlisa.apps.server

import fortlisa.apps.server.render.wsee.ConvertedModels
import fortlisa.battle.application.fixtures.InMemoryContentCatalog
import fortlisa.battle.application.reader.ResolvedScenario
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.def.ArmyEntry
import fortlisa.battle.infra.content.YamlContentCatalog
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
 * stress-100v100 grows step by step; each step prints a `STRESS` line, with the ADR 0013 budget as its verdict. It
 * reports and asserts no threshold: the figures are those of the machine. As in ServerPerfTest, one viewer, and
 * neither the encoding of the packets nor the network is measured.
 */
@EnvTest
@Tag("stress")
internal class ServerStressTest {
    @Test
    fun `the largest battle the server holds`(env: Env) {
        val unitCounts = System.getProperty("fortlisa.stress.units").split(",").map { it.trim().toInt() }
        val renderer = System.getProperty("fortlisa.stress.renderer")
        require(unitCounts.all { it in UNIT_COUNTS && it % 2 == 0 }) { "even counts in $UNIT_COUNTS: $unitCounts" }
        require(renderer in RENDERERS) { "renderer is one of $RENDERERS: $renderer" }
        if (renderer == WSEE) ConvertedModels.ensureLoaded()
        val template = YamlContentCatalog(Path.of("data")).resolve("stress-100v100")
        val harness = ServerHarness(
            env,
            hasModel = { renderer == WSEE },
            contentCatalog = InMemoryContentCatalog(unitCounts.distinct().map { template.withUnits(it) }),
        )

        measure(harness, unitCounts.first()) // warms the JIT up
        val steps = unitCounts.map { unitCount -> measure(harness, unitCount).also { println(it.line(renderer)) } }

        val maxUnits = steps.filter(Step::holds).maxOfOrNull(Step::units) ?: "none"
        println("STRESS renderer=$renderer max_units_within_budget=$maxUnits")
        assertEquals(emptyList(), harness.chatLines().filter { it.startsWith("ERROR") })
    }

    /** Plays the first [MEASURED_TICKS] ticks of a battle: the march, the first contact and the thick of the melee. */
    private fun measure(harness: ServerHarness, unitCount: Int): Step {
        val loaded = harness.chatLines().count { it.startsWith("SCENARIO") }
        harness.type("scenario load ${scenarioId(unitCount)}")
        harness.tickUntil { harness.chatLines().count { it.startsWith("SCENARIO") } > loaded }
        harness.tick(SETTLING_TICKS)
        harness.type("battle start")
        val tickNanos = LongArray(MEASURED_TICKS) {
            val start = System.nanoTime()
            harness.tick()
            System.nanoTime() - start
        }
        return Step(unitCount, tickNanos.sortedArray())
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
    private class Step(val units: Int, private val sortedTickNanos: LongArray) {
        private val meanMs = sortedTickNanos.average() / NANOS_PER_MS
        private val p99Ms = percentileMs(PERCENT_99)
        val holds = meanMs < MEAN_BUDGET_MS && p99Ms < TICK_MS

        fun line(renderer: String) =
            "STRESS units=$units renderer=$renderer ticks=${sortedTickNanos.size} mean_ms=${meanMs.ms()} " +
                "p50_ms=${percentileMs(PERCENT_50).ms()} p99_ms=${p99Ms.ms()} " +
                "max_ms=${(sortedTickNanos.last() / NANOS_PER_MS).ms()} " +
                "late_ticks=${sortedTickNanos.count { it > TICK_MS * NANOS_PER_MS }} " +
                "budget=${if (holds) "held" else "exceeded"}"

        private fun percentileMs(percent: Int) = sortedTickNanos[sortedTickNanos.size * percent / 100] / NANOS_PER_MS

        private fun Double.ms() = String.format(Locale.ROOT, "%.1f", this)
    }

    private companion object {
        const val WSEE = "wsee"
        val RENDERERS = setOf(WSEE, "placeholder")

        /** Fewer would end the battle within the measure; more would not fit the deploy zones of flat-large. */
        val UNIT_COUNTS = 200..2000
        const val FOOTMAN_SHARE = 0.6
        const val FILES = 40.0
        const val SPACING = 1.0
        const val FRONT_X = 28.0
        const val SETTLING_TICKS = 20 // the spawn of hundreds of models is a pause before the battle, not its cost
        const val MEASURED_TICKS = 700
        const val PERCENT_50 = 50
        const val PERCENT_99 = 99
        const val NANOS_PER_MS = 1_000_000.0
        const val MEAN_BUDGET_MS = 25.0 // ADR 0013, as TICK_MS for the p99
        const val TICK_MS = 50.0
    }
}
