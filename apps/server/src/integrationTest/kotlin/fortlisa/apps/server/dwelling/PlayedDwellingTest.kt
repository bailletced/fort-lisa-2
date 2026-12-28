package fortlisa.apps.server.dwelling

import fortlisa.apps.server.ServerHarness
import fortlisa.apps.server.arena.ArenaGenerator
import fortlisa.apps.server.runner.SessionPlan
import fortlisa.apps.server.siege.BladeLook
import fortlisa.apps.server.siege.HeldClip
import fortlisa.apps.server.siege.HeldWeapon
import fortlisa.apps.server.siege.HeroHands
import fortlisa.apps.server.siege.HeroOutfit
import fortlisa.apps.server.siege.SiegeRoster
import fortlisa.apps.server.siege.SiegeStage
import fortlisa.apps.server.siege.WeaponShape
import fortlisa.battle.application.reader.ResolvedScenario
import fortlisa.battle.domain.api.AttackStarted
import fortlisa.battle.domain.api.BattleEvent
import fortlisa.battle.domain.api.DwellingView
import fortlisa.battle.domain.api.EndReason
import fortlisa.battle.domain.api.Gift
import fortlisa.battle.domain.api.HeroView
import fortlisa.battle.domain.api.KnockedBack
import fortlisa.battle.domain.api.MatchEnded
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.SiegeView
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.def.CellRect
import fortlisa.battle.domain.def.PlaceDef
import fortlisa.battle.domain.def.Terrain
import fortlisa.battle.domain.def.TerrainZone
import net.minestom.server.coordinate.Pos
import net.minestom.server.coordinate.Vec
import net.minestom.server.entity.EntityType
import net.minestom.server.entity.PlayerHand
import net.minestom.server.event.EventDispatcher
import net.minestom.server.event.player.PlayerHandAnimationEvent
import net.minestom.server.event.player.PlayerSwapItemEvent
import net.minestom.server.event.player.PlayerUseItemEvent
import net.minestom.server.instance.block.Block
import net.minestom.server.network.packet.server.play.ActionBarPacket
import net.minestom.server.network.packet.server.play.ParticlePacket
import net.minestom.server.network.packet.server.play.SetCooldownPacket
import net.minestom.server.particle.Particle
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import org.junit.jupiter.api.Test
import kotlin.math.ceil
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** docs/battle/features/dwelling.md: the first dwelling as its player lives it (its rules: LightTest, HandsTest). */
@EnvTest
internal class PlayedDwellingTest {
    @Test
    fun `the fire lights the way, and calls back who leaves it`(env: Env) {
        val harness = started(env)
        assertTrue(harness.lightsAround(LIGHT).isNotEmpty())
        val actionBars = harness.connection.trackIncoming(ActionBarPacket::class.java)
        harness.tick(5)
        assertTrue("Follow the fire" in actionBars.collect().last().toString())

        val awayActionBars = harness.connection.trackIncoming(ActionBarPacket::class.java)
        harness.walk(44.0, 37.0)
        harness.walk(44.0, 26.0)
        harness.walk(42.0, 20.0)
        harness.tick(5)

        assertTrue("The fire waits for you" in awayActionBars.collect().last().toString())
    }

    @Test
    fun `with nothing to use, the hands send a wave of fire`(env: Env) {
        val harness = started(env)
        harness.tick(5)
        val particles = harness.connection.trackIncoming(ParticlePacket::class.java)

        harness.useHands()
        harness.tick(12)

        val flames = particles.collect().filter { it.particle() == Particle.FLAME }
        assertTrue(flames.map { it.x() }.distinct().size > 5, "${flames.size}")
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

        val besideTheTop = Vec(21.0, 68.0, 36.0)
        assertEquals(Block.DEEPSLATE_BRICKS, instance.getBlock(inTheBreach))
        assertEquals(Block.BARRIER, instance.getBlock(besideTheTop))
        assertTrue(harness.player.position.distance(Pos(26.0, 65.0, 36.5)) < 1.0, "${harness.player.position}")

        harness.type("battle reset")
        harness.tick(1)
        assertEquals(Block.AIR, instance.getBlock(inTheBreach))
        assertEquals(Block.AIR, instance.getBlock(besideTheTop))
        assertTrue(harness.lightsAround(HEARTH).isEmpty(), "${harness.lightsAround(HEARTH)}")
    }

