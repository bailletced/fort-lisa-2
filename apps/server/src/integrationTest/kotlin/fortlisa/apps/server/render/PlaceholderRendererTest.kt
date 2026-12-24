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
import net.minestom.server.network.packet.server.play.EntityPositionSyncPacket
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
    fun `an unchanged unit sends no packet, even facing past -180 degrees, a moved one sends its position`(env: Env) {
        val instance = arenaInstance(env)
        val connection = env.createConnection()
        val player = connection.connect(instance, Pos(10.5, 70.0, 5.0))
        val renderer = PlaceholderRenderer(instance)
        // yaw −3π/4: mcYaw = −135 − 90 = −225°, which Minecraft stores as 135°: still the same yaw, so no teleport.
        val still = view(id = 1).copy(yaw = -3 * Math.PI / 4)
        renderer.spawn(still, unitDef("footman"))
        repeat(times = 2) { env.tick() }
        check(player in displays(instance).single().viewers) { "the player must view the unit" }

        // Minestom also resynchronises every entity every 20 ticks: 6 ticks after the spawn stay clear of it.
        val unchanged = connection.trackIncoming(EntityPositionSyncPacket::class.java)
        repeat(times = 3) {
            renderer.update(still)
            env.tick()
        }
        val afterUnchanged = unchanged.collect().size // a collector stops tracking once collected
        val moved = connection.trackIncoming(EntityPositionSyncPacket::class.java)
        renderer.update(still.copy(x = still.x + 0.2))
        env.tick()

        assertEquals(0, afterUnchanged)
        assertEquals(1, moved.collect().size)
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
