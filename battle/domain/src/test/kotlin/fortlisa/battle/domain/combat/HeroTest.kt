package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.ArmyOrder
import fortlisa.battle.domain.api.AttackStarted
import fortlisa.battle.domain.api.BehaviorKind
import fortlisa.battle.domain.api.Damaged
import fortlisa.battle.domain.api.Frightened
import fortlisa.battle.domain.api.HeroStrike
import fortlisa.battle.domain.api.JoinSiege
import fortlisa.battle.domain.api.LeaveSiege
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.MoveHero
import fortlisa.battle.domain.api.OrderArmy
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.def.ArmyEntry
import fortlisa.battle.domain.def.BehaviorDef
import fortlisa.battle.domain.def.CellRect
import fortlisa.battle.domain.def.HeroDef
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.def.PlaceDef
import fortlisa.battle.domain.def.Terrain
import fortlisa.battle.domain.def.UnitDef
import fortlisa.battle.domain.def.WaveDef
import fortlisa.battle.domain.fixtures.TestDefinitions
import fortlisa.battle.domain.fixtures.asciiArena
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** engine.md §11: the player says where they stand and what they strike, the engine decides the rest. */
class HeroTest {
    private val join = JoinSiege(7)

    /** A wave far in the future: the siege goes on without an enemy. */
    private val calm = listOf(WaveDef(restTicks = 5000, army = listOf(entry("footman", 10.0))))

    private fun attackers(vararg army: ArmyEntry) = listOf(WaveDef(restTicks = 0, army = army.toList()))

    private fun moveTo(x: Double, z: Double, elevation: Double = 0.0, yaw: Double = 0.0) =
        MoveHero(7, x, z, elevation, yaw)

    @Test
    fun `a player who joins gets a hero at the place of the scenario, once the battle has started`() {
        val match = siegeMatch(TestDefinitions.siege(calm), join, join) // twice: one hero

        val output = match.step()

        val hero = assertNotNull(output.hero())
        assertEquals(listOf(50.0, 20.0, PI), listOf(hero.x, hero.z, hero.yaw)) // facing the attackers
        assertEquals(1, output.type("champion").size)
        assertEquals(BehaviorKind.ADVANCE, hero.behavior)
    }

    @Test
    fun `a hero goes where its player stands at its own speed, and looks where they look`() {
        val match = siegeMatch(TestDefinitions.siege(calm), join)
        match.step()

        match.submit(moveTo(40.0, 20.0, yaw = 1.0))
        val outputs = match.play(27)

        // Tick 1 starts the way; then 8 / 20 = 0.4 block per tick: 10 blocks take 25 ticks.
        val xs = outputs.map { assertNotNull(it.hero()).x }
        assertTrue(xs.zipWithNext().all { (a, b) -> a - b <= 0.4 + 1e-9 })
        assertTrue(xs[24] > 40.0 && xs[25] == 40.0, "${xs.takeLast(4)}") // no braking near the end
        assertEquals(1.0, outputs.last().hero()?.yaw)
        assertEquals(listOf("walk", "idle"), outputs.mapNotNull { it.hero()?.animation }.distinct())
    }

    @Test
    fun `a hero does not go where it cannot be, but looks where its player does`() {
        val match = siegeMatch(TestDefinitions.siege(calm), join)
        match.play(2)

        // In the air, then out of the arena.
        val refused = listOf(
            moveTo(40.0, 20.0, elevation = 1.6, yaw = 0.1),
            moveTo(-1.0, 20.0, yaw = 0.2),
            moveTo(40.0, 40.0, yaw = 0.3),
            moveTo(64.0, 20.0, yaw = 0.4),
            moveTo(40.0, -0.1, yaw = 0.5),
        )
        for (command in refused) {
            match.submit(command)
            val hero = assertNotNull(match.step().hero())
            assertEquals(listOf(50.0, 20.0, command.yaw), listOf(hero.x, hero.z, hero.yaw), "$command")
        }
        match.submit(moveTo(40.0, 20.0, elevation = 1.5)) // a jump
        assertEquals(49.6, assertNotNull(match.step().hero()).x, 1e-9)
    }

