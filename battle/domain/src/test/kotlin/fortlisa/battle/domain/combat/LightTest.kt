package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.ArmyOrder
import fortlisa.battle.domain.api.AttackStarted
import fortlisa.battle.domain.api.Damaged
import fortlisa.battle.domain.api.EndReason
import fortlisa.battle.domain.api.HandAction
import fortlisa.battle.domain.api.HeroStrike
import fortlisa.battle.domain.api.Interacted
import fortlisa.battle.domain.api.JoinSiege
import fortlisa.battle.domain.api.LeaveSiege
import fortlisa.battle.domain.api.Match
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.MoveHero
import fortlisa.battle.domain.api.OrderArmy
import fortlisa.battle.domain.api.ProjectileExpired
import fortlisa.battle.domain.api.ProjectileLaunched
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.api.UnitSpawned
import fortlisa.battle.domain.def.CellRect
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.def.PlaceDef
import fortlisa.battle.domain.def.Terrain
import fortlisa.battle.domain.def.TerrainZone
import fortlisa.battle.domain.def.WaveDef
import fortlisa.battle.domain.fixtures.TestDefinitions
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** engine.md §12: the light is carried, fades on the ground, and starts the waves once it is set. */
class LightTest {
    private val waves = listOf(WaveDef(restTicks = 30, army = listOf(entry("footman", 10.0))))

    private fun Match.takeTheLight(playerId: Int = 7): TickOutput {
        walk(53.0, 20.0, playerId)
        return useHands(playerId)
    }

    @Test
    fun `the light waits untouched, then follows who takes it`() {
        val match = duoEscort(TestDefinitions.dwelling(waves))
        assertEquals(1000.0, match.play(50).last().light.hp)

        val taken = match.takeTheLight()
        val walked = match.walk(40.0, 25.0)

        val hero = assertNotNull(taken.hero())
        assertEquals(listOf(Interacted(hero.id, HandAction.TAKE_LIGHT, subject = null)), taken.interactions())
        assertEquals(hero.id, taken.escort.bearerId)
        // It moves at the end of phase 1, before its bearer: one step of 0.4 block behind.
        assertEquals(0.0, hypot(walked.light.x - 40.0, walked.light.z - 25.0), absoluteTolerance = 0.41)
        assertEquals(1000.0, walked.light.hp)
    }

    @Test
    fun `nothing touches a light that is carried, and its enemies strike the bearer`() {
        val dwelling = TestDefinitions.quietDwelling.copy(lurkers = listOf(entry("footman", 30.0, 25.0)))
        val match = duoEscort(TestDefinitions.dwelling(waves, dwelling))
        match.takeTheLight()

        val struck = match.playUntil { out -> out.hero()?.let { it.hp < it.maxHp } ?: false }

        assertEquals(1000.0, struck.light.hp)
        assertTrue(struck.type("footman").none { it.targetId == struck.light.id })
    }

    @Test
    fun `dropped, the light fades and can be struck until it goes out, which loses the siege`() {
        val match = duoEscort(TestDefinitions.dwelling(waves))
        match.takeTheLight()

        val dropped = match.useHands()
        val later = match.play(10).last()

        assertEquals(listOf(HandAction.DROP_LIGHT), dropped.interactions().map { it.action })
        assertNull(dropped.escort.bearerId)
        assertEquals(1000.0 - 11 * 0.4, later.light.hp, absoluteTolerance = 1e-9) // from the very tick it is dropped
        while (match.phase != MatchPhase.ENDED) match.step()
        val result = assertNotNull(match.result)
        assertEquals(Team.RED to EndReason.OBJECTIVE, result.winner to result.reason)
        // 1000 / 0.4 = 2500 ticks on the ground, give or take the rounding of so many subtractions.
        assertEquals(2500.0, result.endTick - dropped.tick + 1.0, absoluteTolerance = 1.0)
    }

    @Test
    fun `an enemy strikes a light left on the ground, and one that is set`() {
        val brute = TestDefinitions.quietDwelling.copy(lurkers = listOf(entry("footman", 45.0, 20.0)))
        for (z in listOf(20.0, 8.0)) { // on the way, then in the hearth
            val match = duoEscort(TestDefinitions.dwelling(waves, brute))
            match.takeTheLight()
            match.walk(50.0, z)
            match.useHands()
            match.walk(60.0, 35.0)
            match.walk(60.0, 35.0, playerId = 8)

            match.playUntil { out -> out.events.any { it is Damaged && it.targetId == out.light.id } }
        }
    }

