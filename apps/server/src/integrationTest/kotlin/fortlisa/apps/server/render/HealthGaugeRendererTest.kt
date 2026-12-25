package fortlisa.apps.server.render

import fortlisa.apps.server.ServerTestData.arenaInstance
import fortlisa.apps.server.ServerTestData.unitDef
import fortlisa.apps.server.ServerTestData.view
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.api.UnitTag
import fortlisa.battle.domain.api.UnitView
import net.minestom.server.coordinate.Pos
import net.minestom.server.coordinate.Vec
import net.minestom.server.entity.metadata.display.BlockDisplayMeta
import net.minestom.server.instance.Instance
import net.minestom.server.instance.block.Block
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** architecture.md §Serveur: a gauge over each wounded unit, and over no other. Test units have 100 hp. */
@EnvTest
internal class HealthGaugeRendererTest {
    @Test
    fun `an untouched unit shows no gauge, a wounded one the share of its hit points in its team's colour`(env: Env) {
        val instance = arenaInstance(env)
        val renderer = HealthGaugeRenderer(instance)
        val untouched = view(id = 1, team = Team.BLUE)
        renderer.spawn(untouched, unitDef("footman"))
        renderer.updateUntilSeen(untouched)
        assertEquals(emptyList(), gauge(instance))

        renderer.updateUntilSeen(untouched.copy(hp = 25.0))

        val (strip, filling) = gauge(instance)
        assertEquals(Block.BLACK_CONCRETE to 0.8, strip.blockStateId to strip.scale.x)
        assertEquals(Block.BLUE_CONCRETE to 0.2, filling.blockStateId to filling.scale.x) // a quarter
        assertEquals(strip.translation.x(), filling.translation.x()) // both start at the left end
        // Without a box, a client draws a display even behind the camera (ADR 0026).
        assertTrue(listOf(strip, filling).all { it.width > 0 && it.height > 0 })
    }

    @Test
    fun `a blow shortens the gauge 3 ticks later, when the client sees it land`(env: Env) {
        val instance = arenaInstance(env)
        val renderer = HealthGaugeRenderer(instance)
        val wounded = view(id = 1).copy(hp = 50.0)
        renderer.spawn(wounded, unitDef("footman"))
        renderer.update(wounded)

        val lengths = List(4) {
            renderer.update(wounded.copy(hp = 25.0))
            gauge(instance)[1].scale.x
        }

        assertEquals(listOf(0.4, 0.4, 0.4, 0.2), lengths)
    }

    @Test
    fun `the gauge follows its unit over its head, higher for a large one but of the same size`(env: Env) {
        val instance = arenaInstance(env)
        val renderer = HealthGaugeRenderer(instance)
        val troll = view(id = 1, type = "troll").copy(hp = 50.0)
        renderer.spawn(troll, unitDef("troll", radius = 1.0, tags = setOf(UnitTag.LARGE)))
        renderer.update(troll)

        renderer.update(troll.copy(x = 12.0))
        env.tick()

        assertEquals(List(2) { Pos(12.0, 65.0 + 3.5, 10.5) }, instance.entities.map { it.position })
        assertEquals(listOf(Vec(0.8, 0.08, 0.01), Vec(0.4, 0.05, 0.03)), gauge(instance).map { it.scale })
    }

    @Test
    fun `a dead, despawned or cleared unit loses its gauge`(env: Env) {
        val instance = arenaInstance(env)
        val renderer = HealthGaugeRenderer(instance)
        for (id in 1..3) {
            renderer.spawn(view(id).copy(hp = 50.0), unitDef("footman"))
            renderer.update(view(id).copy(hp = 50.0))
        }
        assertEquals(6, instance.entities.size)

        renderer.updateUntilSeen(view(id = 1).copy(hp = 0.0))
        assertEquals(4, instance.entities.size)
        renderer.despawn(2)
        assertEquals(2, instance.entities.size)
        renderer.clear()
        assertEquals(0, instance.entities.size)
    }

    /** The tick that publishes [unit], then the 3 a client takes to show it. */
    private fun HealthGaugeRenderer.updateUntilSeen(unit: UnitView) = repeat(4) { update(unit) }

    private fun gauge(instance: Instance): List<BlockDisplayMeta> =
        instance.entities.sortedBy { it.entityId }.map { it.entityMeta as BlockDisplayMeta }
}
