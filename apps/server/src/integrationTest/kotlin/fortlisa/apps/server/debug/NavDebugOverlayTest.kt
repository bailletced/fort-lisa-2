package fortlisa.apps.server.debug

import fortlisa.apps.server.ServerHarness
import fortlisa.apps.server.ServerTestData.output
import fortlisa.apps.server.ServerTestData.unitDef
import fortlisa.apps.server.ServerTestData.view
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.def.CellRect
import fortlisa.battle.domain.def.Terrain
import fortlisa.battle.domain.def.TerrainZone
import net.minestom.server.coordinate.Pos
import net.minestom.server.network.packet.server.play.ParticlePacket
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

/** `/debug nav` (architecture.md §Serveur): particles at the engine's positions, circles and blocked cells. */
@EnvTest
internal class NavDebugOverlayTest {
    @Test
    fun `debug nav draws the blocked cells and each live unit's centre and circle, until toggled off`(env: Env) {
        val harness = ServerHarness(env)
        harness.type("scenario load mixed-20v20", "debug nav")
        harness.tickUntil { harness.chatLines().any { it.startsWith("SCENARIO") } }
        val whileOn = harness.connection.trackIncoming(ParticlePacket::class.java)
        harness.tick(times = DRAW_PERIOD_TICKS) // exactly one drawing tick, in DEPLOY
        val drawn = whileOn.collect().size // a collector stops tracking once collected

        harness.type("debug nav") // off: applies at once, the command thread is the test thread
        val whileOff = harness.connection.trackIncoming(ParticlePacket::class.java)
        harness.tick(times = DRAW_PERIOD_TICKS)

        // flat-small (64 × 40): its outer ring of 2 × 64 + 2 × 38 = 204 cells; 40 units × (1 centre + 12 points) = 520.
        assertEquals(BLOCKED_CELLS + UNITS * (1 + CIRCLE_POINTS), drawn)
        assertEquals(0, whileOff.collect().size)
    }

    @Test
    fun `a dead unit gets no circle`(env: Env) {
        val instance = env.createFlatInstance()
        val connection = env.createConnection()
        connection.connect(instance, Pos(4.0, 50.0, 4.0))
        val overlay = NavDebugOverlay(instance)
        overlay.show(tiny)
        overlay.toggle()
        val particles = connection.trackIncoming(ParticlePacket::class.java)

        val dead = view(id = 2, x = 5.5, z = 5.5).copy(state = UnitStateKind.DEAD, hp = 0.0)
        overlay.draw(
            output(tick = 0, units = listOf(view(id = 1, x = 3.5, z = 3.5), dead)),
            mapOf("footman" to unitDef("footman")),
        )

        // tiny (8 × 8): its outer ring of 2 × 8 + 2 × 6 = 28 cells; one live unit: 1 centre + 12 points.
        assertEquals(TINY_BLOCKED_CELLS + 1 + CIRCLE_POINTS, particles.collect().size)
    }

    @Test
    fun `a blocked cell is marked above its blocks, a tower included`(env: Env) {
        val instance = env.createFlatInstance()
        val connection = env.createConnection()
        connection.connect(instance, Pos(4.0, 50.0, 4.0))
        val overlay = NavDebugOverlay(instance)
        fun zone(terrain: Terrain, x: Int) = TerrainZone(terrain, CellRect(minX = x, maxX = x, minZ = 3, maxZ = 3))
        overlay.show(tiny.copy(terrain = listOf(zone(Terrain.WALL, 2).copy(height = 3), zone(Terrain.TOWER, 4))))
        overlay.toggle()
        val particles = connection.trackIncoming(ParticlePacket::class.java)

        overlay.draw(output(tick = 0, units = emptyList()), emptyMap())

        val heights = particles.collect().filter { it.z() == 3.5 }.associate { it.x() to it.y() }
        assertEquals(43 + 1.2, heights.getValue(2.5)) // a wall of 3 blocks on the floor at 40
        assertEquals(51 + 1.2, heights.getValue(4.5)) // a tower, 8 blocks higher
    }

    private companion object {
        val tiny = ArenaDef(
            id = "tiny",
            sizeX = 8,
            sizeZ = 8,
            floorY = 40,
            floorBlock = "stone",
            borderBlock = "stone",
            borderHeight = 1,
            deployZones = emptyMap(),
        )
        const val DRAW_PERIOD_TICKS = 5
        const val BLOCKED_CELLS = 204
        const val UNITS = 40
        const val CIRCLE_POINTS = 12
        const val TINY_BLOCKED_CELLS = 28
    }
}
