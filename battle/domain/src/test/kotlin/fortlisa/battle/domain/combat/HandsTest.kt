package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.AtHand
import fortlisa.battle.domain.api.AttackStarted
import fortlisa.battle.domain.api.HandAction
import fortlisa.battle.domain.api.HeroStrike
import fortlisa.battle.domain.api.MoveHero
import fortlisa.battle.domain.def.BehaviorDef
import fortlisa.battle.domain.def.CellRect
import fortlisa.battle.domain.def.DwellingDef
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.def.PlaceDef
import fortlisa.battle.domain.def.RuinDef
import fortlisa.battle.domain.def.Terrain
import fortlisa.battle.domain.def.TerrainZone
import fortlisa.battle.domain.def.WaveDef
import fortlisa.battle.domain.def.WeaponDef
import fortlisa.battle.domain.fixtures.TestDefinitions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** engine.md §12: what a hero does with their hands, and the ruins they raise. */
class HandsTest {
    private val waves = listOf(WaveDef(restTicks = 0, army = listOf(entry("raider", 10.0, 30.0))))
    private val sight = listOf(TestDefinitions.raider)

    private fun wall(x: Int, z: IntRange) =
        TerrainZone(Terrain.WALL, CellRect(minX = x, maxX = x, minZ = z.first, maxZ = z.last), height = 3)

    private fun dwelling(
        ruins: List<RuinDef> = emptyList(),
        weapons: List<WeaponDef> = emptyList(),
        shards: Int = 2,
    ): DwellingDef = TestDefinitions.quietDwelling.copy(ruins = ruins, weapons = weapons, shards = shards)

    private fun escort(dwelling: DwellingDef): MatchDefinition =
        TestDefinitions.dwelling(waves, dwelling, units = sight)

    @Test
    fun `a hidden shard is found once, and only from near`() {
        val hidden = TestDefinitions.quietDwelling.copy(hiddenShards = listOf(PlaceDef(40.0, 34.0)))
        val match = duoEscort(escort(hidden))
        assertNull(match.walk(42.6, 34.0).atHand())
        assertEquals(AtHand(HandAction.TAKE_SHARD, subject = null, isReady = true), match.walk(42.4, 34.0).atHand())

        val found = match.useHands()

        assertEquals(1, found.escort.shards)
        assertEquals(emptyList(), found.escort.shardsLeft)
        assertNull(found.atHand())
    }

    @Test
    fun `a weapon replaces the basic blow of who takes it, and stays there for the others`() {
        val lunge = WeaponDef("lunge", at = PlaceDef(47.0, 30.0))
        val match = duoEscort(escort(dwelling(weapons = listOf(lunge))))
        assertEquals("lunge", match.walk(47.0, 30.0).atHand()?.subject)

        val armed = match.useHands()
        match.submit(HeroStrike(7, ability = 0))
        match.submit(HeroStrike(8, ability = 0))
        val blows = match.play(3).flatMap { it.events }.filterIsInstance<AttackStarted>()

        assertEquals(2, armed.heroView().weapon)
        assertNull(armed.atHand())
        assertEquals(listOf("lunge", "sweep"), blows.sortedBy { it.unitId }.map { it.abilityId })
        assertEquals("lunge", match.walk(47.0, 30.0, playerId = 8).atHand(8)?.subject)
    }

    @Test
    fun `a ruin costs a shard, and the wall it raises stops who had a way through`() {
        // A wall across the arena with a breach at z = 28 to 31 and a gate at z = 4 to 7.
        val breach = RuinDef("breach", at = PlaceDef(42.0, 30.0), listOf(wall(40, 28..31)), garrison = emptyList())
        val definition = escort(dwelling(listOf(breach))).let {
            it.copy(arena = it.arena.copy(terrain = listOf(wall(40, 1..3), wall(40, 8..27), wall(40, 32..38))))
        }
        fun crossing(isRaised: Boolean): Double {
            val match = duoEscort(definition)
            match.setTheLight()
            match.walk(42.0, 30.0)
            if (isRaised) {
                val raised = match.useHands()
                assertEquals(listOf("breach") to 1, raised.escort.raisedRuins to raised.escort.shards)
            }
            match.walk(60.0, 30.0)
            return match.playUntil { out -> out.type("raider").any { it.x > 40.0 } }.type("raider").first().z
        }

        assertTrue(crossing(isRaised = false) in 28.0..32.0)
        assertTrue(crossing(isRaised = true) in 4.0..8.0)
    }