    @Test
    fun `a hero follows its player to the edges of the arena, looking due west`() {
        for (edge in listOf(moveTo(0.0, 20.0, yaw = PI), moveTo(50.0, 0.0, yaw = -PI))) {
            val match = siegeMatch(TestDefinitions.siege(calm), join)
            match.play(2)

            match.submit(edge)
            val hero = assertNotNull(match.play(5).last().hero())

            assertEquals(2.0, hypot(hero.x - 50.0, hero.z - 20.0), 1e-9, "$edge") // 5 × 0.4
        }
    }

    @Test
    fun `a command that holds no number, or no angle, changes nothing`() {
        val match = siegeMatch(TestDefinitions.siege(calm), join)
        match.play(2)

        // What a forged packet could hold.
        val forged = listOf(
            moveTo(Double.NaN, 20.0),
            moveTo(40.0, Double.NEGATIVE_INFINITY),
            moveTo(40.0, 20.0, elevation = Double.NaN),
            moveTo(40.0, 20.0, elevation = Double.NEGATIVE_INFINITY),
            moveTo(40.0, 20.0, yaw = Double.NaN),
            moveTo(40.0, 20.0, yaw = 3.2),
        )
        for (command in forged) {
            match.submit(command)
            val hero = assertNotNull(match.step().hero())
            assertEquals(listOf(50.0, 20.0, PI), listOf(hero.x, hero.z, hero.yaw), "$command")
        }
    }

    @Test
    fun `a blow that throws the hero stops it, then it goes on`() {
        val match = siegeMatch(arenaWide(attackers(entry("troll", 45.0)), TestDefinitions.hermit), join)
        match.step()
        match.submit(moveTo(30.0, 20.0)) // the troll is in the way

        val outputs = match.play(300)

        fun TickOutput.isThrown() = hero()?.state == UnitStateKind.KNOCKED_BACK
        val fromTheBlow = outputs.dropWhile { !it.isThrown() }
        val thrown = fromTheBlow.takeWhile { it.isThrown() }.mapNotNull { it.hero()?.x }
        assertTrue(thrown.size > 1 && thrown.zipWithNext().all { (a, b) -> b >= a }, "$thrown") // away from the troll
        val after = fromTheBlow.dropWhile { it.isThrown() }.take(4).mapNotNull { it.hero()?.x }
        assertTrue(after.last() < after.first(), "$after")
    }

    @Test
    fun `a hero strikes where it looks, at windupTicks, and only those in its arc`() {
        val dummies = TestDefinitions.footman.copy(id = "dummy", behaviors = listOf(BehaviorDef.Hold))
        val definition = arenaWide(attackers(entry("dummy", 48.0), entry("dummy", 52.0)), dummies)
        val match = siegeMatch(definition, join)
        match.play(2)
        match.submit(moveTo(50.0, 20.0, yaw = PI)) // towards -X

        match.submit(HeroStrike(7, ability = 0))
        val outputs = match.play(6)

        val started = outputs.first { out -> out.events.any { it is AttackStarted } }
        val heroId = assertNotNull(started.hero()).id
        assertEquals(AttackStarted(heroId, null, "sweep"), started.events.last { it is AttackStarted })
        val hits = outputs.flatMap { out -> out.events.filterIsInstance<Damaged>().map { out.tick to it.targetId } }
        val west = outputs.last().type("dummy").minBy { it.x }.id
        assertEquals(listOf(started.tick + 4 to west), hits)
    }

    @Test
    fun `a hero keeps moving while it strikes`() {
        val match = siegeMatch(TestDefinitions.siege(calm), join)
        match.play(2)

        match.submit(moveTo(40.0, 20.0))
        match.submit(HeroStrike(7, ability = 0))
        val struck = match.play(2)

        assertEquals(UnitStateKind.WINDUP, struck.first().hero()?.state)
        assertEquals(49.2, assertNotNull(struck.last().hero()).x, 1e-9)
    }

    @Test
    fun `a strike asked for just before its ability is ready waits for it, an earlier one is dropped`() {
        // sweep: cooldown 10, windup and recovery 4 each, so that the hero is free again 8 ticks after its strike.
        fun strikesWhenAskedAgainAfter(ticks: Int): Int {
            val match = siegeMatch(TestDefinitions.siege(calm), join, HeroStrike(7, 0))
            match.play(2)
            match.submit(HeroStrike(7, 0))
            val first = match.play(ticks)
            match.submit(HeroStrike(7, 0))
            return (first + match.play(20)).sumOf { out -> out.events.count { it is AttackStarted } }
        }

        // The cooldown reads 9 at the end of the tick of the strike: 7 left two ticks later, 6 after three.
        assertEquals(1, strikesWhenAskedAgainAfter(3))
        assertEquals(2, strikesWhenAskedAgainAfter(4))
    }

