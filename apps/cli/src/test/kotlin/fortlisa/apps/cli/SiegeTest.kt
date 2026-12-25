package fortlisa.apps.cli

import fortlisa.battle.application.fixtures.RecordingTraceSink
import fortlisa.battle.application.usecase.RunBattle
import fortlisa.battle.domain.api.UnitView
import fortlisa.battle.domain.def.CellRect
import fortlisa.battle.infra.content.YamlContentCatalog
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The `siege` scenario shows what its header says: scouts swim, climb and fight on the wall that sentinels hold. */
class SiegeTest {
    private val moat = CellRect(minX = 22, maxX = 25, minZ = 1, maxZ = 32)
    private val topOfTheWall = CellRect(minX = 32, maxX = 34, minZ = 1, maxZ = 32)

    @Test
    fun `scouts swim and climb to the sentinels, raiders come by the gate`() {
        val sink = RecordingTraceSink()
        RunBattle(YamlContentCatalog(Path.of("data")), "test")("siege", null, trace = sink, debug = false)
        val views = sink.outputs.flatMap { it.units }.filter { it.hp > 0.0 }.groupBy { it.type }
        fun of(type: String, zone: CellRect) = views.getValue(type).filter { zone.contains(it.x.toInt(), it.z.toInt()) }

        assertTrue(of("scout", topOfTheWall).isNotEmpty(), "no scout on the wall")
        assertTrue(of("scout", topOfTheWall).all { it.y >= 69.0 })
        assertTrue(of("scout", moat).isNotEmpty(), "no scout swam")
        assertTrue(of("scout", moat).all { it.y < 65.0 })
        assertEquals(emptyList<UnitView>(), of("raider", topOfTheWall) + of("raider", moat))
        assertTrue(views.getValue("raider").any { it.x > 35.0 }, "no raider past the wall")
        assertTrue(views.getValue("sentinel").all { it.y >= 69.0 }, "a sentinel left the wall")
    }
}
