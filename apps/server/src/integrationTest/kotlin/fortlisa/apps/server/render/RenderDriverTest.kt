package fortlisa.apps.server.render

import fortlisa.apps.server.ServerTestData.output
import fortlisa.apps.server.ServerTestData.unitDef
import fortlisa.apps.server.ServerTestData.view
import fortlisa.battle.domain.api.BattleEvent
import fortlisa.battle.domain.api.DamageType
import fortlisa.battle.domain.api.Damaged
import fortlisa.battle.domain.api.Died
import fortlisa.battle.domain.api.UnitView
import fortlisa.battle.domain.def.UnitDef
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

/** contracts.md C4: the order in which RenderDriver calls a renderer, and reset(). */
internal class RenderDriverTest {
    private val unitTypes = mapOf("footman" to unitDef("footman"), "troll" to unitDef("troll", radius = 1.0))

    @Test
    fun `each tick spawns new units, then forwards events, then updates by id, then despawns the vanished`() {
        val renderer = RecordingRenderer()
        val driver = RenderDriver(renderer)
        driver.apply(output(tick = 0, units = listOf(view(id = 1), view(id = 2))), unitTypes)
        renderer.calls.clear()

        val hit = Damaged(sourceId = 3, targetId = 2, amount = 5.0, type = DamageType.HACK, hpAfter = 95.0)
        val death = Died(unitId = 2, killerId = 3)
        driver.apply(
            output(tick = 1, units = listOf(view(id = 2), view(id = 3, type = "troll")), events = listOf(hit, death)),
            unitTypes,
        )

        assertEquals(
            listOf("spawn 3 troll", "event $hit", "event $death", "update 2", "update 3", "despawn 1"),
            renderer.calls,
        )
    }

    @Test
    fun `a vanished unit is despawned once, not on every later tick`() {
        val renderer = RecordingRenderer()
        val driver = RenderDriver(renderer)
        driver.apply(output(tick = 0, units = listOf(view(id = 1), view(id = 2))), unitTypes)

        driver.apply(output(tick = 1, units = listOf(view(id = 2))), unitTypes)
        driver.apply(output(tick = 2, units = listOf(view(id = 2))), unitTypes)

        assertEquals(listOf("despawn 1"), renderer.calls.filter { it.startsWith("despawn") })
    }

    @Test
    fun `reset clears the renderer and lets the same ids spawn again`() {
        val renderer = RecordingRenderer()
        val driver = RenderDriver(renderer)
        driver.apply(output(tick = 0, units = listOf(view(id = 1))), unitTypes)
        renderer.calls.clear()

        driver.reset()
        driver.apply(output(tick = 0, units = listOf(view(id = 1))), unitTypes)

        assertEquals(listOf("clear", "spawn 1 footman", "update 1"), renderer.calls)
    }

    /** Fake renderer: records each call as a line, in call order. */
    private class RecordingRenderer : UnitRenderer {
        val calls = mutableListOf<String>()

        override fun spawn(unit: UnitView, def: UnitDef) {
            calls += "spawn ${unit.id} ${def.id}"
        }

        override fun update(unit: UnitView) {
            calls += "update ${unit.id}"
        }

        override fun onEvent(event: BattleEvent) {
            calls += "event $event"
        }

        override fun despawn(unitId: Int) {
            calls += "despawn $unitId"
        }

        override fun clear() {
            calls += "clear"
        }
    }
}
