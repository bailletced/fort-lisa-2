package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.Afflicted
import fortlisa.battle.domain.api.Affliction
import fortlisa.battle.domain.api.Gift
import fortlisa.battle.domain.api.HandAction
import fortlisa.battle.domain.api.KnockedBack
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.core.Hero
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.core.WorldFactory
import fortlisa.battle.domain.core.deploy
import fortlisa.battle.domain.def.WaveDef
import fortlisa.battle.domain.fixtures.TestDefinitions
import fortlisa.battle.domain.movement.MovementSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** engine.md §12: gifts are offered between two waves, and change every blow of who receives them. */
class GiftTest {
    private val garrison = TestDefinitions.quietDwelling.copy(garrison = listOf(entry("troll", 46.0, 14.0)))
    private val twoWaves = List(2) { WaveDef(restTicks = 10, army = listOf(entry("footman", 18.0, 14.0))) }

    @Test
    fun `the light in the hearth offers two gifts, and the wave waits until each hero has chosen`() {
        val match = duoEscort(TestDefinitions.dwelling(twoWaves, garrison))

        val set = match.setTheLight()
        val offer = set.heroView().offer
        assertEquals(2, offer.distinct().size)
        assertEquals(10, match.play(50).last().siege?.restTicks)

        match.walk(56.0, 12.0) // the second altar
        val chosen = match.useHands()
        assertEquals(offer[1].name.lowercase(), chosen.interactions().single().subject)
        assertEquals(listOf(offer[1]), chosen.heroView().gifts)
        assertEquals(emptyList(), chosen.heroView().offer)
        assertEquals(10, match.play(10).last().siege?.restTicks) // hero 8 has not chosen

        assertEquals(HandAction.CHOOSE_GIFT, match.walk(56.0, 4.0, playerId = 8).atHand(8)?.action)
        assertEquals(9, match.useHands(playerId = 8).siege?.restTicks)
    }

    @Test
    fun `a wave beaten offers the two gifts left, and then there is no choice left`() {
        val threeWaves = twoWaves + twoWaves.first()
        val match = soloEscort(TestDefinitions.dwelling(threeWaves, garrison))
        match.setTheLight()
        match.walk(56.0, 12.0)
        val first = match.useHands().heroView().gifts

        val beaten = match.playUntil { it.heroView().offer.isNotEmpty() }
        assertEquals(Gift.entries.toSet() - first.toSet(), beaten.heroView().offer.toSet())
        match.useHands()
        while (match.phase != MatchPhase.ENDED) assertEquals(emptyList(), match.step().heroView().offer)

        assertEquals(Team.BLUE, match.result?.winner)
    }

    @Test
    fun `a wave beaten mends a quarter of the light`() {
        val world = world().apply {
            checkNotNull(siege?.dwelling).isLightSet = true
            checkNotNull(siege).wavesSent = 1
            units.removeAll { it.team == Team.RED }
        }
        val light = assertNotNull(world.light()).apply { hp = 500.0 }

        SiegeSystem().run(world)

        assertEquals(750.0, light.hp)
    }

    private val trolls = TestDefinitions.quietDwelling.copy(lurkers = List(2) { entry("troll", 12.0 + 4 * it) })

    /** Hero 7 has [gifts], at (30, 20), and strikes the red trolls with its blow of 40, or is struck. */
    private fun world(vararg gifts: Gift): World = WorldFactory
        .create(TestDefinitions.dwelling(twoWaves, trolls), seed = 1, debug = false)
        .apply {
            phase = MatchPhase.BATTLE
            val hero = Hero(7).also { it.gifts += gifts }
            assertNotNull(siege).heroes += hero
            deploy(entry("wayfarer", 30.0), Team.BLUE, hero)
        }

    private val World.hero: UnitState get() = units.first { it.hero != null }

    private fun World.strike(target: UnitState) = Damage.deal(this, hero.id, hero.def.abilities[0], target)

    @Test
    fun `a hero is offered the gifts that they do not have`() {
        for (received in Gift.entries) {
            val world = world(received)
            val hero = assertNotNull(world.siege).heroes.single()

            world.offerGifts(hero)

            assertEquals(Gift.entries.toSet() - received, hero.offer.toSet())
        }
    }

    @Test
    fun `without a gift, a blow leaves nothing`() {
        val world = world()

        world.strike(world.units[0])

        assertEquals(0 to 0, world.units[0].run { markedTicks to slowedTicks })
        assertTrue(world.events.none { it is Afflicted })
    }

    @Test
    fun `courage suffers less`() {
        val world = world(Gift.COURAGE)
        val smash = world.units[0].def.abilities[0]

        Damage.deal(world, world.units[0].id, smash, world.hero)

        assertEquals(400.0 - 0.5 * Damage.amount(smash, world.hero.def), world.hero.hp, absoluteTolerance = 1e-9)
    }

    @Test
    fun `courage strikes harder, by the hand of the hero as by that of a soldier`() {
        val world = world(Gift.COURAGE)
        world.deploy(entry("footman", 40.0), Team.BLUE)
        for (attacker in listOf(world.hero, world.units.last())) {
            val troll = world.units[0]
            val before = troll.hp

            Damage.deal(world, attacker.id, attacker.def.abilities[0], troll)

            val blow = Damage.amount(attacker.def.abilities[0], troll.def)
            assertEquals(1.5 * blow, before - troll.hp, absoluteTolerance = 1e-9, attacker.def.id)
        }
    }

