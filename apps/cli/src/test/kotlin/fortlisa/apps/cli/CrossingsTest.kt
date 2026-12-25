package fortlisa.apps.cli

import fortlisa.battle.application.fixtures.RecordingTraceSink
import fortlisa.battle.application.usecase.RunBattle
import fortlisa.battle.domain.def.Terrain
import fortlisa.battle.infra.content.YamlContentCatalog
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals

/** The `crossings` scenario shows what its header says: each unit type crosses the terrains its YAML makes worth it. */
class CrossingsTest {
    private val catalog = YamlContentCatalog(Path.of("data"))

    @Test
    fun `each type climbs, swims or goes round as its traversal says`() {
        val sink = RecordingTraceSink()
        val arena = catalog.resolve("crossings").definition.arena

        RunBattle(catalog, "test")("crossings", seedOverride = null, trace = sink, debug = false)

        val views = sink.outputs.flatMap { it.units }
        val crossed = views.groupBy({ it.type }) { arena.terrainAt(it.x.toInt(), it.z.toInt()) }
            .mapValues { (_, terrains) -> terrains.toSet() - Terrain.GROUND }
        val expected = mapOf(
            "raider" to emptySet(),
            "scout" to setOf(Terrain.LADDER, Terrain.WATER),
            "outrider" to setOf(Terrain.LADDER, Terrain.WATER),
            "villager" to emptySet(),
            "fisher" to setOf(Terrain.WATER),
        )
        assertEquals(expected, crossed)
        // Scouts and outriders both swim, but only the outriders, whom it costs ten times more, ever go round.
        val roundTheRiver = views.filter { it.x.toInt() in 36..38 && it.z < 7.0 }.map { it.type }.toSet()
        assertEquals(setOf("raider", "outrider", "villager"), roundTheRiver)
    }
}
