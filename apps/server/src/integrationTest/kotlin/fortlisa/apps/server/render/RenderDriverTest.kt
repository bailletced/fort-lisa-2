package fortlisa.apps.server.render

import fortlisa.apps.server.ServerTestData.output
import fortlisa.apps.server.ServerTestData.projectile
import fortlisa.apps.server.ServerTestData.unitDef
import fortlisa.apps.server.ServerTestData.view
import fortlisa.battle.domain.api.DamageType
import fortlisa.battle.domain.api.Damaged
import fortlisa.battle.domain.api.Died
import fortlisa.battle.domain.api.ProjectileLaunched
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

/** contracts.md C4: the order in which RenderDriver calls a renderer, and reset(). */
internal class RenderDriverTest {
    private val unitTypes = mapOf("footman" to unitDef("footman"), "troll" to unitDef("troll", radius = 1.0))

    @Test
    fun `each tick spawns new units, then forwards events, then updates by id, then despawns the vanished`() {
        val renderer = RecordingRenderer()
        val driver = RenderDriver(renderer, RecordingProjectileRenderer(renderer.calls))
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
        val driver = RenderDriver(renderer, RecordingProjectileRenderer(renderer.calls))
        driver.apply(output(tick = 0, units = listOf(view(id = 1), view(id = 2))), unitTypes)

        driver.apply(output(tick = 1, units = listOf(view(id = 2))), unitTypes)
        driver.apply(output(tick = 2, units = listOf(view(id = 2))), unitTypes)

        assertEquals(listOf("despawn 1"), renderer.calls.filter { it.startsWith("despawn") })
    }

    @Test
    fun `reset clears the renderer and lets the same ids spawn again`() {
        val renderer = RecordingRenderer()
        val driver = RenderDriver(renderer, RecordingProjectileRenderer(renderer.calls))
        driver.apply(output(tick = 0, units = listOf(view(id = 1))), unitTypes)
        renderer.calls.clear()

        driver.reset()
        driver.apply(output(tick = 0, units = listOf(view(id = 1))), unitTypes)

        assertEquals(listOf("clear", "clear projectiles", "spawn 1 footman", "update 1"), renderer.calls)
    }

    @Test
    fun `projectiles come after the units, spawned then updated by id towards their target, the vanished despawned`() {
        val renderer = RecordingRenderer()
        val driver = RenderDriver(renderer, RecordingProjectileRenderer(renderer.calls))
        val units = listOf(view(id = 1), view(id = 2), view(id = 3))
        driver.apply(output(tick = 0, units = units, projectiles = listOf(projectile(id = 1, targetId = 2))), unitTypes)
        renderer.calls.clear()

        val launch = ProjectileLaunched(projectileId = 2, ownerId = 1, targetId = 3)
        driver.apply(
            output(
                tick = 1,
                units = listOf(view(id = 2), view(id = 3)),
                events = listOf(launch),
                projectiles = listOf(projectile(id = 2, targetId = 3), projectile(id = 3, targetId = 9)),
            ),
            unitTypes,
        )

        assertEquals(
            listOf(
                "event $launch", "update 2", "update 3", "despawn 1",
                "spawn projectile 2 at 3", "spawn projectile 3 at null",
                "update projectile 2 at 3", "update projectile 3 at null",
                "despawn projectile 1",
            ),
            renderer.calls,
        )
    }

    @Test
    fun `a vanished projectile is despawned once, and reset lets its id spawn again`() {
        val renderer = RecordingRenderer()
        val driver = RenderDriver(renderer, RecordingProjectileRenderer(renderer.calls))
        val units = listOf(view(id = 2))
        driver.apply(output(tick = 0, units = units, projectiles = listOf(projectile(id = 1, targetId = 2))), unitTypes)
        driver.apply(output(tick = 1, units = units), unitTypes)
        driver.apply(output(tick = 2, units = units), unitTypes)

        driver.reset()
        driver.apply(output(tick = 0, units = units, projectiles = listOf(projectile(id = 1, targetId = 2))), unitTypes)

        assertEquals(
            listOf("spawn projectile 1 at 2", "despawn projectile 1", "spawn projectile 1 at 2"),
            renderer.calls.filter { it.startsWith("spawn projectile") || it.startsWith("despawn projectile") },
        )
    }
}
