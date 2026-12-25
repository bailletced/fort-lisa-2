package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.AttackStarted
import fortlisa.battle.domain.api.BehaviorKind
import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.api.UnitView
import fortlisa.battle.domain.core.MovementIntent
import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.def.BehaviorDef
import fortlisa.battle.domain.def.EnemyCondition
import fortlisa.battle.domain.def.PerceptionDef
import fortlisa.battle.domain.def.PlaceDef
import fortlisa.battle.domain.def.Terrain
import fortlisa.battle.domain.def.UnitDef
import fortlisa.battle.domain.fixtures.TestDefinitions
import fortlisa.battle.domain.fixtures.asciiArena
import fortlisa.battle.domain.spatial.SpatialSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** engine.md §5.1 and §8, "Chemin": climbing, swimming, going round or giving up, as the YAML of the unit says. */
class TraversalTest {
    private val blind = PerceptionDef(radius = 0.5, leash = 0.5)

    /** Goes to the refuge, whoever is around. */
    private val walker = TestDefinitions.footman.copy(
        id = "walker",
        perception = blind,
        behaviors = listOf(BehaviorDef.Advance("refuge")),
    )
    private val hunter = TestDefinitions.footman.copy(id = "hunter")

    /** Peaceful: runs from an enemy at arm's length, otherwise goes to the refuge. */
    private val timid = walker.copy(
        id = "timid",
        behaviors = listOf(BehaviorDef.Avoid(EnemyCondition.ENEMY_PERCEIVED), BehaviorDef.Advance("refuge")),
    )
    private val bystander = TestDefinitions.footman.copy(
        id = "bystander",
        perception = blind,
        behaviors = listOf(BehaviorDef.Hold),
    )

    /**
     * Through the ladder, 5 blocks of ground and 1 of ladder; round the wall, about 11 blocks: the ladder is worth it
     * below a cost of about 6.
     */
    private val wall = arena(
        """
        # # # # # # # # # # #
        # . . . . # . . . . #
        # . . . . H . . . . #
        # . . . . # . . . . #
        # . . . . # . . . . #
        # . . . . # . . . . #
        # . . . . . . . . . #
        # # # # # # # # # # #
        """,
    )

    /** The same, with a pond in place of the wall and the ladder. */
    private val pond = arena(
        """
        # # # # # # # # # # #
        # . . . . ~ . . . . #
        # . . . . ~ . . . . #
        # . . . . ~ . . . . #
        # . . . . ~ . . . . #
        # . . . . ~ . . . . #
        # . . . . . . . . . #
        # # # # # # # # # # #
        """,
    )

    /** Nothing leads from one side to the other, except across the water. */
    private val river = arena(
        """
        # # # # # # # # # # #
        # . . . . ~ . . . . #
        # . . . . ~ . . . . #
        # . . . . ~ . . . . #
        # # # # # # # # # # #
        """,
    )

    /** Water everywhere but on the first two columns. */
    private val lake = arena(
        """
        # # # # # # # # # # #
        # . . ~ ~ ~ ~ ~ ~ ~ #
        # . . ~ ~ ~ ~ ~ ~ ~ #
        # . . ~ ~ ~ ~ ~ ~ ~ #
        # # # # # # # # # # #
        """,
    )

    private val thickWall = arena(
        """
        # # # # # # # # # # #
        # . . # # # # # . . #
        # . . # # # # # . . #
        # . . # # # # # . . #
        # . . # # # # # . . #
        # . . . . . . . . . #
        # # # # # # # # # # #
        """,
    )

    /** With a refuge on the right, at (8.5, 2.5). */
    private fun arena(text: String): ArenaDef =
        asciiArena(text).arena.copy(places = mapOf("refuge" to PlaceDef(8.5, 2.5)))

    private fun UnitDef.crossing(terrain: Terrain, cost: Double) = copy(traversal = mapOf(terrain to cost))

    /** The red [unit] alone on the left, a harmless blue one in a corner on the right. */
    private fun run(unit: UnitDef, arena: ArenaDef, ticks: Int = 200): List<TickOutput> {
        val match = CombatWorlds.match(
            red(unit.id, 2.5, 2.5),
            blue("bystander", 9.5, 3.5),
            unitTypes = listOf(unit, bystander),
            arena = arena,
        )
        return List(ticks) { match.step() }
    }

