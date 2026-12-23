package fortlisa.apps.server.render.wsee

import fortlisa.battle.domain.api.DamageType
import fortlisa.battle.domain.api.Damaged
import fortlisa.battle.domain.api.UnitStateKind
import net.minestom.server.coordinate.Pos
import net.minestom.server.entity.Player
import net.minestom.server.network.packet.server.play.EntityMetaDataPacket
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import net.worldseed.multipart.events.AnimationCompleteEvent
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Integration/Server: the spike model driven through C4 (stream G deliverable, ADR 0015). */
@EnvTest
internal class WseeRendererTest {
    @Test
    fun `a spawned unit shows one entity per bone of its model, plus the root`(env: Env, @TempDir packDir: Path) {
        WseeModelPack.load(SpikeUnits.bbmodelDir, packDir)
        val instance = env.createFlatInstance()
        val driver = SpikeRenderDriver(WseeRenderer(instance), mapOf(SpikeUnits.TYPE to SpikeUnits.soldier))

        driver.apply(SpikeUnits.output(0, listOf(SpikeUnits.view(id = 1, x = 0.5, z = 0.5))))
        env.tick()

        assertEquals(SpikeUnits.BONES + 1, instance.entities.size)
    }

    @Test
    fun `a walking unit sends bone transforms to its viewers every tick`(env: Env, @TempDir packDir: Path) {
        WseeModelPack.load(SpikeUnits.bbmodelDir, packDir)
        val instance = env.createFlatInstance()
        val connection = env.createConnection()
        val player: Player = connection.connect(instance, Pos(0.0, SpikeUnits.FLOOR_Y + 1.0, -5.0))
        val renderer = WseeRenderer(instance).also { it.addViewer(player) }
        val driver = SpikeRenderDriver(renderer, mapOf(SpikeUnits.TYPE to SpikeUnits.soldier))
        driver.apply(SpikeUnits.output(0, listOf(SpikeUnits.view(id = 1, x = 0.5, z = 0.5))))
        env.tick()

        val metadata = connection.trackIncoming(EntityMetaDataPacket::class.java)
        for (tick in 1..10) {
            driver.apply(SpikeUnits.output(tick, listOf(SpikeUnits.view(id = 1, x = 0.5 + tick * 0.2, z = 0.5))))
            env.tick()
        }

        // The walk cycle rotates the four limbs: their display transforms change every tick.
        assertTrue(metadata.collect().size >= 10 * 4, "bone metadata packets: ${metadata.collect().size}")
    }

    @Test
    fun `the attack clip starts with the windup and plays to its end`(env: Env, @TempDir packDir: Path) {
        WseeModelPack.load(SpikeUnits.bbmodelDir, packDir)
        val instance = env.createFlatInstance()
        val driver = SpikeRenderDriver(WseeRenderer(instance), mapOf(SpikeUnits.TYPE to SpikeUnits.soldier))
        val completed = mutableListOf<String>()
        env.process().eventHandler().addListener(AnimationCompleteEvent::class.java) { completed += it.animation() }
        driver.apply(SpikeUnits.output(0, listOf(SpikeUnits.view(id = 1, x = 0.5, z = 0.5))))
        env.tick()

        val windup = SpikeUnits.view(id = 1, x = 0.5, z = 0.5)
            .copy(state = UnitStateKind.WINDUP, animation = "slash", animationStartTick = 1)
        for (tick in 1..SpikeUnits.SLASH_TICKS + 2) {
            driver.apply(SpikeUnits.output(tick, listOf(windup)))
            env.tick()
        }

        assertEquals(listOf("slash"), completed)
    }

    @Test
    fun `a damaged unit plays its hit clip`(env: Env, @TempDir packDir: Path) {
        WseeModelPack.load(SpikeUnits.bbmodelDir, packDir)
        val instance = env.createFlatInstance()
        val driver = SpikeRenderDriver(WseeRenderer(instance), mapOf(SpikeUnits.TYPE to SpikeUnits.soldier))
        val completed = mutableListOf<String>()
        env.process().eventHandler().addListener(AnimationCompleteEvent::class.java) { completed += it.animation() }
        val idle = SpikeUnits.view(id = 1, x = 0.5, z = 0.5).copy(state = UnitStateKind.IDLE, animation = "idle")
        driver.apply(SpikeUnits.output(0, listOf(idle)))
        env.tick()

        val hit = Damaged(sourceId = 2, targetId = 1, amount = 16.0, type = DamageType.HACK, hpAfter = 104.0)
        driver.apply(SpikeUnits.output(1, listOf(idle), listOf(hit)))
        repeat(times = 10) { env.tick() } // `hit` lasts 0.25 s = 5 ticks

        assertEquals(listOf("hit"), completed)
    }

    @Test
    fun `a unit gone from the output takes its bones with it`(env: Env, @TempDir packDir: Path) {
        WseeModelPack.load(SpikeUnits.bbmodelDir, packDir)
        val instance = env.createFlatInstance()
        val driver = SpikeRenderDriver(WseeRenderer(instance), mapOf(SpikeUnits.TYPE to SpikeUnits.soldier))
        driver.apply(SpikeUnits.output(0, listOf(SpikeUnits.view(id = 1, x = 0.5, z = 0.5))))
        env.tick()

        driver.apply(SpikeUnits.output(1, emptyList()))
        env.tick()

        assertEquals(0, instance.entities.size)
    }
}
