package fortlisa.apps.server.render

import fortlisa.apps.server.ServerTestData.arenaInstance
import fortlisa.apps.server.ServerTestData.unitDef
import fortlisa.apps.server.ServerTestData.view
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.api.UnitTag
import net.minestom.server.coordinate.Pos
import net.minestom.server.coordinate.Vec
import net.minestom.server.entity.metadata.display.BlockDisplayMeta
import net.minestom.server.instance.Instance
import net.minestom.server.instance.block.Block
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

/** architecture.md §Serveur: a gauge over each wounded unit, and over no other. Test units have 100 hp. */
@EnvTest
internal class HealthGaugeRendererTest {
    @Test
    fun `an untouched unit shows no gauge, a wounded one the share of its hit points in its team's colour`(env: Env) {
        val instance = arenaInstance(env)
        val renderer = HealthGaugeRenderer(instance)
        renderer.spawn(view(id = 1, team = Team.BLUE), unitDef("footman", radius = 0.4))
        assertEquals(emptyList(), gauge(instance))

        renderer.update(view(id = 1, team = Team.BLUE).copy(hp = 25.0))
        env.tick()

        val (strip, filling) = gauge(instance)
        assertEquals(Block.BLACK_CONCRETE to 0.8, strip.blockStateId to strip.scale.x) // 2r
        assertEquals(Block.BLUE_CONCRETE to 0.2, filling.blockStateId to filling.scale.x) // a quarter of 2r
        assertEquals(strip.translation.x(), filling.translation.x()) // both start at the left end
    }

    @Test
    fun `the gauge follows its unit over its head, higher for a large one, and shrinks with each wound`(env: Env) {
        val instance = arenaInstance(env)
        val renderer = HealthGaugeRenderer(instance)
        val troll = view(id = 1, type = "troll").copy(hp = 80.0)
        renderer.spawn(troll, unitDef("troll", radius = 1.0, tags = setOf(UnitTag.LARGE)))

        renderer.update(troll.copy(x = 12.0, hp = 50.0))
        env.tick()

        assertEquals(List(2) { Pos(12.0, 65.0 + 3.5, 10.5) }, instance.entities.map { it.position })
        assertEquals(Vec(1.0, 0.05, 0.03), gauge(instance)[1].scale) // half of 2r
    }

    @Test
    fun `a dead, despawned or cleared unit loses its gauge`(env: Env) {
        val instance = arenaInstance(env)
        val renderer = HealthGaugeRenderer(instance)
        for (id in 1..3) renderer.spawn(view(id).copy(hp = 50.0), unitDef("footman"))
        assertEquals(6, instance.entities.size)

        renderer.update(view(id = 1).copy(hp = 0.0))
        assertEquals(4, instance.entities.size)
        renderer.despawn(2)
        assertEquals(2, instance.entities.size)
        renderer.clear()
        assertEquals(0, instance.entities.size)
    }

    private fun gauge(instance: Instance): List<BlockDisplayMeta> =
        instance.entities.sortedBy { it.entityId }.map { it.entityMeta as BlockDisplayMeta }
}