    private fun List<TickOutput>.unit(): List<UnitView> = map { it.units[0] }

    private fun ArenaDef.crossed(terrain: Terrain, views: List<UnitView>): Boolean =
        views.any { terrainAt(it.x.toInt(), it.z.toInt()) == terrain }

    /** Across, and at rest. */
    private fun assertArrived(views: List<UnitView>, case: String) {
        assertEquals(BehaviorKind.HOLD, views.last().behavior, case)
        assertTrue(views.last().x > 6.0, "$case: at x = ${views.last().x}")
    }

    @Test
    fun `two units that differ only by the cost of the ladder choose different ways`() {
        for ((cost, climbs) in listOf(3.0 to true, 9.0 to false)) {
            for (unit in listOf(walker, hunter, timid)) {
                val views = run(unit.crossing(Terrain.LADDER, cost), wall).unit()

                assertEquals(climbs, wall.crossed(Terrain.LADDER, views), "${unit.id}, ladder at $cost")
                assertTrue(views.last().x > 6.0, "${unit.id}, ladder at $cost")
            }
        }
    }

    @Test
    fun `two units that differ only by the cost of the water choose different ways`() {
        for ((cost, swims) in listOf(3.0 to true, 9.0 to false)) {
            for (unit in listOf(walker, hunter, timid)) {
                val views = run(unit.crossing(Terrain.WATER, cost), pond).unit()

                assertEquals(swims, pond.crossed(Terrain.WATER, views), "${unit.id}, water at $cost")
                assertTrue(views.last().x > 6.0, "${unit.id}, water at $cost")
            }
        }
    }

    @Test
    fun `a unit that can only walk goes round`() {
        for ((arena, terrain) in listOf(wall to Terrain.LADDER, pond to Terrain.WATER)) {
            val views = run(walker, arena).unit()

            assertFalse(arena.crossed(terrain, views), "$terrain")
            assertArrived(views, "$terrain")
        }
    }

    @Test
    fun `a swimmer does not climb`() {
        val views = run(walker.crossing(Terrain.WATER, 1.0), wall).unit()

        assertFalse(wall.crossed(Terrain.LADDER, views))
        assertArrived(views, "swimmer")
    }

    @Test
    fun `a costly crossing is taken when there is no other way`() {
        val views = run(walker.crossing(Terrain.WATER, 9.0), river, ticks = 300).unit()

        assertTrue(river.crossed(Terrain.WATER, views))
        assertArrived(views, "no way round")
    }

    @Test
    fun `without any way to its place a unit falls to its next behavior`() {
        val views = run(walker, river).unit()

        assertEquals(setOf(BehaviorKind.HOLD), views.map { it.behavior }.toSet())
        assertEquals(2.5, views.last().x)
    }

    @Test
    fun `a hostile unit crosses to attack, or ignores an enemy it cannot reach`() {
        for ((unit, attacks) in listOf(hunter.crossing(Terrain.WATER, 2.0) to true, hunter to false)) {
            val outputs = run(unit, river)

            val attacked = outputs.any { output -> output.events.any { it is AttackStarted && it.unitId == 1 } }
            assertEquals(attacks, attacked, "${unit.traversal}")
            assertEquals(attacks, outputs.unit().any { it.behavior == BehaviorKind.ENGAGE }, "${unit.traversal}")
        }
    }

    @Test
    fun `an enemy out of reach leaves its place to the one that can be reached`() {
        val match = CombatWorlds.match(
            red("hunter", 4.5, 2.5),
            blue("bystander", 6.5, 2.5), // the nearest, across the river
            blue("bystander", 1.5, 1.5),
            unitTypes = listOf(hunter, bystander),
            arena = river,
        )

        assertEquals(3, match.step().units[0].targetId)
    }

    @Test
    fun `an archer shoots across the river from its bank`() {
        val archer = TestDefinitions.archer.copy(preferredRange = 3.0)
        val outputs = run(archer, river)

        assertTrue(outputs.any { output -> output.events.any { it is AttackStarted && it.unitId == 1 } })
        assertFalse(river.crossed(Terrain.WATER, outputs.unit()))
    }

