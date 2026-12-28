package fortlisa.apps.server.siege

import fortlisa.apps.server.RecordingTraceFiles
import fortlisa.apps.server.ServerHarness
import net.minestom.server.coordinate.Pos
import net.minestom.server.coordinate.Vec
import net.minestom.server.entity.GameMode
import net.minestom.server.entity.Player
import net.minestom.server.entity.PlayerHand
import net.minestom.server.event.EventDispatcher
import net.minestom.server.event.player.PlayerChangeHeldSlotEvent
import net.minestom.server.event.player.PlayerDisconnectEvent
import net.minestom.server.event.player.PlayerHandAnimationEvent
import net.minestom.server.event.player.PlayerSwapItemEvent
import net.minestom.server.event.player.PlayerUseItemEvent
import net.minestom.server.instance.block.Block
import net.minestom.server.network.packet.server.play.ActionBarPacket
import net.minestom.server.network.packet.server.play.HitAnimationPacket
import net.minestom.server.network.packet.server.play.ParticlePacket
import net.minestom.server.network.packet.server.play.SetTitleTextPacket
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.test.assertEquals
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
    fun `the bell starts the battle, as the player is told`(env: Env) {
        val harness = ServerHarness(env)
        harness.load("last-keep")
        val before = harness.connection.trackIncoming(ActionBarPacket::class.java)
        harness.tick(8)
        assertTrue("Ring the bell" in before.collect().last().toString())

        val after = harness.connection.trackIncoming(ActionBarPacket::class.java)
        harness.ring()
        harness.tick(8)

        // 300 ticks before the first wave: 15 s.
        assertTrue("Wave 1/3 in 15 s" in after.collect().last().toString())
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
    fun `a player climbs to the wall and back without being held`(env: Env) {
        val harness = ServerHarness(env)
        harness.load("last-keep")
        harness.ring()
        harness.tick(2)

        fun walk(x: Double, y: Double, z: Double, speed: Double) {
            val from = harness.player.position
            val way = Vec(x - from.x(), y - from.y(), z - from.z())
            val steps = ceil(way.length() / speed).toInt()
            for (step in 1..steps) {
                val at = from.add(way.mul(step.toDouble() / steps))
                harness.player.refreshPosition(at)
                harness.tick()
                assertEquals(0.0, harness.player.position.distance(at), 1e-9, "held at $at")
            }
        }
        walk(61.0, 65.0, 22.2, speed = 0.28) // a sprint
        walk(59.3, 65.0, 22.2, speed = 0.21)
        // Against the ladder, off its centre, at the speed of a Minecraft ladder.
        walk(59.3, 70.0, 22.2, speed = 0.118)
        walk(57.0, 70.0, 22.2, speed = 0.21)
        harness.tick(20)
        walk(59.3, 70.0, 22.2, speed = 0.21)
        walk(59.3, 65.0, 22.2, speed = 0.15)
        walk(65.0, 65.0, 22.2, speed = 0.28)
        harness.tick(20)

        assertEquals(65.0, harness.player.position.x(), 1e-9)
    }

    @Test
    fun `during the replay of a siege, the players present watch`(env: Env) {
        val traceFiles = RecordingTraceFiles()
        val harness = ServerHarness(env, traceFiles)
        harness.load("last-keep")
        harness.type("replay play data/goldens/last-keep.replay.json")
        harness.tickUntil { harness.chatLines().any { it.startsWith("SCENARIO last-keep") && it.endsWith("(replay)") } }
        harness.type("trace record on")

        EventDispatcher.call(PlayerHandAnimationEvent(harness.player, PlayerHand.MAIN))
        harness.tick(20)

        assertEquals(GameMode.CREATIVE, harness.player.gameMode)
        assertTrue(harness.player.itemInMainHand.isAir)
        assertTrue(traceFiles.sinks.single().outputs.all { it.siege?.heroes?.isEmpty() == true })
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
    fun `a right click with the sword, or F, is the shockwave`(env: Env) {
        val harness = ServerHarness(env)
        for (gesture in listOf({ harness.rightClick() }, { harness.swapHands() })) {
            harness.load("last-keep")
            harness.ring()
            harness.player.setHeldItemSlot(HeroOutfit.SWORD_SLOT.toByte())
            harness.tick(3)
            val particles = harness.connection.trackIncoming(ParticlePacket::class.java)

            gesture()
            harness.tick(2)

            assertTrue(particles.collect().any { it.particle().name() == "minecraft:explosion" })
        }
    }

    @Test
    fun `the hero of a player who disconnects leaves the battle`(env: Env) {
        val traceFiles = RecordingTraceFiles()
        val harness = ServerHarness(env, traceFiles)
        harness.load("last-keep")
        val second = env.createConnection().connect(harness.server.instance, Pos(0.0, 100.0, 0.0))
        harness.type("trace record on")
        harness.ring()
        harness.tick(3)

        EventDispatcher.call(PlayerDisconnectEvent(second))
        harness.tick(2)

        val heroCounts = traceFiles.sinks.single().outputs.mapNotNull { it.siege?.heroes?.size }
        assertEquals(listOf(2, 1), heroCounts.distinct().takeLast(2))
    }

    @Test
    fun `a fallen player watches, then comes back on foot in the keep`(env: Env) {
        val harness = ServerHarness(env)
        harness.load("last-keep")
        harness.ring()

        val hits = harness.connection.trackIncoming(HitAnimationPacket::class.java)
        harness.tickUntil { harness.player.gameMode == GameMode.SPECTATOR }
        assertTrue(hits.collect().isNotEmpty(), "the player never saw a blow")
        harness.tickUntil { harness.player.gameMode == GameMode.ADVENTURE }

        assertTrue(harness.chatLines().none { it.startsWith("RESULT") }, "the battle ended before the hero came back")
        assertTrue(harness.player.distanceTo(HERO_AT) < 1.0, "${harness.player.position}")
    }

    @Test
    fun `the order keys give their order and leave the sword in hand`(env: Env) {
        val harness = ServerHarness(env)
        harness.load("last-keep")
        harness.ring()
        assertEquals(HeroOutfit.SWORD_SLOT, harness.player.heldSlot.toInt()) // no longer the bell

        val orders = listOf(
            HeroOutfit.RALLY_SLOT to "rally",
            HeroOutfit.STAND_SLOT to "stand",
            HeroOutfit.ASSAULT_SLOT to "assault",
        )
        for ((slot, order) in orders) {
            val actionBars = harness.connection.trackIncoming(ActionBarPacket::class.java)
            val event = PlayerChangeHeldSlotEvent(harness.player, 0, slot.toByte())
            EventDispatcher.call(event)
            harness.tick(5)

            assertTrue(event.isCancelled)
            assertTrue("Army: $order" in actionBars.collect().last().toString())
        }
    }

    @Test
    fun `without its player the castle falls, and the bell starts a new siege`(env: Env) {
        val harness = ServerHarness(env)
        harness.load("last-keep")
        val titles = harness.connection.trackIncoming(SetTitleTextPacket::class.java)
        val firstStart = logged { harness.ring() }

        harness.tickUntil { harness.chatLines().any { it.startsWith("RESULT") } }

        assertTrue(harness.chatLines().any { it.startsWith("RESULT winner=red reason=objective") })
        val announced = titles.collect().map { it.title().toString() }
        assertEquals(3, announced.size)
        val expected = listOf("Wave 1 of 3", "Wave 2 of 3", "The banner has fallen")
        for ((title, text) in announced.zip(expected)) assertTrue(text in title, title)
        assertEquals(GameMode.ADVENTURE, harness.player.gameMode) // a spectator could not ring

        val actionBars = harness.connection.trackIncoming(ActionBarPacket::class.java)
        val secondStart = logged { harness.ring() }
        harness.tick(8)

        assertTrue("Wave 1/3" in actionBars.collect().last().toString())
        // Other draws than the first time, unlike /battle reset.
        val scenarioLine = "SCENARIO last-keep seed="
        fun seeds() = harness.chatLines().filter { it.startsWith(scenarioLine) }.map { it.removePrefix(scenarioLine) }
        assertEquals(listOf("1", "2"), seeds())
        harness.type("battle reset")
        harness.tick(1)
        assertEquals("2", seeds().last())
        // How the prototype measures whether players play again (ADR 0031).
        val starts = listOf(firstStart, secondStart).map { it.lines().single { line -> "siege started by" in line } }
        assertEquals(listOf(false, true), starts.map { it.endsWith(", again") }, "$starts")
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
        val beyondTheLadders = ladders.map { (x, z) -> x - 1 to z }
        assertEquals(setOf(Block.BARRIER.name()), blocksAt(beyondTheLadders)) // nobody jumps over a ladder

        harness.load("mirror-10v10")

        assertEquals(setOf(Block.AIR.name()), blocksAt(besideTheWall))
    }

    private fun ServerHarness.load(scenarioId: String) {
        type("scenario load $scenarioId")
        tickUntil { chatLines().any { it.startsWith("SCENARIO $scenarioId ") } }
        tick(2)
    }

    /** What the server writes to its log, the standard output, during [action]. */
    private fun logged(action: () -> Unit): String {
        val console = System.out
        val written = ByteArrayOutputStream()
        System.setOut(PrintStream(written, true))
        try {
            action()
        } finally {
            System.setOut(console)
        }
        return written.toString()
    }

    private fun ServerHarness.ring() {
        player.setHeldItemSlot(HeroOutfit.BELL_SLOT.toByte())
        rightClick()
        tick(2)
    }

    private fun ServerHarness.rightClick() =
        EventDispatcher.call(PlayerUseItemEvent(player, PlayerHand.MAIN, player.itemInMainHand, 0L))

    private fun ServerHarness.swapHands() =
        EventDispatcher.call(PlayerSwapItemEvent(player, player.itemInOffHand, player.itemInMainHand))

    private fun Player.distanceTo(other: Pos): Double = hypot(position.x() - other.x(), position.z() - other.z())

    private companion object {
        const val HERO_X = 70.0
        const val HERO_Z = 28.0
        val HERO_AT = Pos(HERO_X, 65.0, HERO_Z)

        /** The cells outside the wall of last-keep, which stands at x 56 to 58. */
        const val OUTSIDE_X = 55
    }
}
