package fortlisa.apps.server.render

import fortlisa.apps.server.ServerTestData.arenaInstance
import fortlisa.apps.server.ServerTestData.unitDef
import fortlisa.apps.server.ServerTestData.view
import fortlisa.battle.domain.api.BattleStarted
import fortlisa.battle.domain.api.DamageType
import fortlisa.battle.domain.api.Damaged
import net.minestom.server.coordinate.Pos
import net.minestom.server.instance.block.Block
import net.minestom.server.network.packet.server.play.ParticlePacket
import net.minestom.server.particle.Particle
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

/** architecture.md §Serveur: red crumbs burst from the chest of a wounded unit. */
@EnvTest
internal class WoundRendererTest {
    @Test
    fun `a blow shows red crumbs at the chest of its target, more for a heavy one, and nothing else does`(env: Env) {
        val instance = arenaInstance(env)
        val connection = env.createConnection()
        connection.connect(instance, Pos(10.5, 70.0, 5.0))
        val renderer = WoundRenderer(instance)
        renderer.spawn(view(id = 1), unitDef("footman"))
        renderer.update(view(id = 1, x = 12.0, z = 11.0))
        val particles = connection.trackIncoming(ParticlePacket::class.java)

        renderer.onEvent(BattleStarted)
        for (amount in listOf(3.0, 45.0, 300.0)) renderer.onEvent(Damaged(9, 1, amount, DamageType.HACK, hpAfter = 1.0))
        env.tick()

        val packets = particles.collect()
        assertEquals(listOf(5, 15, 25), packets.map { it.particleCount() }) // a third of the damage, from 5 to 25
        assertEquals(Triple(12.0, 66.0, 11.0), packets[0].run { Triple(x(), y(), z()) })
        assertEquals(Particle.BLOCK.withBlock(Block.REDSTONE_BLOCK), packets[0].particle())
    }
}