    @Test
    fun `a peaceful unit runs into the water only if it swims`() {
        val shy = walker.copy(
            perception = PerceptionDef(radius = 8.0, leash = 12.0),
            behaviors = listOf(BehaviorDef.Avoid(EnemyCondition.ENEMY_PERCEIVED)),
        )
        for ((unit, swims) in listOf(shy.crossing(Terrain.WATER, 2.0) to true, shy to false)) {
            val match = CombatWorlds.match(
                red(unit.id, 4.5, 2.5),
                blue("bystander", 2.5, 2.5),
                unitTypes = listOf(unit, bystander),
                arena = river,
            )

            val views = List(60) { match.step() }.unit()

            assertEquals(BehaviorKind.AVOID, views.first().behavior, "${unit.traversal}") // it needs no way to run
            assertEquals(swims, river.crossed(Terrain.WATER, views), "${unit.traversal}")
        }
    }

    @Test
    fun `units that reach a ladder together climb it one after the other`() {
        val climber = walker.crossing(Terrain.LADDER, 2.0)
        val match = CombatWorlds.match(
            red("walker", 4.4, 2.0),
            red("walker", 4.4, 2.8),
            red("walker", 3.5, 2.0),
            red("walker", 3.5, 2.8),
            blue("bystander", 9.5, 4.5),
            unitTypes = listOf(climber, bystander),
            arena = wall,
        )

        val last = List(200) { match.step() }.last()

        for (unit in last.units.take(4)) assertTrue(unit.x > 6.0, "unit ${unit.id} at (${unit.x}, ${unit.z})")
    }

    @Test
    fun `a unit too wide for the ladder goes round`() {
        // As the wall, with a way round three cells wide.
        val wideWall = arena(
            """
            # # # # # # # # # # #
            # . . . . # . . . . #
            # . . . . H . . . . #
            # . . . . # . . . . #
            # . . . . # . . . . #
            # . . . . . . . . . #
            # . . . . . . . . . #
            # . . . . . . . . . #
            # # # # # # # # # # #
            """,
        )
        val views = run(walker.crossing(Terrain.LADDER, 1.0).copy(radius = 0.6), wideWall, ticks = 300).unit()

        assertFalse(wideWall.crossed(Terrain.LADDER, views))
        assertArrived(views, "wide unit")
    }

    @Test
    fun `a terrain slows the unit by its cost`() {
        val swimmer = walker.crossing(Terrain.WATER, 4.0)
        val views = run(swimmer, river, ticks = 300).unit()

        val steps = views.zipWithNext().filter { (a, _) -> a.x > 5.1 && a.x < 5.9 }.map { (a, b) -> b.x - a.x }

        assertTrue(steps.isNotEmpty())
        // speed / 20 / 4
        for (step in steps) assertEquals(swimmer.speed / 80, step, 1e-9)
    }

    @Test
    fun `a charge needs a clear way`() {
        val rider = TestDefinitions.rider
        for ((arena, ready) in listOf(river to false, river.copy(terrain = emptyList()) to true)) {
            val world = CombatWorlds.world(
                red("rider", 2.1, 2.5),
                blue("bystander", 8.6, 2.5), // edge 5.1: far enough for a run-up
                unitTypes = listOf(rider, bystander),
                arena = arena,
            )

            val usable = AbilityChoice().usable(world, world.units[0], world.units[1], rider.abilities[1])

            assertEquals(ready, usable, "${arena.terrain.size} zones")
        }
    }

    @Test
    fun `a unit attacked across the river answers only if it can cross`() {
        val target = hunter.copy(behaviors = listOf(BehaviorDef.Engage(EnemyCondition.ATTACKED)))
        for ((unit, answers) in listOf(target.crossing(Terrain.WATER, 2.0) to true, target to false)) {
            val match = CombatWorlds.match(
                red(unit.id, 2.5, 2.5),
                blue("archer", 8.5, 2.5),
                unitTypes = listOf(TestDefinitions.archer, unit),
                arena = river,
            )

            val outputs = List(80) { match.step() }

            assertTrue(outputs.last().units[0].hp < unit.hp, "never hit")
            assertEquals(answers, outputs.unit().any { it.behavior == BehaviorKind.ENGAGE }, "${unit.traversal}")
        }
    }