    @Test
    fun `the sword follows each blow of the chain, then rests`(env: Env) {
        val harness = started(env)
        val sword = HeldWeapon(WeaponShape.SWORD, BladeLook.BARE)
        val seen = List(60) {
            if (it < 30) EventDispatcher.call(PlayerHandAnimationEvent(harness.player, PlayerHand.MAIN))
            harness.tick()
            harness.player.inventory.getItemStack(HeroOutfit.SWORD_SLOT)
        }

        // A blow is seen from its first tick to its impact, whatever cuts it short afterwards.
        for (clip in listOf(HeldClip.SLASH_RIGHT, HeldClip.SLASH_LEFT, HeldClip.SMASH)) {
            assertTrue((0..clip.strikeTick).all { sword.at(clip, it) in seen }, "$clip")
        }
        assertEquals(sword.idle, seen.last())
    }

    @Test
    fun `each gesture lands with the blow of the engine`(env: Env) {
        val wayfarer = ServerHarness(env).contentCatalog.resolve(ID).definition.unitTypes.first { it.id == "wayfarer" }

        for (ability in wayfarer.abilities) {
            assertEquals(ability.windupTicks, HeroHands.clipOf(ability).strikeTick, ability.id)
        }
    }

    @Test
    fun `an ability without a gesture of the hand is refused before the battle`(env: Env) {
        val harness = ServerHarness(env)
        val plan = harness.plan()
        val definition = plan.resolvedScenario.definition
        val unitTypes = definition.unitTypes.map { unit ->
            unit.copy(abilities = unit.abilities.map { it.copy(animation = "juggle") })
        }
        val juggling = plan.resolvedScenario.copy(definition = definition.copy(unitTypes = unitTypes))
        val stage = SiegeStage(harness.server.instance, SiegeRoster())

        val error = assertFailsWith<IllegalStateException> {
            stage.sessionStarted(plan.copy(resolvedScenario = juggling))
        }

        assertTrue("'juggle'" in error.message.orEmpty(), error.message)
    }

    @Test
    fun `a blow cut short by a knockback shows no strike`(env: Env) {
        val harness = ServerHarness(env)
        harness.load(ID)
        val siegeRoster = SiegeRoster().apply { admit(harness.player) }
        val stage = SiegeStage(harness.server.instance, siegeRoster).also { it.sessionStarted(harness.plan()) }
        val playerId = siegeRoster.heroPlayers.getValue(harness.player).playerId
        val hero = HeroView(playerId, unitId = 5, respawnTicks = 0, cooldowns = List(6) { 0 })
        fun shown(tick: Int, event: BattleEvent) = output(event)
            .let { it.copy(tick = tick, siege = it.siege?.copy(heroes = listOf(hero))) }
        val sword = HeldWeapon(WeaponShape.SWORD, BladeLook.BARE)

        stage.ticked(shown(1, AttackStarted(5, targetId = null, "smash")), emptyMap())
        val thrown = KnockedBack(5, sourceId = 9, dirX = 1.0, dirZ = 0.0, distance = 2.0, ticks = 6)
        stage.ticked(shown(3, thrown), emptyMap())

        assertEquals(sword.idle, harness.player.inventory.getItemStack(HeroOutfit.SWORD_SLOT))
    }