    @Test
    fun `carried up a wall, the light is left there, out of reach from below`() {
        val match = duoEscort(withStair())
        val groundY = match.takeTheLight().light.y
        match.walk(50.5, 34.5)
        match.walk(50.5, 35.5, elevation = 4.0)
        assertEquals(groundY + 4.0, match.step().light.y)

        val left = match.useHands()

        assertEquals(groundY + 4.0, left.light.y)
        assertNull(match.walk(52.5, 34.0, playerId = 8).atHand(8))
    }

    @Test
    fun `let go halfway up a ladder, the light is at its foot`() {
        val match = duoEscort(withStair())
        val groundY = match.takeTheLight().light.y
        match.walk(50.5, 34.5)
        match.submit(MoveHero(7, 50.5, 34.5, elevation = 2.0, yaw = 0.0))
        val halfway = match.play(40).last()
        assertEquals(groundY + 2.0, halfway.light.y, absoluteTolerance = 1e-9)

        assertEquals(groundY, match.useHands().light.y)
    }

    /** A wall 4 blocks high, with a ladder on its north side that the hero climbs. */
    private fun withStair(): MatchDefinition = TestDefinitions.dwelling(waves).let { base ->
        val climbs = base.unitTypes.map { def ->
            if (def.id == "wayfarer") def.copy(traversal = mapOf(Terrain.LADDER to 1.0)) else def
        }
        val terrain = listOf(
            TerrainZone(Terrain.WALL, CellRect(49, 51, 35, 37), height = 4),
            TerrainZone(Terrain.LADDER, CellRect(50, 50, 34, 34)),
        )
        base.copy(unitTypes = climbs, arena = base.arena.copy(terrain = terrain))
    }

    @Test
    fun `alone, a player who climbs a wall leaves the companion at its foot`() {
        val match = soloEscort(withStair())
        match.playUntil { it.escort.bearerId != null }
        match.walk(50.5, 34.5)
        match.play(40)
        match.walk(50.5, 36.5, elevation = 4.0)
        val before = match.step().type("acolyte").single()

        val after = match.play(40).last().type("acolyte").single()

        assertEquals(before.x to before.z, after.x to after.z)
    }

    @Test
    fun `an arrow shot at the light is lost once a hero takes it`() {
        val archer = TestDefinitions.quietDwelling.copy(lurkers = listOf(entry("archer", 55.0, 11.0)))
        val match = duoEscort(TestDefinitions.dwelling(waves, archer))
        match.submit(MoveHero(7, 55.0, 22.0, elevation = 0.0, yaw = 0.0))
        match.walk(60.0, 35.0, playerId = 8)
        val shot = match.playUntil { out -> out.events.any { it is ProjectileLaunched && it.targetId == out.light.id } }

        val taken = listOf(match.useHands()) + match.play(3)

        assertEquals(1, taken.flatMap { it.events }.filterIsInstance<ProjectileExpired>().size)
        assertEquals(shot.light.hp, taken.last().light.hp)
    }

    @Test
    fun `a bearer who leaves lets the light down where they were`() {
        val definition = TestDefinitions.dwelling(waves)
        val match = duoEscort(definition)
        match.takeTheLight()
        match.walk(48.0, 30.0)

        match.submit(LeaveSiege(7))
        val left = match.play(3).last()

        assertNull(left.escort.bearerId)
        assertEquals(0.0, hypot(left.light.x - 48.0, left.light.z - 30.0), absoluteTolerance = 0.41)
        assertTrue(left.light.hp < 1000.0)
        assertEquals(HandAction.TAKE_LIGHT, match.walk(48.0, 30.0, playerId = 8).atHand(8)?.action)
    }

