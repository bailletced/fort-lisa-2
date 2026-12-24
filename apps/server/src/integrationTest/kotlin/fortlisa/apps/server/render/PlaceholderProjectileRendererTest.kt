package fortlisa.apps.server.render

import fortlisa.apps.server.ServerTestData.FLOOR_Y
import fortlisa.apps.server.ServerTestData.projectile
import fortlisa.apps.server.ServerTestData.view
import net.minestom.server.coordinate.Pos
import net.minestom.server.entity.Entity
import net.minestom.server.entity.EntityType
import net.minestom.server.entity.metadata.display.ItemDisplayMeta
import net.minestom.server.instance.Instance
import net.minestom.server.item.Material
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import org.junit.jupiter.api.Test
import kotlin.math.round
import kotlin.math.sqrt
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** architecture.md §Serveur, PlaceholderProjectileRenderer: an arrow item_display per projectile, aimed. */
@EnvTest
internal class PlaceholderProjectileRendererTest {
    /** Feet at FLOOR_Y + 1, so its chest (HIT_HEIGHT = 1.0) at FLOOR_Y + 2: 4 blocks along +X, 4 below the arrow. */
    private val target = view(id = 2, x = 16.5, z = 10.5)
    private val arrowAt = projectile(id = 1, targetId = 2, x = 12.5, z = 10.5).copy(y = FLOOR_Y + 6.0)

    @Test
    fun `a projectile shows as an arrow item display at its point, turned towards the chest of its target`(env: Env) {
        val instance = arenaInstance(env)
        val renderer = PlaceholderProjectileRenderer(instance)

        renderer.spawn(arrowAt, target)
        env.tick()

        val display = arrows(instance).single()
        val meta = display.entityMeta as ItemDisplayMeta
        assertEquals(Material.ARROW, meta.itemStack.material())
        assertEquals(1, meta.posRotInterpolationDuration)
        // Towards +X: mcYaw = 0° − 90°; 4 down over 4 ahead: pitch 45° (downwards is positive).
        assertEquals(Pos(12.5, FLOOR_Y + 6.0, 10.5, -90f, 45f), display.position)
        // The tip of the arrow item as an item display shows it, (−1, 1, 0)/√2, lies along the entity's facing (+Z),
        // so that its yaw and pitch aim the arrow.
        val tip = rotate(meta.leftRotation, listOf(-sqrt(HALF), sqrt(HALF), 0.0))
        assertEquals(listOf(0.0, 0.0, 1.0), tip.map { round(it * MICRO) / MICRO + 0.0 }) // + 0.0: −0.0 is 0.0
    }

    @Test
    fun `an update moves the arrow, and an arrow without a target keeps its heading`(env: Env) {
        val instance = arenaInstance(env)
        val renderer = PlaceholderProjectileRenderer(instance)
        renderer.spawn(arrowAt, target)

        renderer.update(arrowAt.copy(x = 14.5, y = FLOOR_Y + 4.0), target) // 2 down over 2 ahead: still 45°
        renderer.update(arrowAt.copy(x = 15.5, y = FLOOR_Y + 3.0), target = null)
        repeat(times = 3) { env.tick() }

        assertEquals(Pos(15.5, FLOOR_Y + 3.0, 10.5, -90f, 45f), arrows(instance).single().position)
    }

    @Test
    fun `despawn removes the arrow, clear removes them all`(env: Env) {
        val instance = arenaInstance(env)
        val renderer = PlaceholderProjectileRenderer(instance)
        for (id in 1..3) renderer.spawn(arrowAt.copy(id = id, z = 10.5 + id), target)
        env.tick()

        renderer.despawn(2)
        env.tick()
        val afterDespawn = arrows(instance).size
        renderer.clear()
        env.tick()

        assertEquals(2, afterDespawn)
        assertEquals(0, arrows(instance).size)
    }

    @Test
    fun `a projectile shown twice, or despawned unshown, fails loudly`(env: Env) {
        val renderer = PlaceholderProjectileRenderer(arenaInstance(env))
        renderer.spawn(arrowAt, target)

        assertFailsWith<IllegalStateException> { renderer.spawn(arrowAt, target) }
        assertFailsWith<IllegalStateException> { renderer.despawn(9) }
    }

    /** [vector] rotated by the unit quaternion [q] = (x, y, z, w): q·v·q*. */
    private fun rotate(q: FloatArray, vector: List<Double>): List<Double> {
        val (x, y, z, w) = q.map(Float::toDouble)
        val (vx, vy, vz) = vector
        // t = 2 (q.xyz × v); v' = v + w t + q.xyz × t
        val tx = 2 * (y * vz - z * vy)
        val ty = 2 * (z * vx - x * vz)
        val tz = 2 * (x * vy - y * vx)
        return listOf(
            vx + w * tx + (y * tz - z * ty),
            vy + w * ty + (z * tx - x * tz),
            vz + w * tz + (x * ty - y * tx),
        )
    }

    private fun arenaInstance(env: Env): Instance {
        val instance = env.createFlatInstance()
        for (chunkX in 0..1) {
            for (chunkZ in 0..1) instance.loadChunk(chunkX, chunkZ).join()
        }
        return instance
    }

    private fun arrows(instance: Instance): List<Entity> =
        instance.entities.filter { it.entityType == EntityType.ITEM_DISPLAY }

    private companion object {
        const val HALF = 0.5
        const val MICRO = 1e6
    }
}
