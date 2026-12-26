package fortlisa.apps.server.dwelling

import fortlisa.apps.server.ServerHarness
import fortlisa.apps.server.siege.HeroOutfit
import net.minestom.server.coordinate.Pos
import net.minestom.server.coordinate.Vec
import net.minestom.server.entity.EntityType
import net.minestom.server.entity.PlayerHand
import net.minestom.server.event.EventDispatcher
import net.minestom.server.event.player.PlayerSwapItemEvent
import net.minestom.server.event.player.PlayerUseItemEvent
import net.minestom.server.instance.block.Block
import net.minestom.server.item.Material
import net.minestom.server.network.packet.server.play.ActionBarPacket
import net.minestom.server.network.packet.server.play.SetCooldownPacket
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import org.junit.jupiter.api.Test
import kotlin.math.ceil
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** docs/battle/features/dwelling.md: the first dwelling as its player lives it (its rules: LightTest, HandsTest). */
@EnvTest
internal class PlayedDwellingTest {
    @Test
    fun `the light a player takes is a lantern in their hand, and lights their way`(env: Env) {
        val harness = started(env)
        harness.walk(LIGHT.x(), LIGHT.z())
        val actionBars = harness.connection.trackIncoming(ActionBarPacket::class.java)
        harness.tick(5)
        // Alone, the companion may have taken it already: F takes it from them all the same.
        assertTrue("[F] Take the light" in actionBars.collect().last().toString())

        harness.useHands()
        harness.tick(7)

        assertEquals(Material.LANTERN, harness.player.itemInOffHand.material())
        assertTrue(harness.lightsAround(harness.player.position).isNotEmpty())

        harness.useHands()
        harness.tick(3)

        assertTrue(harness.player.itemInOffHand.isAir)
    }

    @Test
    fun `the light set, the room lights up and a ruin rises, until the next session`(env: Env) {
        val harness = started(env)
        val instance = harness.server.instance
        val litBefore = harness.lightsAround(HEARTH)
        harness.escortTheLight()
        val inTheBreach = Vec(22.0, 65.0, 36.0)
        assertTrue(harness.lightsAround(HEARTH).size > litBefore.size)
        assertEquals(Block.AIR, instance.getBlock(inTheBreach))

        harness.walk(26.0, 36.5)
        harness.useHands()
        harness.tick(2)

        assertEquals(Block.DEEPSLATE_BRICKS, instance.getBlock(inTheBreach))
        assertTrue(harness.player.position.distance(Pos(26.0, 65.0, 36.5)) < 1.0, "${harness.player.position}")

        harness.type("battle reset")
        harness.tick(1)
        assertEquals(Block.AIR, instance.getBlock(inTheBreach))
        assertTrue(harness.lightsAround(HEARTH).isEmpty(), "${harness.lightsAround(HEARTH)}")
    }

    @Test
    fun `the lance found at the top of the stair replaces the sword`(env: Env) {
        val harness = started(env)
        harness.escortTheLight()
        harness.walk(48.0, 9.5)
        harness.useHands()
        harness.tick(3)
        harness.walk(49.3, 9.9, speed = 0.2)
        harness.climb(to = 70.0)
        harness.walk(51.5, 9.9, y = 70.0)

        harness.useHands()
        harness.tick(3)

        assertEquals(HeroOutfit.LANCE, harness.player.inventory.getItemStack(HeroOutfit.SWORD_SLOT))
    }

    @Test
    fun `the shockwave greys out the weapon until it is ready again`(env: Env) {
        val harness = started(env)
        val cooldowns = harness.connection.trackIncoming(SetCooldownPacket::class.java)

        EventDispatcher.call(
            PlayerUseItemEvent(harness.player, PlayerHand.MAIN, harness.player.itemInMainHand, 0L),
        )
        harness.tick(3)

        val wayfarer = harness.contentCatalog.resolve(ID).definition.unitTypes.first { it.id == "wayfarer" }
        val expected = SetCooldownPacket("minecraft:iron_sword", wayfarer.abilities[1].cooldownTicks)
        assertEquals(listOf(expected), cooldowns.collect())
    }

    @Test
    fun `another scenario leaves nothing of the dwelling`(env: Env) {
        val harness = started(env)
        harness.escortTheLight()

        harness.load("mirror-10v10")

        val left = harness.server.instance.entities.filter {
            it.entityType == EntityType.TEXT_DISPLAY || it.entityType == EntityType.ITEM_DISPLAY
        }
        assertTrue(left.isEmpty(), "$left")
        assertTrue(harness.lightsAround(HEARTH).isEmpty())
        assertTrue(harness.player.itemInOffHand.isAir)
    }

    private fun started(env: Env): ServerHarness {
        val harness = ServerHarness(env)
        harness.load(ID)
        harness.player.setHeldItemSlot(HeroOutfit.BELL_SLOT.toByte())
        EventDispatcher.call(
            PlayerUseItemEvent(harness.player, PlayerHand.MAIN, harness.player.itemInMainHand, 0L),
        )
        harness.tick(3)
        return harness
    }

    private fun ServerHarness.load(scenarioId: String) {
        type("scenario load $scenarioId")
        tickUntil { chatLines().any { it.startsWith("SCENARIO $scenarioId ") } }
        tick(2)
    }

    /** By the gap in the fallen wall; the lurkers there may bite, not stop. */
    private fun ServerHarness.escortTheLight() {
        walk(LIGHT.x(), LIGHT.z())
        useHands()
        tick(2)
        walk(44.0, 35.0)
        walk(44.0, 30.0)
        walk(HEARTH.x(), HEARTH.z())
        useHands()
        tick(60) // the whole room: 48 blocks from the hearth at most, one a tick
    }

    private fun ServerHarness.walk(x: Double, z: Double, y: Double = 65.0, speed: Double = 0.28) {
        val from = player.position
        val way = Vec(x - from.x(), y - from.y(), z - from.z())
        val steps = ceil(way.length() / speed).toInt()
        for (step in 1..steps) {
            player.refreshPosition(from.add(way.mul(step.toDouble() / steps)))
            tick()
        }
        tick(3) // the hero follows a little behind
    }

    private fun ServerHarness.climb(to: Double) = walk(player.position.x(), player.position.z(), y = to, speed = 0.118)

    private fun ServerHarness.useHands() =
        EventDispatcher.call(PlayerSwapItemEvent(player, player.itemInOffHand, player.itemInMainHand))

    /** The blocks of light within 12 blocks. */
    private fun ServerHarness.lightsAround(center: Pos): List<Vec> {
        val near = -12..12
        return near.flatMap { x ->
            (0..8).flatMap { y ->
                near.map { z ->
                    center.asVec().add(
                        Vec(x.toDouble(), y.toDouble(), z.toDouble()),
                    )
                }
            }
        }
            .filter { it.x() in 0.0..64.0 && it.z() in 0.0..48.0 }
            .filter { server.instance.getBlock(it).compare(Block.LIGHT) }
    }

    private companion object {
        const val ID = "first-dwelling"
        val LIGHT = Pos(55.5, 65.0, 41.5)
        val HEARTH = Pos(40.5, 65.0, 20.5)
    }
}
