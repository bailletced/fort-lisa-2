package fortlisa.apps.server.siege

import fortlisa.apps.server.ServerHarness
import net.minestom.server.coordinate.Pos
import net.minestom.server.entity.GameMode
import net.minestom.server.entity.Player
import net.minestom.server.entity.PlayerHand
import net.minestom.server.event.EventDispatcher
import net.minestom.server.event.player.PlayerChangeHeldSlotEvent
import net.minestom.server.event.player.PlayerHandAnimationEvent
import net.minestom.server.event.player.PlayerUseItemEvent
import net.minestom.server.instance.block.Block
import net.minestom.server.network.packet.server.play.ActionBarPacket
import net.minestom.server.network.packet.server.play.HitAnimationPacket
import net.minestom.server.network.packet.server.play.ParticlePacket
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import org.junit.jupiter.api.Test
import kotlin.math.hypot
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** docs/battle/features/siege.md: the last-keep siege as its player lives it (its rules: WaveTest, HeroTest). */
@EnvTest
internal class PlayedSiegeTest {
    @Test
    fun `a siege puts its player on foot in the keep, any other scenario gives the camera back`(env: Env) {
        val harness = ServerHarness(env)
        harness.load("last-keep")

        assertEquals(GameMode.ADVENTURE, harness.player.gameMode)
        assertTrue(harness.player.distanceTo(HERO_AT) < 0.1, "${harness.player.position}")

        harness.load("mirror-10v10")

        assertEquals(GameMode.CREATIVE, harness.player.gameMode)
        assertTrue(harness.player.itemInMainHand.isAir)
    }

    @Test
    fun `who arrives during a siege plays it too`(env: Env) {
        val harness = ServerHarness(env)
        harness.load("last-keep")
        harness.ring()

        val second = env.createConnection().connect(harness.server.instance, Pos(0.0, 100.0, 0.0))
        harness.tick(3)

        assertEquals(GameMode.ADVENTURE, second.gameMode)
        assertTrue(second.distanceTo(HERO_AT) < 2.0, "${second.position}")
    }

    @Test
    fun `the bell starts the battle`(env: Env) {
        val harness = ServerHarness(env)
        harness.load("last-keep")
        val actionBars = harness.connection.trackIncoming(ActionBarPacket::class.java)

        harness.ring()
        harness.tick(8)

        // 300 ticks before the first wave: 15 s.
        assertTrue("Wave 1/3 in 15 s" in actionBars.collect().last().toString())
    }

    @Test
    fun `a player who goes where their hero cannot is brought back to it`(env: Env) {
        val harness = ServerHarness(env)
        harness.load("last-keep")
        harness.ring()
        harness.tick(2)

        harness.player.refreshPosition(Pos(20.0, 65.0, 28.0)) // 50 blocks away at once: a hero does 0.4 a tick
        harness.tick(12)

        // 12 ticks × 0.4 = 4.8 blocks at most towards the player.
        assertTrue(harness.player.distanceTo(HERO_AT) < 6.0, "${harness.player.position}")
    }

    @Test
    fun `the hero follows its player who walks`(env: Env) {
        val harness = ServerHarness(env)
        harness.load("last-keep")
        harness.ring()
        harness.tick(2)

        repeat(40) { step ->
            harness.player.refreshPosition(Pos(HERO_X - 0.25 * (step + 1), 65.0, HERO_Z)) // 5 blocks a second
            harness.tick()
        }
        harness.tick(15) // long enough to be brought back, had the hero stayed behind

        assertTrue(harness.player.distanceTo(Pos(HERO_X - 10.0, 65.0, HERO_Z)) < 0.1, "${harness.player.position}")
    }

