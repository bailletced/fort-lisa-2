package fortlisa.apps.server.render

import fortlisa.apps.server.ServerTestData.unitDef
import fortlisa.apps.server.ServerTestData.view
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.api.UnitTag
import net.minestom.server.coordinate.Pos
import net.minestom.server.coordinate.Vec
import net.minestom.server.entity.Entity
import net.minestom.server.entity.EntityType
import net.minestom.server.entity.metadata.display.BlockDisplayMeta
import net.minestom.server.instance.Instance
import net.minestom.server.instance.block.Block
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

/** architecture.md §Serveur, PlaceholderRenderer: one wool block_display per unit, placed per engine.md §1. */
@EnvTest
internal class PlaceholderRendererTest {
    @Test
    fun `a unit shows as a wool block of its team, 2r wide and 1_8 high, centred on its position`(env: Env) {
        val instance = arenaInstance(env)
        val renderer = PlaceholderRenderer(instance)

        renderer.spawn(view(id = 1, team = Team.BLUE, x = 10.5, z = 20.25), unitDef("footman", radius = 0.4))
        env.tick()

        val display = displays(instance).single()
        val meta = display.entityMeta as BlockDisplayMeta
        assertEquals(EntityType.BLOCK_DISPLAY, display.entityType)
        assertEquals(Block.BLUE_WOOL, meta.blockStateId)
        assertEquals(Vec(0.8, 1.8, 0.8), meta.scale) // 2r × 1.8 × 2r with r = 0.4
        assertEquals(Vec(-0.4, 0.0, -0.4), meta.translation)
        assertEquals(1, meta.posRotInterpolationDuration)
        assertEquals(Pos(10.5, 65.0, 20.25, -90f, 0f), display.position) // yaw 0 (+X) is mcYaw −90
    }

    @Test
    fun `a large red unit is 2_5 high`(env: Env) {
        val instance = arenaInstance(env)
        val renderer = PlaceholderRenderer(instance)

        renderer.spawn(view(id = 1, type = "troll"), unitDef("troll", radius = 1.0, tags = setOf(UnitTag.LARGE)))
        env.tick()

        val meta = displays(instance).single().entityMeta as BlockDisplayMeta
        assertEquals(Block.RED_WOOL, meta.blockStateId)
        assertEquals(Vec(2.0, 2.5, 2.0), meta.scale)
    }

    @Test
    fun `an update moves and turns the block, and gravity leaves it where the engine put it`(env: Env) {
        val instance = arenaInstance(env)
        val renderer = PlaceholderRenderer(instance)
        renderer.spawn(view(id = 1), unitDef("footman"))

        renderer.update(view(id = 1, x = 12.0, z = 11.0).copy(yaw = Math.PI / 2, y = 41.0))
        repeat(times = 5) { env.tick() }

        // yaw π/2 looks toward +Z: mcYaw = 90 − 90 = 0
        assertEquals(Pos(12.0, 41.0, 11.0, 0f, 0f), displays(instance).single().position)
    }

    @Test
    fun `despawn removes the unit's block, clear removes them all`(env: Env) {
        val instance = arenaInstance(env)
        val renderer = PlaceholderRenderer(instance)
        for (id in 1..3) renderer.spawn(view(id = id, x = 10.5 + id), unitDef("footman"))
        env.tick()

        renderer.despawn(2)
        env.tick()
        val afterDespawn = displays(instance).size
        renderer.clear()
        env.tick()

        assertEquals(2, afterDespawn)
        assertEquals(0, displays(instance).size)
    }

    /** The arena chunks are loaded before units spawn, as ArenaGenerator leaves them on the server. */
    private fun arenaInstance(env: Env): Instance {
        val instance = env.createFlatInstance()
        for (chunkX in 0..1) {
            for (chunkZ in 0..1) instance.loadChunk(chunkX, chunkZ).join()
        }
        return instance
    }

    private fun displays(instance: Instance): List<Entity> =
        instance.entities.filter { it.entityType == EntityType.BLOCK_DISPLAY }
}