    @Test
    fun `the skill asked for wins over a click that follows, and an unknown ability is ignored`() {
        val match = siegeMatch(TestDefinitions.siege(calm), join)
        match.play(2)

        for (ability in listOf(1, 0, 2, -1)) match.submit(HeroStrike(7, ability))

        val attacks = match.play(3).flatMap { it.events }.filterIsInstance<AttackStarted>()
        assertEquals(listOf("quake"), attacks.map { it.abilityId })
    }

    @Test
    fun `a fallen hero comes back after respawnTicks with a new unit`() {
        val match = siegeMatch(shotAtOnce(), join)
        match.submit(moveTo(30.0, 20.0))

        val outputs = match.play(400)

        val fall = outputs.first { out -> out.type("champion").any { it.hp <= 0.0 } }
        val back = outputs.first { it.tick > fall.tick && it.hero()?.let { hero -> hero.hp > 0.0 } == true }
        assertEquals(fall.tick + 41, back.tick) // noticed at the next tick, which counts
        assertEquals(50.0, back.hero()?.x)
        assertTrue(assertNotNull(back.hero()).id > fall.type("champion").single().id)
        val between = outputs.filter { it.tick in fall.tick + 1 until back.tick }
        assertTrue(between.all { it.siege?.heroes?.single()?.unitId == null })
    }

    @Test
    fun `a strike still waiting when the hero falls is forgotten`() {
        fun outputs(strikeAt: Set<Int>): List<TickOutput> {
            val match = siegeMatch(shotAtOnce(), join)
            match.submit(moveTo(30.0, 20.0))
            return List(400) { tick ->
                if (tick in strikeAt) match.submit(HeroStrike(7, 0))
                match.step()
            }
        }
        val fall = outputs(emptySet()).first { out -> out.type("champion").any { it.hp <= 0.0 } }.tick

        // The first one starts at once; the second one waits for its cooldown, 10 ticks, until the fall.
        val struck = outputs(strikeAt = setOf(fall - 5, fall - 1))

        assertEquals(fall, struck.first { out -> out.type("champion").any { it.hp <= 0.0 } }.tick)
        val heroIds = struck.flatMap { it.type("champion") }.map { it.id }.toSet()
        val strikes = struck.flatMap { it.events }.filterIsInstance<AttackStarted>().filter { it.unitId in heroIds }
        assertEquals(1, strikes.size)
    }

    @Test
    fun `a player who leaves takes their hero away for good`() {
        val match = siegeMatch(TestDefinitions.siege(calm, respawnTicks = 0), join)
        match.play(2)

        match.submit(LeaveSiege(7))
        val outputs = match.play(60)

        assertEquals(emptyList(), outputs.first().siege?.heroes)
        assertTrue(outputs.last().type("champion").isEmpty())
    }

    @Test
    fun `a beaten wave heals the heroes`() {
        val waves = attackers(entry("footman", 18.0)) + calm
        val match = siegeMatch(TestDefinitions.siege(waves, blue = listOf(entry("troll", 46.0))), join)
        match.step()
        match.submit(moveTo(35.0, 20.0))
        val outputs = match.play(600)

        val wounded = outputs.indexOfLast { out -> out.hero()?.let { it.hp < it.maxHp } == true }
        assertTrue(wounded > 0, "the hero was never struck")
        assertTrue(outputs[wounded + 1].type("footman").none { it.hp > 0.0 })
    }

    @Test
    fun `a hero knows no fear`() {
        val shouter = TestDefinitions.rider.copy(abilities = TestDefinitions.rider.abilities.takeLast(1))
        val definition = arenaWide(attackers(entry("rider", 46.0)), shouter, blue = listOf(entry("footman", 48.0)))
        val match = siegeMatch(definition, join)

        val outputs = match.play(60)

        val scared = outputs.flatMap { it.events }.filterIsInstance<Frightened>().map { it.unitId }
        val heroId = assertNotNull(outputs.last().hero()).id
        assertTrue(scared.isNotEmpty() && heroId !in scared)
    }