    @Test
    fun `from its bank a unit uses the ability that reaches, not the one it would prefer`() {
        val outputs = run(TestDefinitions.rider, river)

        val used = outputs.flatMap { it.events }.filterIsInstance<AttackStarted>().map { it.abilityId }

        assertEquals(setOf("terror"), used.toSet())
    }

    @Test
    fun `an enemy within the range of a charge only is not worth waiting for`() {
        val rider = TestDefinitions.rider.copy(abilities = TestDefinitions.rider.abilities.take(2))

        val views = run(rider, river).unit()

        assertEquals(setOf(BehaviorKind.HOLD), views.map { it.behavior }.toSet())
    }

    @Test
    fun `an archer in range stays there between two shots instead of going round`() {
        val archer = TestDefinitions.archer.copy(preferredRange = 1.0)

        val views = run(archer, wall).unit()

        assertTrue(views.all { it.x < 5.0 && it.z < 4.0 }, "up to ${views.maxBy { it.z }}")
    }

    @Test
    fun `two swimmers attack an enemy in the water together`() {
        val swimmer = hunter.crossing(Terrain.WATER, 3.0)
        val target = bystander.crossing(Terrain.WATER, 3.0).copy(id = "bather", hp = 10_000.0)
        val match = CombatWorlds.match(
            red("hunter", 2.5, 2.4),
            red("hunter", 1.6, 2.4),
            blue("bather", 6.5, 2.4),
            unitTypes = listOf(target, swimmer),
            arena = lake,
        )

        val attackers = List(200) { match.step() }.flatMap { it.events }.filterIsInstance<AttackStarted>()

        assertEquals(setOf(1, 2), attackers.map { it.unitId }.toSet())
    }

    @Test
    fun `the nearest to a ladder goes first and only its neighbour waits`() {
        val climber = walker.crossing(Terrain.LADDER, 2.0)
        for ((behind, waits) in listOf(3.4 to true, 3.0 to false)) { // edges of 0.2 and 0.6 for a margin of 0.3
            val world = CombatWorlds.world(
                red("walker", 4.4, 2.5),
                red("walker", behind, 2.5),
                blue("troll", 8.5, 3.5), // a large type, which widens the search for neighbours
                unitTypes = listOf(TestDefinitions.troll, climber),
                arena = wall,
            )
            SpatialSystem().run(world)
            DecisionSystem().run(world)

            assertEquals(MovementIntent.Mode.APPROACH, world.units[0].intent.mode)
            assertEquals(waits, world.units[1].intent.mode == MovementIntent.Mode.SEPARATE_ONLY, "from $behind")
        }
    }

    @Test
    fun `a unit turns round the corner of a thick wall without slowing down`() {
        for (radius in listOf(0.3, 0.4, 0.49)) {
            val views = run(walker.copy(radius = radius), thickWall, ticks = 400).unit()

            // 3 + 6 + 3 blocks, less the 2 of the arrival distance: about 50 ticks at 4 blocks per second.
            val arrival = views.indexOfFirst { it.behavior == BehaviorKind.HOLD }
            assertTrue(arrival in 40..90, "radius $radius arrives at $arrival, at ${views.last().x}, ${views.last().z}")
        }
    }

    @Test
    fun `a wide unit does not enter a passage it could not leave`() {
        // The straight way is two cells wide; the unit fits, but its centre fits in no cell of it.
        val gap = arena(
            """
            # # # # # # # # # # #
            # . . . # # # . . . #
            # . . . . . . . . . #
            # . . . . . . . . . #
            # . . . # # # . . . #
            # . . . . . . . . . #
            # . . . . . . . . . #
            # . . . . . . . . . #
            # # # # # # # # # # #
            """,
        )
        val match = CombatWorlds.match(
            red("walker", 2.0, 3.0),
            blue("bystander", 9.5, 7.5),
            unitTypes = listOf(bystander, walker.copy(radius = 0.6)),
            arena = gap,
        )

        assertArrived(List(300) { match.step() }.unit(), "wide unit")
    }

    @Test
    fun `a unit that only charges goes round what stands on its way`() {
        val charger = TestDefinitions.rider.copy(radius = 0.4, abilities = listOf(TestDefinitions.rider.abilities[1]))

        val views = run(charger, wall, ticks = 300).unit()

        assertTrue(views.last().x > 6.0, "at ${views.last().x}, ${views.last().z}")
    }

