package fortlisa.apps.server.render.wsee

import fortlisa.battle.domain.api.DamageType
import fortlisa.battle.domain.api.Damaged
import fortlisa.battle.domain.api.UnitStateKind
import net.minestom.server.coordinate.Pos
import net.minestom.server.entity.EquipmentSlot
import net.minestom.server.item.ItemStack
import net.minestom.server.network.packet.server.play.EntityEquipmentPacket
import net.minestom.server.network.packet.server.play.EntityMetaDataPacket
import net.minestom.server.network.packet.server.play.SpawnEntityPacket
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import net.worldseed.multipart.model_bones.BoneEntity
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Integration/Server: the spike model driven through C4 (stream G deliverable, ADR 0015). */
@EnvTest
internal class WseeRendererTest {
    private val walker = SpikeUnits.view(id = 1, x = 0.5, z = 0.5)

    @Test
    fun `a spawned unit shows one entity per bone of its model, plus the root`(env: Env, @TempDir packDir: Path) {
        val scene = WseeScene(env, packDir)

        scene.play(0, listOf(walker))

        assertEquals(SpikeUnits.BONES + 1, scene.instance.entities.size)
    }

    @Test
    fun `a walking unit sends bone transforms to its viewers on every tick`(env: Env, @TempDir packDir: Path) {
        val scene = WseeScene(env, packDir)
        val viewer = scene.connect()
        for (tick in 0..BLEND_IN_TICKS) scene.play(tick, listOf(walker))

        val packetsPerTick = (BLEND_IN_TICKS + 1..BLEND_IN_TICKS + 10).map { tick ->
            viewer.received(EntityMetaDataPacket::class.java) {
                scene.play(tick, listOf(walker.copy(x = 0.5 + tick * 0.2)))
            }.size
        }

        // The walk cycle rotates the four limbs: their display transforms change on every tick.
        assertTrue(packetsPerTick.all { it >= 4 }, "bone metadata packets per tick: $packetsPerTick")
    }

    @Test
    fun `an update moves the root to the unit position and turns every bone to its yaw`(
        env: Env,
        @TempDir packDir: Path,
    ) {
        val scene = WseeScene(env, packDir)
        scene.play(0, listOf(walker))

        scene.play(1, listOf(walker.copy(x = 3.25, z = 1.5, yaw = 0.3)))

        // engine.md §1: mcYaw = toDegrees(yaw) − 90. WSEE leaves the root's yaw at 0 and faces each bone display
        // (a model looks along −Z in Blockbench, +Z in Minecraft), hence the extra half-turn.
        val mcYaw = Math.toDegrees(0.3) - 90.0
        val boneYaw = ((180.0 + mcYaw + 360.0) % 360.0).toFloat()
        val bones = scene.instance.entities.filterIsInstance<BoneEntity>().filter { it.name != "root" }
        assertEquals(listOf(Pos(3.25, SpikeUnits.FLOOR_Y + 1.0, 1.5)), scene.bones("root").map { it.position })
        assertEquals(List(SpikeUnits.BONES) { boneYaw }, bones.map { it.position.yaw })
    }

    @Test
    fun `the attack clip starts with the windup and plays to its end`(env: Env, @TempDir packDir: Path) {
        val scene = WseeScene(env, packDir)
        scene.play(0, listOf(walker))

        val windup = walker.copy(state = UnitStateKind.WINDUP, animation = "slash", animationStartTick = 1)
        for (tick in 1..SpikeUnits.SLASH_TICKS + 2) scene.play(tick, listOf(windup))

        assertEquals(listOf("slash"), scene.completedClips)
    }

    @Test
    fun `the same clip with a new start tick plays again from its start`(env: Env, @TempDir packDir: Path) {
        val scene = WseeScene(env, packDir)
        val first = walker.copy(state = UnitStateKind.WINDUP, animation = "slash", animationStartTick = 0)
        val second = first.copy(animationStartTick = 5)

        for (tick in 0..4) scene.play(tick, listOf(first))
        for (tick in 5..SpikeUnits.SLASH_TICKS + 2) scene.play(tick, listOf(second))
        val completedBeforeTheFirstEnd = scene.completedClips.toList()
        for (tick in SpikeUnits.SLASH_TICKS + 3..SpikeUnits.SLASH_TICKS + 7) scene.play(tick, listOf(second))

        // Without the restart, `slash` would have completed by tick 17; restarted at tick 5, it ends near tick 20.
        assertEquals(emptyList(), completedBeforeTheFirstEnd)
        assertEquals(listOf("slash"), scene.completedClips)
    }

    @Test
    fun `a damaged unit plays its hit clip`(env: Env, @TempDir packDir: Path) {
        val scene = WseeScene(env, packDir)
        val idle = walker.copy(state = UnitStateKind.IDLE, animation = "idle")
        scene.play(0, listOf(idle))

        scene.play(1, listOf(idle), listOf(damaged(targetId = 1)))
        for (tick in 2..SpikeUnits.HIT_TICKS + 3) scene.play(tick, listOf(idle))

        assertEquals(listOf("hit"), scene.completedClips)
    }

