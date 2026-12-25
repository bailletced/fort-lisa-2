package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.BehaviorKind
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.api.UnitView
import fortlisa.battle.domain.core.KnockbackMotion
import fortlisa.battle.domain.core.MovementIntent
import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.def.BehaviorDef
import fortlisa.battle.domain.def.PerceptionDef
import fortlisa.battle.domain.def.PlaceDef
import fortlisa.battle.domain.def.Terrain
import fortlisa.battle.domain.def.UnitDef
import fortlisa.battle.domain.fixtures.TestDefinitions
import fortlisa.battle.domain.fixtures.asciiArena
import fortlisa.battle.domain.movement.MovementSystem
import fortlisa.battle.domain.spatial.SpatialSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** engine.md §8, "Vol": a unit with an altitude crosses everything but the towers, which it goes round. */
class FlightTest {
    private val blind = PerceptionDef(radius = 0.5, leash = 0.5)
    private val bystander = TestDefinitions.footman.copy(
        id = "bystander",
        perception = blind,
        behaviors = listOf(BehaviorDef.Hold),
    )
    private val walker = bystander.copy(id = "walker", behaviors = listOf(BehaviorDef.Advance("refuge")))
    private val climber = walker.copy(id = "climber", traversal = mapOf(Terrain.LADDER to 1.0))
    private val flyer = walker.copy(id = "flyer", altitude = 4.0)

    /** A wall, a ladder and water between the two sides, but no tower. */
    private val rampart = arena(
        """
        # # # # # # # # # # #
        # . . . # # ~ . . . #
        # . . . # # ~ . . . #
        # . . . H H ~ . . . #
        # # # # # # # # # # #
        """,
    )

    /** The only opening between the towers is a wall, at the bottom. */
    private val towers = arena(
        """
        # # # # # # # # # # #
        # . . . . T . . . . #
        # . . . . T . . . . #
        # . . . . T . . . . #
        # . . . . T . . . . #
        # . . . . # . . . . #
        # # # # # # # # # # #
        """,
    )

    /** With a refuge on the right, at (8.5, 2.5). */
    private fun arena(text: String): ArenaDef =
        asciiArena(text).arena.copy(places = mapOf("refuge" to PlaceDef(8.5, 2.5)))

    /** The red [units] start on the left, at the same place; a harmless blue one stands on the right. */
    private fun run(arena: ArenaDef, vararg units: UnitDef, ticks: Int = 200): List<List<UnitView>> {
        val match = CombatWorlds.match(
            *units.map { red(it.id, 2.5, 2.5) }.toTypedArray(),
            blue("bystander", 9.4, 1.5),
            unitTypes = units.toList() + bystander,
            arena = arena,
        )
        return List(ticks) { match.step().units }
    }

    private fun ArenaDef.under(views: List<UnitView>): Set<Terrain> =
        views.map { terrainAt(it.x.toInt(), it.z.toInt()) }.toSet()

    @Test
    fun `a flying unit goes straight above walls and water, as fast as on the ground`() {
        val views = run(rampart, flyer, ticks = 31).map { it[0] }

        assertEquals(setOf(Terrain.GROUND, Terrain.WALL, Terrain.WATER), rampart.under(views))
        assertTrue(views.all { it.z == 2.5 })
        assertEquals(4.0 / 20, views[12].x - views[11].x, 1e-9) // above the wall, 4 blocks/s
    }

    @Test
    fun `a flying unit goes round the towers and through their opening, where a walker gives up`() {
        val flight = run(towers, flyer).map { it[0] }
        val walk = run(towers, walker).map { it[0] }

        assertEquals(setOf(Terrain.GROUND, Terrain.WALL), towers.under(flight))
        assertEquals(BehaviorKind.HOLD, flight.last().behavior)
        assertTrue(flight.last().x > 6.0, "arrived at x = ${flight.last().x}")
        assertTrue(walk.all { it.behavior == BehaviorKind.HOLD && it.x == 2.5 })
    }

    @Test
    fun `a flying unit gives up when the towers leave no opening`() {
        val closed = arena(
            """
            # # # # # # # # # # #
            # . . . . T . . . . #
            # . . . . T . . . . #
            # . . . . T . . . . #
            # # # # # # # # # # #
            """,
        )

        assertTrue(run(closed, flyer).all { it[0].behavior == BehaviorKind.HOLD && it[0].x == 2.5 })
    }

    @Test
    fun `a flying unit is knocked back from its altitude, and returns to it`() {
        val world = CombatWorlds.world(red("flyer", 2.5, 2.5), unitTypes = listOf(flyer), arena = towers)
        val unit = world.units[0]
        assertEquals(64 + 1.0 + 4.0, unit.y)

        unit.state = UnitStateKind.KNOCKED_BACK
        unit.knockback = KnockbackMotion(1.0, 0.0, perTick = 0.1, height = 1.5, totalTicks = 2, elapsed = 0)
        MovementSystem().run(world)
        assertEquals(64 + 1.0 + 4.0 + 1.5, unit.y) // halfway through, at the top
        MovementSystem().run(world)
        assertEquals(64 + 1.0 + 4.0, unit.y)
    }

    @Test
    fun `at an opening, a unit lets the nearest of its level pass, not one of the other level`() {
        val opening = arena(
            """
            # # # # # # # # # # #
            # . . . . T . . . . #
            # . . . . T . . . . #
            # . . . . T . . . . #
            # . . . . T . . . . #
            # . . . . . . . . . #
            # # # # # # # # # # #
            """,
        )
        val cases = listOf(
            Triple(walker, walker, MovementIntent.Mode.SEPARATE_ONLY),
            Triple(flyer, flyer, MovementIntent.Mode.SEPARATE_ONLY),
            Triple(flyer, walker, MovementIntent.Mode.APPROACH),
            Triple(walker, flyer, MovementIntent.Mode.APPROACH),
        )
        for ((ahead, behind, expected) in cases) {
            val world = CombatWorlds.world(
                red(ahead.id, 4.4, 5.5),
                red(behind.id, 3.4, 5.5), // an edge of 0.2 for a margin of 0.3
                unitTypes = listOf(walker, flyer),
                arena = opening,
            )
            SpatialSystem().run(world)
            DecisionSystem().run(world)

            val case = "${behind.id} behind ${ahead.id}"
            assertEquals(world.units[0].route.nextCell, world.units[1].route.nextCell, case)
            assertEquals(expected, world.units[1].intent.mode, case)
        }
    }

    @Test
    fun `a flying unit and a climber on the same spot do not push each other`() {
        val ladder = rampart.copy(places = mapOf("refuge" to PlaceDef(5.5, 3.5)))
        fun alone(unit: UnitDef) = run(ladder, unit, ticks = 60).map { it[0].x to it[0].z }

        val together = run(ladder, climber, flyer, ticks = 60)

        assertEquals(alone(climber), together.map { it[0].x to it[0].z })
        assertEquals(alone(flyer), together.map { it[1].x to it[1].z })
        assertFalse(Terrain.WALL in ladder.under(together.map { it[0] }))
    }
}
