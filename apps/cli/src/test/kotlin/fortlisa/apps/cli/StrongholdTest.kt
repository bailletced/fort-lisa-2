package fortlisa.apps.cli

import fortlisa.battle.application.fixtures.RecordingTraceSink
import fortlisa.battle.application.usecase.RunBattle
import fortlisa.battle.domain.api.UnitView
import fortlisa.battle.domain.def.CellRect
import fortlisa.battle.infra.content.YamlContentCatalog
import java.nio.file.Path
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** `stronghold` offers several ways: each unit of `assault` and `exodus` takes the one its YAML makes best. */
class StrongholdTest {
    private val catalog = YamlContentCatalog(Path.of("data"))

    private val passages = mapOf(
        "north ladder" to column(16, 8..8),
        "south ladder" to column(16, 24..24),
        "above the wall" to column(18, 1..34),
        "round the wall" to column(18, 35..38),
        "open door" to column(28, 2..4),
        "water door" to column(28, 12..13),
        "low wall door" to column(28, 20..21),
        "ladder door" to column(27, 28..29),
        "river, north of its tower" to column(39, 1..16),
        "river, south of its tower" to column(39, 24..34),
        "ford" to column(39, 35..38),
    )

    private fun column(x: Int, z: IntRange) = CellRect(minX = x, maxX = x, minZ = z.first, maxZ = z.last)

    /** By unit id, what it is and where it was at each tick. */
    private fun play(scenario: String): Map<Int, List<UnitView>> {
        val sink = RecordingTraceSink()
        RunBattle(catalog, "test")(scenario, seedOverride = null, trace = sink, debug = false)
        return sink.outputs.flatMap { it.units }.groupBy { it.id }
    }

    /** By unit type, the passages taken, in order; every unit of a type must agree. */
    private fun waysOf(units: Map<Int, List<UnitView>>): Map<String, Set<List<String>>> =
        units.values.groupBy({ it.first().type }) { views -> passagesOf(views) }.mapValues { (_, ways) -> ways.toSet() }

    private fun passagesOf(views: List<UnitView>): List<String> = views
        .mapNotNull { view -> passages.entries.find { it.value.contains(view.x.toInt(), view.z.toInt()) }?.key }
        .distinct()

    @Test
    fun `each hostile type takes its own way to the same base`() {
        val expected = mapOf(
            "raider" to setOf(listOf("round the wall", "open door", "ford")),
            "scout" to setOf(listOf("south ladder", "above the wall", "water door", "river, north of its tower")),
            "outrider" to setOf(listOf("south ladder", "above the wall", "ladder door", "ford")),
            "harpy" to setOf(listOf("above the wall", "low wall door", "river, south of its tower")),
            "hermit" to setOf(emptyList()),
        )

        val units = play("assault")

        assertEquals(expected, waysOf(units))
        for ((type, views) in units.values.groupBy { it.first().type }) {
            assertTrue(views.flatten().any { it.x > 51.0 }, "no $type reached the blue zone")
        }
    }

    @Test
    fun `each peaceful type takes its own way to the same refuge, and arrives`() {
        val units = play("exodus")
        val expected = mapOf(
            "villager" to setOf(listOf("ford", "open door")),
            "fisher" to setOf(listOf("river, north of its tower", "water door")),
            "crow" to setOf(listOf("river, south of its tower", "low wall door")),
            "hermit" to setOf(emptyList()),
        )

        assertEquals(expected, waysOf(units))
        for (last in units.values.map { it.last() }.filter { it.type != "hermit" }) {
            val left = hypot(last.x - 23.5, last.z - 14.5)
            assertTrue(left < 4.0, "${last.type} ${last.id} stopped $left blocks from the refuge")
        }
    }
}