    @Test
    fun `a hero walks through its allies`() {
        val beside = TestDefinitions.siege(calm, listOf(entry("hermit", 46.0)), units = listOf(TestDefinitions.hermit))
        val crowded = siegeMatch(beside, join)
        crowded.step()

        crowded.submit(moveTo(46.0, 20.0))

        val hero = assertNotNull(crowded.play(20).last().hero())
        assertEquals(46.0 to 20.0, hero.x to hero.z)
    }

    @Test
    fun `a hero follows its player up a ladder, along the wall, and does not follow them in the air`() {
        val match = siegeMatch(rampart(), join)
        match.play(2)
        assertEquals(MatchPhase.BATTLE, match.phase)

        match.submit(moveTo(8.5, 2.5, elevation = 2.0)) // half-way up
        val halfway = assertNotNull(match.play(30).last().hero())
        assertEquals(8.5, halfway.x, 0.31)
        assertEquals(65.0 + 2.0, halfway.y, 0.4 + 1e-9)

        match.submit(moveTo(6.5, 4.0, elevation = 4.0))
        val onTop = assertNotNull(match.play(30).last().hero())
        assertEquals(69.0, onTop.y)
        assertEquals(0.0, hypot(onTop.x - 6.5, onTop.z - 4.0), 1e-9)

        match.submit(moveTo(9.5, 4.0, elevation = 3.0)) // jumps down
        assertEquals(6.5, assertNotNull(match.step().hero()).x, 1e-9)
        match.submit(moveTo(9.5, 4.0, elevation = 0.0)) // landed: the hero takes the ladder
        val down = assertNotNull(match.play(60).last().hero())
        assertEquals(65.0, down.y)
        assertEquals(0.0, hypot(down.x - 9.5, down.z - 4.0), 1e-9)
    }

    @Test
    fun `after a blow, a hero is still on its way`() {
        val match = siegeMatch(TestDefinitions.siege(calm), join)
        match.play(2)
        match.submit(HeroStrike(7, ability = 0))

        val behaviors = match.play(40).map { it.hero()?.behavior }

        assertEquals(setOf<BehaviorKind?>(BehaviorKind.ADVANCE), behaviors.toSet())
    }

    @Test
    fun `a hero climbs with its player wherever they hold the ladder`() {
        val match = siegeMatch(rampart(), join)
        match.play(2)

        match.submit(moveTo(8.95, 2.1, elevation = 2.0)) // a corner of the cell, where the hero does not fit
        val halfway = assertNotNull(match.play(40).last().hero())

        assertEquals(65.0 + 2.0, halfway.y, 0.4 + 1e-9)
    }

    @Test
    fun `a hero does not wait for its ally at the foot of a ladder`() {
        val match = siegeMatch(rampart(), join, JoinSiege(8))
        match.play(2)

        // Both start from the same place: any other unit would let the first one go.
        for (playerId in listOf(7, 8)) match.submit(moveTo(6.5, 2.5, elevation = 4.0).copy(playerId = playerId))
        val outputs = match.play(30)

        fun List<TickOutput>.way(playerId: Int) = map { out -> out.hero(playerId)?.let { listOf(it.x, it.y, it.z) } }
        assertEquals(outputs.way(7), outputs.way(8))
        assertEquals(69.0, outputs.last().hero(8)?.y)
    }

    @Test
    fun `a hero stays at the top of a ladder with its player`() {
        val match = siegeMatch(rampart(), join)
        match.play(2)
        match.submit(moveTo(6.5, 2.5, elevation = 4.0))
        match.play(40)

        match.submit(moveTo(8.1, 2.5, elevation = 4.0)) // the edge of the wall, over the ladder

        assertEquals(setOf(69.0), match.play(30).mapNotNull { it.hero()?.y }.toSet())
    }

    @Test
    fun `a hero on a ladder strikes once it has left it`() {
        val match = siegeMatch(rampart(), join)
        match.play(2)
        match.submit(moveTo(8.5, 2.5, elevation = 2.0))
        match.play(30)

        match.submit(HeroStrike(7, ability = 0))
        assertTrue(match.play(20).none { out -> out.events.any { it is AttackStarted } })

        match.submit(moveTo(6.5, 2.5, elevation = 4.0))
        val strike = match.play(40).first { out -> out.events.any { it is AttackStarted } }
        assertEquals(69.0, strike.hero()?.y)
    }