    @Test
    fun `courage throws twice as far`() {
        val world = world(Gift.COURAGE)
        val abilities = AbilitySystem()
        val troll = world.units[1].apply { x = 28.0 }
        world.hero.fights(troll.id)
        world.hero.state = UnitStateKind.WINDUP
        world.hero.stateTicks = 4

        abilities.run(world)

        // 2 blocks in 6 ticks without it.
        val thrown = world.events.filterIsInstance<KnockedBack>().single()
        assertEquals(4.0 to 6, thrown.distance to thrown.ticks)
        assertEquals(4.0 / 6, troll.knockback?.perTick)
    }

    @Test
    fun `justice marks who it strikes, who then suffers more from everyone`() {
        val world = world(Gift.JUSTICE)
        val troll = world.units[0]
        world.strike(troll)
        val hpMarked = troll.hp

        world.deploy(entry("footman", 40.0), Team.BLUE)
        val guard = world.units.last()
        Damage.deal(world, guard.id, guard.def.abilities[0], troll)

        val blow = Damage.amount(world.hero.def.abilities[0], troll.def)
        val guardBlow = Damage.amount(guard.def.abilities[0], troll.def)
        assertEquals(troll.def.hp - blow, hpMarked)
        assertEquals(1.5 * guardBlow, hpMarked - troll.hp, absoluteTolerance = 1e-9)
        assertTrue(world.events.contains(Afflicted(troll.id, world.hero.id, Affliction.MARKED, 120)))
    }

    @Test
    fun `a mark wears off`() {
        val world = world(Gift.JUSTICE)
        val troll = world.units[0]
        world.strike(troll)
        val decisions = DecisionSystem()

        repeat(119) { decisions.run(world) }
        assertEquals(1.5, world.sufferingFactor(troll))

        decisions.run(world)
        assertEquals(1.0, world.sufferingFactor(troll))
    }

    @Test
    fun `its enemies prefer a marked unit, though it is further`() {
        val world = world()
        val (near, far) = world.units.filter { it.team == Team.RED }.sortedByDescending { it.x }
        val choice = TargetChoice()
        fun chosen() = choice.choose(world, world.hero, keepsTarget = false, approaches = false)
        assertEquals(near.id, chosen()?.id)

        far.markedTicks = 1

        assertEquals(far.id, chosen()?.id) // 4 blocks further, 8 blocks preferred
    }

    @Test
    fun `patience slows who it strikes for a while`() {
        val world = world(Gift.PATIENCE)
        val troll = world.units[0]

        world.strike(troll)

        assertEquals(80, troll.slowedTicks)
        assertEquals(0.4 * troll.def.speed, troll.speed)
        val decisions = DecisionSystem()
        repeat(79) { decisions.run(world) }
        assertEquals(0.4 * troll.def.speed, troll.speed)
        decisions.run(world)
        assertEquals(troll.def.speed, troll.speed)
        assertTrue(world.events.contains(Afflicted(troll.id, world.hero.id, Affliction.SLOWED, 80)))
    }

    @Test
    fun `a slowed unit walks slowly`() {
        val world = world()
        val troll = world.units[0].apply { slowedTicks = 5 }
        val startX = troll.x
        troll.intent.approach(40.0, troll.z, radius = 0.0, stop = 0.0)

        MovementSystem().run(world)

        // 0.4 × 2.2 / 20
        assertEquals(0.4 * troll.def.speed / 20, troll.x - startX, absoluteTolerance = 1e-9)
    }

    @Test
    fun `patience mends the light once it is set, up to its brightness`() {
        val world = world(Gift.PATIENCE)
        val dwelling = assertNotNull(world.siege?.dwelling)
        val light = assertNotNull(world.light()).apply { hp = 999.2 }

        world.keepLight(dwelling)
        assertEquals(999.2, light.hp)

        dwelling.isLightSet = true
        world.keepLight(dwelling)
        assertEquals(999.7, light.hp, absoluteTolerance = 1e-9)
        repeat(5) { world.keepLight(dwelling) }
        assertEquals(1000.0, light.hp)
    }

    @Test
    fun `justice leaps from who is struck to who stands near, and no further`() {
        val world = world(Gift.JUSTICE)
        val (struck, near) = world.units.filter { it.team == Team.RED }
        near.x = struck.x + 6.4 // two trolls of radius 1.2: 4 blocks edge to edge
        val before = near.hp
        world.deploy(entry("footman", struck.x + 3.0), Team.BLUE)
        val ally = world.units.last()

        world.strike(struck)

        val blow = Damage.amount(world.hero.def.abilities[0], near.def)
        assertEquals(0.4 * blow, before - near.hp, absoluteTolerance = 1e-9)
        assertEquals(ally.def.hp, ally.hp)
        near.x += 0.1
        world.strike(struck)
        val arcs = world.events.filterIsInstance<Afflicted>().filter { it.affliction == Affliction.SHOCKED }
        assertEquals(listOf(near.id to struck.id), arcs.map { it.unitId to it.sourceId })
    }

    @Test
    fun `the lightning carries a share of the blow that courage made harder, and a mark adds to it`() {
        val world = world(Gift.JUSTICE, Gift.COURAGE)
        val (struck, near) = world.units.filter { it.team == Team.RED }
        near.x = struck.x + 5.0
        near.markedTicks = 1 // it suffers half as much again
        val before = near.hp

        world.strike(struck)

        val blow = Damage.amount(world.hero.def.abilities[0], near.def)
        assertEquals(0.4 * 1.5 * 1.5 * blow, before - near.hp, absoluteTolerance = 1e-9)
    }

    @Test
    fun `the army strikes with the gifts of the heroes, the light does not`() {
        val world = world(Gift.COURAGE)
        world.deploy(entry("footman", 40.0), Team.BLUE)

        assertTrue(world.hasGift(world.units.last(), Gift.COURAGE))
        assertTrue(!world.hasGift(assertNotNull(world.light()), Gift.COURAGE))
        assertTrue(!world.hasGift(world.units[0], Gift.COURAGE))
    }
}