    @Test
    fun `a ruin is not raised without a shard, nor over someone`() {
        val fence = RuinDef("fence", at = PlaceDef(47.0, 20.0), listOf(wall(46, 18..20)), garrison = emptyList())
        val poor = duoEscort(escort(dwelling(listOf(fence))))
        assertEquals(AtHand(HandAction.RAISE_RUIN, "fence", isReady = false), poor.walk(48.0, 20.0).atHand())
        assertEquals(emptyList(), poor.useHands().interactions())

        val match = duoEscort(escort(dwelling(listOf(fence))))
        match.setTheLight()
        assertEquals(false, match.walk(46.0, 20.0).atHand()?.isReady)
        assertEquals(emptyList(), match.useHands().escort.raisedRuins)
        // The hero has a radius of 0.4: just clear of the cell 46, then not.
        assertEquals(true, match.walk(47.4, 20.0).atHand()?.isReady)
        assertEquals(false, match.walk(47.3, 20.0).atHand()?.isReady)
        assertEquals(true, match.walk(46.5, 17.6).atHand()?.isReady)
        assertEquals(false, match.walk(46.5, 17.7).atHand()?.isReady)
        assertEquals(true, match.walk(45.6, 20.0).atHand()?.isReady)
        assertEquals(false, match.walk(45.7, 20.0).atHand()?.isReady)
        assertEquals(true, match.walk(46.5, 21.4).atHand()?.isReady)
        assertEquals(false, match.walk(46.5, 21.3).atHand()?.isReady)
    }

    @Test
    fun `a ladder is not raised over who could not climb it`() {
        val stair = RuinDef(
            id = "stair",
            at = PlaceDef(50.5, 33.5),
            terrain = listOf(TerrainZone(Terrain.LADDER, CellRect(50, 50, 34, 34))),
            garrison = emptyList(),
        )
        val tower = TerrainZone(Terrain.WALL, CellRect(49, 51, 35, 37), height = 4)
        fun isReady(traversal: Map<Terrain, Double>): Boolean? {
            val definition = escort(dwelling(listOf(stair))).let { base ->
                val units = base.unitTypes.map { if (it.id == "wayfarer") it.copy(traversal = traversal) else it }
                base.copy(unitTypes = units, arena = base.arena.copy(terrain = listOf(tower)))
            }
            val match = duoEscort(definition)
            match.setTheLight()
            return match.walk(50.5, 34.5).atHand()?.isReady
        }

        assertEquals(false, isReady(traversal = emptyMap()))
        assertEquals(true, isReady(traversal = mapOf(Terrain.LADDER to 1.0)))
    }

    @Test
    fun `a raised ladder opens the top of its wall, and a post brings its garrison`() {
        val stair = RuinDef(
            id = "stair",
            at = PlaceDef(50.0, 33.0),
            terrain = listOf(TerrainZone(Terrain.LADDER, CellRect(50, 50, 34, 34))),
            garrison = listOf(entry("archer", 60.0, 30.0)),
        )
        val lunge = WeaponDef("lunge", at = PlaceDef(50.5, 36.5))
        val definition = escort(dwelling(listOf(stair), listOf(lunge))).let { base ->
            val climbs = base.unitTypes.map { def ->
                if (def.id == "wayfarer") def.copy(traversal = mapOf(Terrain.LADDER to 1.0)) else def
            }
            val tower = TerrainZone(Terrain.WALL, CellRect(49, 51, 35, 37), height = 4)
            base.copy(unitTypes = climbs, arena = base.arena.copy(terrain = listOf(tower)))
        }
        val match = duoEscort(definition)
        match.setTheLight()
        match.walk(50.5, 34.5)
        // The weapon is 2 blocks away, but 4 blocks up.
        assertEquals(HandAction.RAISE_RUIN, match.step().atHand()?.action)

        val raised = match.useHands()
        val climbed = match.walk(50.5, 36.5, elevation = 4.0)

        assertEquals(1, raised.type("archer").size)
        assertEquals(HandAction.TAKE_WEAPON, climbed.atHand()?.action)
    }