    @Test
    fun `the blade takes the look of the last gift, and rests once the battle is over`(env: Env) {
        val harness = ServerHarness(env)
        harness.load(ID)
        val siegeRoster = SiegeRoster().apply { admit(harness.player) }
        val stage = SiegeStage(harness.server.instance, siegeRoster).also { it.sessionStarted(harness.plan()) }
        val playerId = siegeRoster.heroPlayers.getValue(harness.player).playerId
        val hero = HeroView(playerId, unitId = 5, respawnTicks = 0, cooldowns = List(6) { 0 }, gifts = GIFTS)
        val striking = output(AttackStarted(5, targetId = null, "smash"))
            .let { it.copy(siege = it.siege?.copy(heroes = listOf(hero))) }
        val sword = HeldWeapon(WeaponShape.SWORD, BladeLook.PATIENCE)

        stage.ticked(striking, emptyMap())
        assertEquals(sword.at(HeldClip.SMASH, 0), harness.player.inventory.getItemStack(HeroOutfit.SWORD_SLOT))

        // The lance has no such slash: found during one, it does not finish it.
        val armed = hero.copy(weapon = 4)
        stage.ticked(striking.copy(events = listOf(AttackStarted(5, targetId = null, "slash_left"))), emptyMap())
        val found = striking.siege?.copy(heroes = listOf(armed))
        stage.ticked(striking.copy(tick = 2, events = emptyList(), siege = found), emptyMap())
        val lance = HeldWeapon(WeaponShape.LANCE, BladeLook.PATIENCE)
        assertEquals(lance.idle, harness.player.inventory.getItemStack(HeroOutfit.SWORD_SLOT))

        stage.ticked(striking.copy(tick = 9, phase = MatchPhase.ENDED, events = emptyList()), emptyMap())
        assertEquals(sword.idle, harness.player.inventory.getItemStack(HeroOutfit.SWORD_SLOT))
    }

    @Test
    fun `the lance found on the way replaces the sword`(env: Env) {
        val harness = started(env)
        harness.walk(44.0, 37.0)
        harness.walk(44.0, 30.0)
        harness.walk(47.5, 24.5)

        harness.useHands()
        harness.tick(3)

        val lance = HeldWeapon(WeaponShape.LANCE, BladeLook.BARE)
        assertEquals(lance.idle, harness.player.inventory.getItemStack(HeroOutfit.SWORD_SLOT))
    }

    @Test
    fun `the skill greys out the weapon until it is ready again, or a new session`(env: Env) {
        val harness = started(env)
        val cooldowns = harness.connection.trackIncoming(SetCooldownPacket::class.java)
        EventDispatcher.call(PlayerUseItemEvent(harness.player, PlayerHand.MAIN, harness.player.itemInMainHand, 0L))
        harness.tick(20)

        harness.type("battle reset")
        harness.ring()
        harness.tick(3)

        val wayfarer = harness.contentCatalog.resolve(ID).definition.unitTypes.first { it.id == "wayfarer" }
        val (skill, reset) = cooldowns.collect()
        assertTrue(listOf(skill, reset).all { it.cooldownGroup() == "minecraft:iron_sword" })
        assertTrue(skill.cooldownTicks() in wayfarer.abilities[1].cooldownTicks.let { it - 1..it })
        assertEquals(0, reset.cooldownTicks())
    }

    @Test
    fun `each player reads their own gifts over the altars`(env: Env) {
        val harness = ServerHarness(env)
        harness.load(ID)
        val siegeRoster = SiegeRoster().apply { admit(harness.player) }
        val stage = staged(harness, siegeRoster)
        val before = harness.texts().size
        val other = env.createConnection().connect(harness.server.instance, Pos(40.0, 65.0, 20.0))

        val heroPlayer = siegeRoster.heroPlayers.getValue(harness.player)
        heroPlayer.hero = HeroView(
            1,
            unitId = 1,
            respawnTicks = 0,
            cooldowns = emptyList(),
            offer = Gift.entries.take(2),
        )
        stage.ticked(output(), emptyMap())

        val gifts = harness.texts().filter { !it.isAutoViewable }
        assertEquals(before + 2, harness.texts().size)
        assertTrue(gifts.all { harness.player in it.viewers && other !in it.viewers })

        heroPlayer.hero = heroPlayer.hero?.copy(offer = emptyList())
        stage.ticked(output(), emptyMap())
        assertEquals(before, harness.texts().size)
    }

    @Test
    fun `the next door opens on a closed chamber once the room is held, until the next session`(env: Env) {
        val harness = ServerHarness(env)
        harness.load(ID)
        val stage = staged(harness, SiegeRoster())
        val instance = harness.server.instance
        val way = (0 downTo -4).map { z -> Vec(40.0, 65.0, z.toDouble()) }
        assertEquals(Block.DEEPSLATE_BRICKS, instance.getBlock(way.first()))

        stage.ticked(output(MatchEnded(Team.BLUE, EndReason.ELIMINATION)), emptyMap())

        assertTrue(way.all { instance.getBlock(it) == Block.AIR })
        val back = Vec(40.0, 65.0, -5.0)
        val shell = way.flatMap { listOf(it.withY(64.0), it.withX(38.0), it.withX(42.0)) } + back
        assertTrue(shell.all { instance.getBlock(it) == Block.DEEPSLATE_BRICKS })

        stage.sessionStarted(harness.plan())
        assertEquals(Block.DEEPSLATE_BRICKS, instance.getBlock(way.first()))
        assertEquals(Block.AIR, instance.getBlock(Vec(40.0, 64.0, -2.0)))
    }

