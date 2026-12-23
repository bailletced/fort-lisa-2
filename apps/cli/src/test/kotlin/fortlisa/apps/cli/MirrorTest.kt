package fortlisa.apps.cli

import fortlisa.battle.application.fixtures.InMemoryContentCatalog
import fortlisa.battle.application.fixtures.RecordingTraceSink
import fortlisa.battle.application.reader.ResolvedScenario
import fortlisa.battle.application.usecase.RunBattle
import fortlisa.battle.domain.api.Team
import fortlisa.battle.infra.content.YamlContentCatalog
import java.nio.file.Path
import kotlin.math.abs
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * docs/test-strategy.md, named test: swapping the teams and applying x → sizeX − x, the same composition wins, and the
 * survivors of the winner differ by at most max(1, 10 % of the survivors of the original winner).
 */
class MirrorTest {
    private val catalog = YamlContentCatalog(Path.of("data"))

    private class Outcome(val winner: Team?, val survivors: Int, val composition: List<String>?)

    private fun play(scenario: ResolvedScenario): Outcome {
        val sink = RecordingTraceSink(keepOutputs = false)
        val report = RunBattle(InMemoryContentCatalog(scenario), "test")(
            scenario.definition.scenario.id,
            seedOverride = null,
            trace = sink,
            debug = false,
        )
        val end = assertNotNull(sink.end)
        val winner = report.result.winner
        return Outcome(
            winner = winner,
            survivors = winner?.let { end.stats.getValue(it).survivors } ?: 0,
            composition = winner?.let { team -> scenario.definition.scenario.armies.getValue(team).map { it.unit } },
        )
    }

    private fun mirrored(scenario: ResolvedScenario): ResolvedScenario {
        val definition = scenario.definition
        val sizeX = definition.arena.sizeX
        val armies = definition.scenario.armies
        fun mirror(team: Team) = armies.getValue(team).map { it.copy(atX = sizeX - it.atX) }
        val swapped = definition.scenario.copy(
            armies = mapOf(Team.RED to mirror(Team.BLUE), Team.BLUE to mirror(Team.RED)),
        )
        return scenario.copy(definition = definition.copy(scenario = swapped))
    }

    @Test
    fun `pikemen against a troll, mirrored, end the same way`() = assertMirrorHolds("pikemen-vs-troll")

    @Test
    fun `archers against a troll, mirrored, end the same way`() = assertMirrorHolds("archers-vs-troll")

    private fun assertMirrorHolds(scenarioId: String) {
        val scenario = catalog.resolve(scenarioId)

        val original = play(scenario)
        val mirror = play(mirrored(scenario))

        assertEquals(original.composition, mirror.composition, "winning composition")
        val tolerance = max(1.0, original.survivors * TOLERANCE)
        assertTrue(
            abs(original.survivors - mirror.survivors) <= tolerance,
            "survivors ${original.survivors} vs ${mirror.survivors}, tolerance $tolerance",
        )
    }

    private companion object {
        const val TOLERANCE = 0.1
    }
}