    @Test
    fun `a player takes the light from the hands of another`() {
        val match = duoEscort(escort(dwelling()))
        match.walk(53.0, 20.0)
        match.useHands()

        val passed = match.walk(52.0, 20.0, playerId = 8).let { match.useHands(playerId = 8) }

        assertEquals(passed.hero(8)?.id, passed.escort.bearerId)
        assertEquals(HandAction.DROP_LIGHT, passed.atHand(8)?.action)
    }

    @Test
    fun `what lies there comes before the light in the hands of another`() {
        val hidden = TestDefinitions.quietDwelling.copy(hiddenShards = listOf(PlaceDef(47.0, 20.0)))
        val match = duoEscort(escort(hidden))
        match.walk(53.0, 20.0, playerId = 8)
        match.useHands(playerId = 8)
        match.walk(47.0, 20.0, playerId = 8)
        assertEquals(HandAction.TAKE_SHARD, match.walk(46.0, 20.0).atHand()?.action)

        assertEquals(HandAction.TAKE_LIGHT, match.useHands().atHand()?.action)
    }

    @Test
    fun `a ladder does not give way under who climbs it`() {
        val ruin = RuinDef(
            id = "ruin",
            at = PlaceDef(52.0, 34.0),
            terrain = listOf(TerrainZone(Terrain.GROUND, CellRect(50, 50, 34, 34))),
            garrison = emptyList(),
        )
        val base = escort(dwelling(listOf(ruin)))
        val terrain = listOf(
            TerrainZone(Terrain.WALL, CellRect(49, 51, 35, 37), height = 4),
            TerrainZone(Terrain.LADDER, CellRect(50, 50, 34, 34)),
        )
        val climbs = base.unitTypes.map {
            if (it.id == "wayfarer") it.copy(traversal = mapOf(Terrain.LADDER to 1.0)) else it
        }
        val match = duoEscort(base.copy(unitTypes = climbs, arena = base.arena.copy(terrain = terrain)))
        match.setTheLight()
        assertEquals(true, match.walk(52.5, 34.0).atHand()?.isReady)
        match.walk(50.5, 34.5, playerId = 8)
        match.submit(MoveHero(8, 50.5, 34.5, elevation = 2.0, yaw = 0.0))

        assertEquals(false, match.play(20).last().atHand()?.isReady)
    }

    @Test
    fun `a ruin takes nothing away from under who stands on a wall, nor stops who flies`() {
        val tower = TerrainZone(Terrain.WALL, CellRect(49, 51, 35, 37), height = 4)
        val ladder = TerrainZone(Terrain.LADDER, CellRect(50, 50, 34, 34))
        fun isReady(terrain: Terrain, unit: String, x: Double, z: Double): Boolean? {
            val ruin = RuinDef(
                id = "ruin",
                at = PlaceDef(53.0, 36.0),
                terrain = listOf(TerrainZone(terrain, CellRect(51, 51, 36, 36))),
                garrison = emptyList(),
            )
            val base = escort(dwelling(listOf(ruin)).copy(garrison = listOf(entry(unit, x, z))))
            val post = TestDefinitions.archer.copy(behaviors = listOf(BehaviorDef.Hold))
            val climbs = post.copy(id = "climber", traversal = mapOf(Terrain.LADDER to 1.0))
            val flyer = post.copy(id = "flyer", altitude = 6.0)
            val units = (base.unitTypes + climbs + flyer).sortedBy { it.id }
            val match = duoEscort(
                base.copy(unitTypes = units, arena = base.arena.copy(terrain = listOf(tower, ladder))),
            )
            match.setTheLight()
            return match.walk(53.5, 36.0).atHand()?.isReady
        }

        assertEquals(false, isReady(Terrain.GROUND, "climber", 51.5, 36.5))
        assertEquals(true, isReady(Terrain.GROUND, "climber", 49.5, 36.5)) // on the same wall, beside
        assertEquals(true, isReady(Terrain.WALL, "flyer", 51.5, 36.5))
        assertEquals(false, isReady(Terrain.TOWER, "flyer", 51.5, 36.5))
    }
}
