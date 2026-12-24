package fortlisa.apps.server.render

import fortlisa.apps.server.ServerHarness
import net.minestom.server.entity.metadata.display.BlockDisplayMeta
import net.minestom.server.instance.block.Block
import net.minestom.server.network.packet.server.play.ParticlePacket
import net.minestom.server.particle.Particle
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** architecture.md §Serveur, through FortLisaServer: the wounds and the gauges come with the bodies of the units. */
@EnvTest
internal class LayeredUnitRendererTest {
    @Test
    fun `the first blow of a battle shows a wound and a gauge, and a reset takes the gauges away`(env: Env) {
        val harness = ServerHarness(env)
        harness.type("scenario load pikemen-vs-troll", "battle start")
        val particles = harness.connection.trackIncoming(ParticlePacket::class.java)
        harness.tickUntil { gauges(harness) > 0 }
        val wounds = particles.collect().count { it.particle() == Particle.BLOCK.withBlock(Block.REDSTONE_BLOCK) }

        harness.type("battle reset")
        harness.tickUntil { harness.chatLines().count { it.startsWith("SCENARIO") } == 2 }

        assertTrue(wounds > 0, "no wound shown")
        assertEquals(0, gauges(harness))
    }

    private fun gauges(harness: ServerHarness) = harness.server.instance.entities.count { entity ->
        (entity.entityMeta as? BlockDisplayMeta)?.blockStateId == Block.BLACK_CONCRETE
    }
}
