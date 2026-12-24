package fortlisa.apps.server.render

import fortlisa.apps.server.ServerTestData.unitDef
import fortlisa.apps.server.ServerTestData.view
import fortlisa.battle.domain.api.BattleStarted
import fortlisa.battle.domain.api.DamageType
import fortlisa.battle.domain.api.Damaged
import fortlisa.battle.domain.api.Died
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

/** ADR 0015 §Conséquences: each unit goes to the WSEE renderer if its model was converted, to placeholders if not. */
internal class FallbackRendererTest {
    private val troll = unitDef("troll", radius = 1.0)
    private val pikeman = unitDef("pikeman")

    @Test
    fun `units, their events and their despawn go to the renderer of their model, the rest to both`() {
        val wsee = RecordingRenderer()
        val placeholders = RecordingRenderer()
        val renderer = FallbackRenderer(wsee, placeholders, hasModel = { it.id == "troll" })
        renderer.spawn(view(id = 1, type = "troll"), troll)
        renderer.spawn(view(id = 2, type = "pikeman"), pikeman)

        val hitTroll = Damaged(sourceId = 2, targetId = 1, amount = 5.0, type = DamageType.PIERCE, hpAfter = 95.0)
        val pikemanDies = Died(unitId = 2, killerId = 1)
        listOf(hitTroll, pikemanDies, BattleStarted).forEach(renderer::onEvent)
        renderer.update(view(id = 1, type = "troll"))
        renderer.despawn(2)
        renderer.despawn(1)

        assertEquals(
            listOf("spawn 1 troll", "event $hitTroll", "event $BattleStarted", "update 1", "despawn 1"),
            wsee.calls,
        )
        assertEquals(
            listOf("spawn 2 pikeman", "event $pikemanDies", "event $BattleStarted", "despawn 2"),
            placeholders.calls,
        )
    }

    @Test
    fun `clear clears both renderers`() {
        val wsee = RecordingRenderer()
        val placeholders = RecordingRenderer()
        val renderer = FallbackRenderer(wsee, placeholders, hasModel = { it.id == "troll" })
        renderer.spawn(view(id = 1, type = "troll"), troll)

        renderer.clear()

        assertEquals("clear", wsee.calls.last())
        assertEquals(listOf("clear"), placeholders.calls)
    }
}
