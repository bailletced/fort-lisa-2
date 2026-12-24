package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.AttackStarted
import fortlisa.battle.domain.api.BehaviorKind
import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.api.UnitView
import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.def.BehaviorDef
import fortlisa.battle.domain.def.EnemyCondition
import fortlisa.battle.domain.def.PerceptionDef
import fortlisa.battle.domain.def.PlaceDef
import fortlisa.battle.domain.def.Terrain
import fortlisa.battle.domain.def.UnitDef
import fortlisa.battle.domain.fixtures.TestDefinitions
import fortlisa.battle.domain.fixtures.asciiArena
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
    private val bystander = TestDefinitions.footman.copy(
        id = "bystander",
        perception = blind,
        behaviors = listOf(BehaviorDef.Hold),
    )

    /** Through the ladder, 5 blocks of ground and 1 of ladder; round the wall, 12 blocks. */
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
            val views = run(walker.crossing(Terrain.LADDER, cost), wall).unit()

            assertEquals(climbs, wall.crossed(Terrain.LADDER, views), "ladder at $cost")
            assertArrived(views, "ladder at $cost")
        }
    }

    @Test
    fun `two units that differ only by the cost of the water choose different ways`() {
        for ((cost, swims) in listOf(3.0 to true, 9.0 to false)) {
            val views = run(walker.crossing(Terrain.WATER, cost), pond).unit()

            assertEquals(swims, pond.crossed(Terrain.WATER, views), "water at $cost")
            assertArrived(views, "water at $cost")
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
        val views = run(walker.crossing(Terrain.LADDER, 1.0).copy(radius = 0.6), wideWall, ticks = 300).unit()

        assertFalse(wideWall.crossed(Terrain.LADDER, views))
        assertArrived(views, "wide unit")
    }

    /** As [wall], with a way round two cells wide. */
    private val wideWall = arena(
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
}