    @Test
    fun `two units that reach a ladder together for different reasons do not block each other`() {
        for ((first, second) in listOf("walker" to "hunter", "hunter" to "walker")) {
            for (gap in listOf(0.0, 0.1, 0.4)) {
                val match = CombatWorlds.match(
                    red(first, 4.4, 2.1 - gap),
                    red(second, 4.4, 2.9 + gap),
                    blue("bystander", 9.5, 1.5),
                    unitTypes = listOf(
                        bystander.copy(hp = 10_000.0),
                        hunter.crossing(Terrain.LADDER, 2.0),
                        walker.crossing(Terrain.LADDER, 2.0),
                    ),
                    arena = wall,
                )

                val last = List(150) { match.step() }.last().units

                for (unit in last.take(2)) assertTrue(unit.x > 6.0, "$first, $second, $gap: ${unit.type} at ${unit.x}")
            }
        }
    }

    @Test
    fun `at the same distance from a ladder the lowest id goes first`() {
        val world = CombatWorlds.world(
            red("walker", 4.4, 2.1),
            red("walker", 4.4, 2.9),
            blue("bystander", 9.5, 4.5),
            unitTypes = listOf(bystander, walker.crossing(Terrain.LADDER, 2.0)),
            arena = wall,
        )
        SpatialSystem().run(world)

        DecisionSystem().run(world)

        val modes = world.units.take(2).map { it.intent.mode }
        assertEquals(listOf(MovementIntent.Mode.APPROACH, MovementIntent.Mode.SEPARATE_ONLY), modes)
    }

    @Test
    fun `with no way to any enemy a unit looks for one at its cadence only`() {
        val world = CombatWorlds.world(
            red("hunter", 2.5, 2.5),
            blue("bystander", 8.5, 2.5),
            unitTypes = listOf(bystander, hunter),
            arena = river,
        )
        val decisions = DecisionSystem()
        decisions.run(world)
        world.units[1].x = 3.8 // now on its bank

        val behaviors = List(5) {
            world.nextTick()
            decisions.run(world)
            world.units[0].behavior
        }

        // Unit 1 decides when (tick + 1) % 5 == 0: at tick 4.
        assertEquals(List(3) { BehaviorKind.HOLD } + List(2) { BehaviorKind.ENGAGE }, behaviors)
    }

    @Test
    fun `a peaceful unit shot from the other bank runs although it cannot reach the archer`() {
        val shy = hunter.copy(behaviors = listOf(BehaviorDef.Avoid(EnemyCondition.ATTACKED)))
        val match = CombatWorlds.match(
            red("hunter", 2.5, 2.5),
            blue("archer", 8.5, 2.5),
            unitTypes = listOf(TestDefinitions.archer, shy),
            arena = river,
        )

        assertTrue(List(80) { match.step() }.unit().any { it.behavior == BehaviorKind.AVOID })
    }

    /** An archer of range 4 on the left, 5.2 blocks from its enemy, edge to edge. */
    private fun shortBow(arena: ArenaDef, traversal: Map<Terrain, Double> = emptyMap()): List<TickOutput> {
        val bow = TestDefinitions.archer.abilities[0].copy(range = 4.0)
        val archer = TestDefinitions.archer.copy(preferredRange = 1.0, abilities = listOf(bow), traversal = traversal)
        val match = CombatWorlds.match(
            red("archer", 2.5, 1.5),
            blue("bystander", 8.5, 1.5),
            unitTypes = listOf(archer, bystander),
            arena = arena,
        )
        return List(100) { match.step() }
    }

    @Test
    fun `an archer just out of range takes the few steps that let it shoot, not the way round`() {
        val outputs = shortBow(wall)

        assertTrue(outputs.any { output -> output.events.any { it is AttackStarted && it.unitId == 1 } })
        assertTrue(outputs.unit().all { it.z < 3.0 }, "it went down to ${outputs.unit().maxOf { it.z }}")
    }

    @Test
    fun `an archer in range does not wet its feet to come closer`() {
        val outputs = shortBow(pond, mapOf(Terrain.WATER to 2.0))

        assertTrue(outputs.any { output -> output.events.any { it is AttackStarted && it.unitId == 1 } })
        assertFalse(pond.crossed(Terrain.WATER, outputs.unit()))
    }
}
