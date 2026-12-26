package fortlisa.battle.infra.content

import fortlisa.battle.domain.api.Match
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.Team
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * docs/test-strategy.md §Tests nommés: every scenario of the real `data/` resolves and builds a Match.
 * The test task runs with `workingDir = rootDir` and passes `requireModels` from gradle.properties
 * (data-formats.md §Règles communes).
 */
class AllDataLoadsTest {
    private val contentCatalog = YamlContentCatalog(Path.of("data"))

    @Test
    fun `every scenario of data resolves and its definition builds a Match`() {
        val scenarioIds = contentCatalog.scenarioIds()

        for (scenarioId in scenarioIds) {
            val resolved = contentCatalog.resolve(scenarioId)
            val match = Match(resolved.definition, resolved.definition.scenario.seed)
            assertEquals(MatchPhase.DEPLOY, match.phase, scenarioId)
        }
        assertTrue(scenarioIds.isNotEmpty())
    }

    @Test
    fun `data holds the units and scenarios of data-formats md`() {
        // data-formats.md §Les 4 unités du jalon 1, §Le cavalier de l'effroi, §Les tempéraments, §Le siège,
        // §La demeure, §Scénarios du jalon 1.
        val scenarioIds = contentCatalog.scenarioIds()
        val unitIds = contentCatalog.resolve("mixed-20v20").definition.unitTypes.map { it.id }

        assertTrue(
            scenarioIds.containsAll(
                listOf(
                    "archers-vs-troll",
                    "assault",
                    "crossings",
                    "dread-rider-vs-army",
                    "exodus",
                    "first-dwelling",
                    "last-keep",
                    "mirror-10v10",
                    "mixed-20v20",
                    "pikemen-vs-troll",
                    "siege",
                    "stress-100v100",
                    "stress-highlands",
                    "temperaments",
                ),
            ),
            scenarioIds.toString(),
        )
        assertEquals(
            listOf(
                "acolyte", "archer", "banner", "champion", "crow", "dread_rider", "fisher", "footman", "guard", "harpy",
                "hermit", "hound", "light", "lurker", "marauder", "outrider", "pikeman", "quencher", "raider", "scout",
                "sentinel", "troll", "villager", "warden", "wayfarer",
            ),
            unitIds,
        )
    }

    @Test
    fun `the mirror scenarios deploy blue as red mirrored along x`() {
        // data-formats.md §Scénarios du jalon 1: x → sizeX − x, z unchanged, same unit types.
        for (scenarioId in listOf("mirror-10v10", "stress-100v100")) {
            val definition = contentCatalog.resolve(scenarioId).definition
            val deployed = Match(definition, definition.scenario.seed).step().units
            val sizeX = definition.arena.sizeX.toDouble()

            val red = deployed.filter { it.team == Team.RED }.map { Triple(it.type, sizeX - it.x, it.z) }
            val blue = deployed.filter { it.team == Team.BLUE }.map { Triple(it.type, it.x, it.z) }

            assertEquals(red.sortedWith(POSITION_ORDER), blue.sortedWith(POSITION_ORDER), scenarioId)
        }
    }

    @Test
    fun `the stress scenario is 100 against 100 on the large arena with the longest duration`() {
        val definition = contentCatalog.resolve("stress-100v100").definition

        assertEquals("flat-large", definition.arena.id)
        assertEquals(72_000, definition.scenario.maxTicks)
        for (team in Team.entries) {
            assertEquals(100, definition.scenario.armies.getValue(team).sumOf { it.count }, team.name)
        }
    }

    private companion object {
        val POSITION_ORDER: Comparator<Triple<String, Double, Double>> =
            compareBy({ it.first }, { it.second }, { it.third })
    }
}