    @Test
    fun `a hit during an attack falls back to idle, not to the walk cycle`(env: Env, @TempDir packDir: Path) {
        val scene = WseeScene(env, packDir)
        val viewer = scene.connect()
        for (tick in 0..3) scene.play(tick, listOf(walker.copy(animationStartTick = 0)))
        val windup = walker.copy(state = UnitStateKind.WINDUP, animation = "slash", animationStartTick = 4)
        scene.play(4, listOf(windup))
        scene.play(5, listOf(windup), listOf(damaged(targetId = 1)))
        var tick = scene.playUntilCompleted("hit", firstTick = 6, listOf(windup))

        val legIds = (scene.bones("leg_left") + scene.bones("leg_right")).map { it.entityId }.toSet()
        val legPackets = viewer.received(EntityMetaDataPacket::class.java) {
            repeat(times = 5) { scene.play(tick++, listOf(windup)) }
        }.filter { it.entityId in legIds }

        // Only `walk` moves the legs: none of their transforms changes once `hit` hands back to the loop.
        assertEquals(emptyList(), legPackets)
    }

    @Test
    fun `once death completes the unit keeps its last pose, without walking again`(env: Env, @TempDir packDir: Path) {
        val scene = WseeScene(env, packDir)
        val viewer = scene.connect()
        for (tick in 0..3) scene.play(tick, listOf(walker))
        val dead = walker.copy(state = UnitStateKind.DEAD, animation = "death", animationStartTick = 4)
        var tick = scene.playUntilCompleted("death", firstTick = 4, listOf(dead))

        val packets = viewer.received(EntityMetaDataPacket::class.java) {
            repeat(times = 5) { scene.play(tick++, listOf(dead)) }
        }

        // No transform at all: the client keeps the last frame drawn, and no loop takes over.
        assertEquals(emptyList(), packets)
    }

    @Test
    fun `a viewer added after the spawn receives every model`(env: Env, @TempDir packDir: Path) {
        val scene = WseeScene(env, packDir)
        scene.play(0, listOf(walker, SpikeUnits.view(id = 2, x = 3.5, z = 0.5)))
        val viewer = scene.connect(watch = false)

        val spawns = viewer.received(SpawnEntityPacket::class.java) { scene.renderer.addViewer(viewer.player) }

        assertEquals(2 * (SpikeUnits.BONES + 1), spawns.size)
    }

    @Test
    fun `a removed viewer receives no more bone transforms`(env: Env, @TempDir packDir: Path) {
        val scene = WseeScene(env, packDir)
        val viewer = scene.connect()
        scene.play(0, listOf(walker))

        scene.renderer.removeViewer(viewer.player)
        val packets = viewer.received(EntityMetaDataPacket::class.java) {
            for (tick in 1..5) scene.play(tick, listOf(walker.copy(x = 0.5 + tick * 0.2)))
        }

        assertEquals(emptyList(), packets)
    }

    @Test
    fun `the root reaches a viewer with one empty equipment slot, not a null packet (EmptyEquipmentRootBone)`(
        env: Env,
        @TempDir packDir: Path,
    ) {
        val scene = WseeScene(env, packDir)
        val viewer = scene.connect()

        val equipment = viewer.received(EntityEquipmentPacket::class.java) { scene.play(0, listOf(walker)) }

        assertEquals(listOf(mapOf(EquipmentSlot.HELMET to ItemStack.AIR)), equipment.map { it.equipments })
    }

    @Test
    fun `a damage on a unit that is not shown fails loudly`(env: Env, @TempDir packDir: Path) {
        val scene = WseeScene(env, packDir)
        scene.play(0, listOf(walker))

        assertFailsWith<NoSuchElementException> { scene.renderer.onEvent(damaged(targetId = 2)) }
    }

    @Test
    fun `a unit gone from the output takes its bones with it`(env: Env, @TempDir packDir: Path) {
        val scene = WseeScene(env, packDir)
        scene.play(0, listOf(walker))

        scene.play(1, emptyList())

        assertEquals(0, scene.instance.entities.size)
    }

    @Test
    fun `clear removes every model from the instance`(env: Env, @TempDir packDir: Path) {
        val scene = WseeScene(env, packDir)
        scene.play(0, listOf(walker, SpikeUnits.view(id = 2, x = 3.5, z = 0.5)))

        scene.driver.reset()
        scene.play(1, emptyList())

        assertEquals(0, scene.instance.entities.size)
    }

    private fun damaged(targetId: Int) =
        Damaged(sourceId = 9, targetId = targetId, amount = 16.0, type = DamageType.HACK, hpAfter = 104.0)

    private companion object {
        const val BLEND_IN_TICKS = 5 // a loop fades in over 3 ticks (WseeRenderer.BLEND_TICKS)
    }
}