    @Test
    fun `a player more than a jump below the top of a wall is not on it`() {
        val match = siegeMatch(rampart(), join)
        match.play(2)

        match.submit(moveTo(6.5, 4.0, elevation = 2.4)) // the top is at 4.0
        assertEquals(10.5, assertNotNull(match.play(60).last().hero()).x)

        match.submit(moveTo(6.5, 4.0, elevation = 2.5))
        assertEquals(6.5, assertNotNull(match.play(60).last().hero()).x, 1e-9)
    }

    @Test
    fun `an order from where a unit cannot go is ignored`() {
        val guard = TestDefinitions.footman.copy(id = "guard", behaviors = listOf(BehaviorDef.Obey, BehaviorDef.Hold))
        val siege = rampart()
        val blue = siege.scenario.armies.getValue(Team.BLUE) + entry("guard", 11.5, 2.5)
        val scenario = siege.scenario.copy(armies = siege.scenario.armies + (Team.BLUE to blue))
        val match = siegeMatch(siege.copy(unitTypes = siege.unitTypes + guard, scenario = scenario), join)
        match.play(2)
        match.submit(moveTo(6.5, 4.0, elevation = 4.0))
        match.play(60)

        match.submit(OrderArmy(7, ArmyOrder.STAND)) // on the wall, and the guard does not climb

        val behaviors = match.play(20).map { it.type("guard").single().behavior }
        assertEquals(setOf(BehaviorKind.HOLD), behaviors.toSet())
    }

    @Test
    fun `the cooldowns of a hero are published, but not while it is fallen`() {
        val match = siegeMatch(shotAtOnce(), join)
        fun TickOutput.cooldowns() = siege?.heroes?.single()?.cooldowns
        assertEquals(listOf(0, 0), match.play(2).last().cooldowns())

        match.submit(HeroStrike(7, ability = 1))
        assertEquals(listOf(0, 99), match.step().cooldowns()) // 100, less the tick of the strike

        match.submit(moveTo(30.0, 20.0))
        val fallen = match.play(400).first { it.siege?.heroes?.single()?.unitId == null }
        assertEquals(emptyList(), fallen.cooldowns())
    }

    @Test
    fun `nothing of a siege happens in a battle without one`() {
        val match = siegeMatch(TestDefinitions.duel(), join)

        assertNull(match.step().siege)
    }

    /** An archer shoots a hero of 1 hp as soon as it comes to (30, 20). */
    private fun shotAtOnce(): MatchDefinition {
        val glass = TestDefinitions.champion.copy(hp = 1.0)
        val siege = TestDefinitions.siege(attackers(entry("archer", 18.0)), respawnTicks = 40)
        return siege.copy(unitTypes = siege.unitTypes.map { if (it.id == "champion") glass else it })
    }

    /** Both armies may deploy anywhere; [unit] joins the unit types. */
    private fun arenaWide(waves: List<WaveDef>, unit: UnitDef, blue: List<ArmyEntry> = emptyList()): MatchDefinition {
        val siege = TestDefinitions.siege(waves, blue, units = listOf(unit))
        val whole = CellRect(minX = 1, maxX = 62, minZ = 1, maxZ = 38)
        return siege.copy(arena = siege.arena.copy(deployZones = siege.arena.deployZones.mapValues { whole }))
    }

    /** A wall 4 blocks high, with a ladder on its east side, where the hero and the banner are. */
    private fun rampart(): MatchDefinition {
        val arena: ArenaDef = asciiArena(
            """
            # # # # # # # # # # # # # #
            # . . . . # # # . . . . . #
            # . . . . # # # H . . . . #
            # . . . . # # # . . . . . #
            # . . . . # # # . . . . . #
            # . . . . # # # . . . . . #
            # # # # # # # # # # # # # #
            """,
        ).arena.copy(borderHeight = 4)
        val climber = TestDefinitions.champion.copy(traversal = mapOf(Terrain.LADDER to 1.0))
        val siege = TestDefinitions.siege(listOf(WaveDef(restTicks = 5000, army = listOf(entry("footman", 2.5, 2.5)))))
        val scenario = siege.scenario
        val def = checkNotNull(scenario.siege).copy(hero = HeroDef("champion", PlaceDef(10.5, 2.5), respawnTicks = 40))
        return MatchDefinition(
            arena = arena,
            unitTypes = siege.unitTypes.map { if (it.id == "champion") climber else it },
            scenario = scenario.copy(
                siege = def,
                armies = scenario.armies.mapValues { (_, army) -> army.map { it.copy(atX = 11.0, atZ = 4.5) } },
            ),
        )
    }
}