    @Test
    fun `a bearer who falls lets the light down there, and comes back without it`() {
        for (respawnTicks in listOf(40, 0)) {
            val brute = TestDefinitions.quietDwelling.copy(lurkers = listOf(entry("troll", 20.0, 34.0)))
            val base = TestDefinitions.dwelling(waves, brute)
            val siege = assertNotNull(base.scenario.siege)
            val hero = siege.hero.copy(respawnTicks = respawnTicks)
            val match = duoEscort(base.copy(scenario = base.scenario.copy(siege = siege.copy(hero = hero))))
            match.takeTheLight()
            match.walk(30.0, 34.0)

            val fallen = match.playUntil { it.escort.bearerId == null }
            val back = match.playUntil { it.hero() != null }

            for (output in listOf(fallen, back)) {
                assertEquals(0.0, hypot(output.light.x - 30.0, output.light.z - 34.0), absoluteTolerance = 1.0)
            }
            assertNull(back.escort.bearerId)
        }
    }

    @Test
    fun `a bearer strikes no blow, but may spend the light for a shockwave`() {
        val match = duoEscort(TestDefinitions.dwelling(waves))
        match.takeTheLight()

        match.submit(HeroStrike(7, ability = 0))
        val afterBlow = match.play(20)
        match.submit(HeroStrike(7, ability = 1))
        val afterShockwave = match.play(20)

        assertTrue(afterBlow.flatMap { it.events }.none { it is AttackStarted })
        val strikes = afterShockwave.flatMap { it.events }.filterIsInstance<AttackStarted>()
        assertEquals(listOf("quake"), strikes.map { it.abilityId })
        assertEquals(1000.0 - 30.0, afterShockwave.last().light.hp)
    }

    @Test
    fun `a blow asked with the light in hand is forgotten, even once it is put down`() {
        val match = duoEscort(TestDefinitions.dwelling(waves))
        match.takeTheLight()
        match.submit(HeroStrike(7, ability = 0))

        val outputs = listOf(match.useHands()) + match.play(5)

        assertTrue(outputs.flatMap { it.events }.none { it is AttackStarted })
    }

    @Test
    fun `a light too weak is not spent`() {
        val weak = TestDefinitions.banner.copy(hp = 30.0)
        val definition = TestDefinitions.dwelling(waves)
            .let { it.copy(unitTypes = it.unitTypes.map { def -> if (def.id == "banner") weak else def }) }
        val match = duoEscort(definition)
        match.takeTheLight()

        match.submit(HeroStrike(7, ability = 1))
        val outputs = match.play(5)

        assertTrue(outputs.flatMap { it.events }.none { it is AttackStarted })
        assertEquals(30.0, outputs.last().light.hp)
    }

    @Test
    fun `once set, the light wakes the garrison, gives its shards and starts the first rest`() {
        val dwelling = TestDefinitions.quietDwelling.copy(garrison = listOf(entry("pikeman", 60.0, 8.0)))
        val match = duoEscort(TestDefinitions.dwelling(waves, dwelling))
        val before = match.play(100).last()
        assertNull(before.siege?.restTicks)

        val set = match.setTheLight()

        assertEquals(listOf(50.0, 8.0), listOf(set.light.x, set.light.z))
        assertEquals(1, set.type("pikeman").size)
        assertEquals(2, set.escort.shards)
        assertEquals(29, set.siege?.restTicks)
        val wave = match.playUntil { it.type("footman").isNotEmpty() }
        assertEquals(set.tick + 30, wave.tick)
        assertTrue(wave.events.any { it is UnitSpawned })
        assertEquals(1000.0, wave.light.hp) // no longer fades
        assertEquals(null, match.walk(50.0, 8.0).atHand()) // it stays there
    }

    @Test
    fun `lurkers there from the start neither hold back the waves nor the victory`() {
        val idle = TestDefinitions.hermit
        val definition = TestDefinitions.dwelling(
            waves = listOf(WaveDef(restTicks = 0, army = listOf(entry("footman", 10.0)))),
            dwelling = TestDefinitions.quietDwelling
                .copy(garrison = listOf(entry("troll", 46.0, 14.0)), lurkers = listOf(entry("hermit", 60.0, 35.0))),
            units = listOf(idle),
        )
        val match = duoEscort(definition)
        assertEquals(0, match.step().siege?.enemies)
        assertEquals(1, match.setTheLight().siege?.enemies) // the first wave, without rest

        while (match.phase != MatchPhase.ENDED) match.step()

        assertEquals(Team.BLUE, match.result?.winner)
    }