    @Test
    fun `a ruin that opens a wall leaves none of its blocks`(env: Env) {
        val harness = ServerHarness(env)
        harness.load(ID)
        val instance = harness.server.instance
        val arena = harness.plan().resolvedScenario.definition.arena
        val gap = CellRect(minX = 22, maxX = 23, minZ = 25, maxZ = 25)
        val opened = arena.with(listOf(TerrainZone(Terrain.GROUND, gap)))
        assertEquals(Block.DEEPSLATE_BRICKS, instance.getBlock(22, 68, 25))

        ArenaGenerator.replace(instance, from = arena, to = opened)

        assertTrue((65..68).all { instance.getBlock(22, it, 25) == Block.AIR })
        assertEquals(Block.DEEPSLATE_BRICKS, instance.getBlock(22, 68, 26))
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
    }

    /** A stage of its own, on the arena of the harness, fed by hand. */
    private fun staged(harness: ServerHarness, siegeRoster: SiegeRoster): DwellingStage =
        DwellingStage(harness.server.instance, siegeRoster).also { it.sessionStarted(harness.plan()) }

    private fun ServerHarness.plan() = SessionPlan(contentCatalog.resolve(ID), seed = 1L)

    private fun ServerHarness.texts() = server.instance.entities.filter { it.entityType == EntityType.TEXT_DISPLAY }

    private fun output(vararg events: BattleEvent): TickOutput = TickOutput(
        tick = 1,
        phase = MatchPhase.BATTLE,
        units = emptyList(),
        projectiles = emptyList(),
        events = events.toList(),
        stateHash = 0L,
        debug = null,
        siege = SiegeView(
            wave = 1,
            waveCount = 2,
            enemies = 0,
            restTicks = null,
            order = null,
            heroes = emptyList(),
            dwelling = DwellingView(
                lightId = null,
                isLightSet = false,
                isLightFollowed = true,
                shards = 0,
                shardsLeft = listOf(PlaceDef(x = 59.5, z = 4.5)),
                raisedRuins = emptyList(),
            ),
        ),
    )

    /** Without its lurkers, who would stop who does not fight. */
    private fun started(env: Env): ServerHarness {
        val harness = ServerHarness(env)
        harness.load(ID)
        val plan = harness.plan()
        harness.server.matchRunner.replaceSession(plan.copy(resolvedScenario = plan.resolvedScenario.atPeace()))
        harness.tick(2)
        harness.ring()
        harness.tick(3)
        return harness
    }

    private fun ResolvedScenario.atPeace(): ResolvedScenario {
        val scenario = definition.scenario
        val siege = checkNotNull(scenario.siege)
        val dwelling = checkNotNull(siege.dwelling).copy(lurkers = emptyList())
        return copy(definition = definition.copy(scenario = scenario.copy(siege = siege.copy(dwelling = dwelling))))
    }

    private fun ServerHarness.ring() {
        player.setHeldItemSlot(HeroOutfit.BELL_SLOT.toByte())
        EventDispatcher.call(PlayerUseItemEvent(player, PlayerHand.MAIN, player.itemInMainHand, 0L))
    }

    private fun ServerHarness.load(scenarioId: String) {
        type("scenario load $scenarioId")
        tickUntil { chatLines().any { it.startsWith("SCENARIO $scenarioId ") } }
        tick(2)
    }

    /** By the gap in the fallen wall, as slowly as the fire: nobody is there to stop it (see [started]). */
    private fun ServerHarness.escortTheLight() {
        for ((x, z) in listOf(44.0 to 37.0, 44.0 to 30.0, 42.0 to 23.0)) {
            walk(x, z, speed = 0.1)
        }
        tickUntil { player.position.distance(HEARTH) < 6.0 && lightsAround(HEARTH).size > 6 }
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
        val GIFTS = listOf(Gift.JUSTICE, Gift.PATIENCE)
    }
}