    @Test
    fun `a click shows the blow of the hero`(env: Env) {
        val harness = ServerHarness(env)
        harness.load("last-keep")
        harness.ring()
        harness.tick(3)
        val particles = harness.connection.trackIncoming(ParticlePacket::class.java)

        EventDispatcher.call(PlayerHandAnimationEvent(harness.player, PlayerHand.MAIN))
        harness.tick(2)

        assertTrue(particles.collect().any { "sweep_attack" in it.particle().name() })
    }

    @Test
    fun `an order key gives its order and leaves the sword in hand`(env: Env) {
        val harness = ServerHarness(env)
        harness.load("last-keep")
        harness.ring()
        harness.player.setHeldItemSlot(HeroOutfit.SWORD_SLOT.toByte())
        val actionBars = harness.connection.trackIncoming(ActionBarPacket::class.java)

        val event = PlayerChangeHeldSlotEvent(harness.player, 0, HeroOutfit.STAND_SLOT.toByte())
        EventDispatcher.call(event)
        harness.tick(5)

        assertTrue(event.isCancelled)
        assertTrue("Army: stand" in actionBars.collect().last().toString())
    }

    @Test
    fun `without its player the castle falls, and the bell starts a new siege`(env: Env) {
        val harness = ServerHarness(env)
        harness.load("last-keep")
        harness.ring()
        val hits = harness.connection.trackIncoming(HitAnimationPacket::class.java)

        harness.tickUntil { harness.chatLines().any { it.startsWith("RESULT") } }

        assertTrue(harness.chatLines().any { it.startsWith("RESULT winner=red reason=objective") })
        assertTrue(hits.collect().isNotEmpty(), "the hero was never hit")
        assertEquals(GameMode.ADVENTURE, harness.player.gameMode) // a spectator could not ring

        val actionBars = harness.connection.trackIncoming(ActionBarPacket::class.java)
        harness.ring()
        harness.tick(8)

        assertTrue("Wave 1/3" in actionBars.collect().last().toString())
    }

    @Test
    fun `the walls have a parapet, open at the ladders, for a siege only`(env: Env) {
        val harness = ServerHarness(env)
        harness.load("last-keep")
        val arena = harness.contentCatalog.resolve("last-keep").definition.arena
        val y = arena.floorY + arena.wallHeightAt(OUTSIDE_X + 1, 1) + 1
        val outside = (1 until arena.sizeZ - 1).map { z -> OUTSIDE_X to z }
        val (ladders, edge) = outside.partition { (x, z) -> arena.terrainAt(x, z).name == "LADDER" }
        val besideTheWall = edge.filter { (_, z) -> arena.terrainAt(OUTSIDE_X + 1, z).name == "WALL" }

        fun blocksAt(cells: List<Pair<Int, Int>>) =
            cells.map { (x, z) -> harness.server.instance.getBlock(x, y, z).name() }.toSet()

        assertEquals(setOf(Block.BARRIER.name()), blocksAt(besideTheWall))
        assertEquals(setOf(Block.AIR.name()), blocksAt(ladders))

        harness.load("mirror-10v10")

        assertNotEquals(setOf(Block.BARRIER.name()), blocksAt(besideTheWall))
    }

    private fun ServerHarness.load(scenarioId: String) {
        type("scenario load $scenarioId")
        tickUntil { chatLines().any { it.startsWith("SCENARIO $scenarioId ") } }
        tick(2)
    }

    private fun ServerHarness.ring() {
        player.setHeldItemSlot(HeroOutfit.BELL_SLOT.toByte())
        EventDispatcher.call(PlayerUseItemEvent(player, PlayerHand.MAIN, player.itemInMainHand, 0L))
        tick(2)
    }

    private fun Player.distanceTo(other: Pos): Double = hypot(position.x() - other.x(), position.z() - other.z())

    private companion object {
        const val HERO_X = 70.0
        const val HERO_Z = 28.0
        val HERO_AT = Pos(HERO_X, 65.0, HERO_Z)

        /** The cells outside the wall of last-keep, which stands at x 56 to 58. */
        const val OUTSIDE_X = 55
    }
}
