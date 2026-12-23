package fortlisa.apps.server.debug

import fortlisa.apps.server.ServerHarness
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

    private companion object {
        const val DRAW_PERIOD_TICKS = 5
        const val BLOCKED_CELLS = 204
        const val UNITS = 40
        const val CIRCLE_POINTS = 12
    }
}