    @Test
    fun `alone, a companion takes the light to its player, and sets it when they lead it to the hearth`() {
        val match = soloEscort(TestDefinitions.dwelling(waves))
        match.walk(45.0, 30.0)

        val taken = match.playUntil { it.escort.bearerId != null }
        val leaving = match.play(3).last().type("acolyte").single()
        assertTrue(leaving.yaw in 2.0..2.9, "$leaving") // it looks where it goes: from about (56, 22) to (45, 30)
        val near = match.play(77).last()
        val acolyte = near.type("acolyte").single()

        assertEquals(taken.type("acolyte").single().id, taken.escort.bearerId)
        assertTrue(hypot(acolyte.x - 45.0, acolyte.z - 30.0) <= 2.0, "$acolyte")
        assertFalse(near.escort.isLightSet)
        match.walk(45.0, 10.0)
        match.playUntil { it.escort.isLightSet }
    }

    @Test
    fun `the player may take the light from the companion, and give it back`() {
        val match = soloEscort(TestDefinitions.dwelling(waves))
        match.playUntil { it.escort.bearerId != null }
        val beside = match.playUntil { it.atHand()?.action == HandAction.TAKE_LIGHT }
        val companionId = beside.escort.bearerId

        val taken = match.useHands()
        assertEquals(taken.escort.bearerId, match.play(5).last().escort.bearerId)
        match.useHands()
        val given = match.play(2).last()

        assertEquals(taken.hero()?.id, taken.escort.bearerId)
        assertEquals(companionId, given.escort.bearerId)
    }

    @Test
    fun `the companion leaves the shards to its player`() {
        val near = TestDefinitions.quietDwelling.copy(hiddenShards = listOf(PlaceDef(55.0, 21.0), PlaceDef(50.0, 9.0)))
        val match = siegeMatch(TestDefinitions.dwelling(waves, near))

        val set = match.playUntil { it.escort.isLightSet }

        assertEquals(2, set.escort.shardsLeft.size)
        assertEquals(2, match.play(20).last().escort.shardsLeft.size)
    }

    @Test
    fun `told to stand, the companion waits for its player there`() {
        val match = soloEscort(TestDefinitions.dwelling(waves))
        match.playUntil { it.escort.bearerId != null }
        match.submit(OrderArmy(7, ArmyOrder.STAND))
        match.walk(45.0, 36.0)

        val acolyte = match.play(100).last().type("acolyte").single()

        assertEquals(0.0, hypot(acolyte.x - 50.0, acolyte.z - 20.0), absoluteTolerance = 0.01)
    }

    @Test
    fun `without a player, the companion brings the light to the hearth by itself`() {
        val match = siegeMatch(TestDefinitions.dwelling(waves))

        val set = match.playUntil { it.escort.isLightSet }

        assertEquals(listOf(50.0, 8.0), listOf(set.light.x, set.light.z))
    }

    @Test
    fun `a second player sends the companion away, and its light stays on the ground`() {
        val match = soloEscort(TestDefinitions.dwelling(waves))
        match.playUntil { it.escort.bearerId != null }

        match.submit(JoinSiege(8))
        val joined = match.play(2).last()

        assertEquals(listOf(7, 8), joined.siege?.heroes?.map { it.playerId })
        assertNull(joined.escort.bearerId)
        assertTrue(joined.type("acolyte").all { it.hp <= 0.0 })

        match.submit(LeaveSiege(8))
        match.playUntil { out -> out.type("acolyte").any { it.hp > 0.0 } }
    }

    @Test
    fun `once the light is set, the companion stays there`() {
        val match = soloEscort(TestDefinitions.dwelling(waves.map { it.copy(restTicks = 1000) }))
        match.walk(50.0, 12.0)
        val set = match.playUntil { it.escort.isLightSet }.type("acolyte").single()

        match.walk(30.0, 30.0)
        val later = match.play(20).last().type("acolyte").single()

        assertEquals(0.0, hypot(later.x - set.x, later.z - set.z), absoluteTolerance = 0.5) // where its last step ends
    }
}
