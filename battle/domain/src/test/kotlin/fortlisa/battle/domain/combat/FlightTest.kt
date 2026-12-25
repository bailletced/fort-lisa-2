package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.AttackStarted
import fortlisa.battle.domain.api.BehaviorKind
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.api.UnitView
import fortlisa.battle.domain.core.KnockbackMotion
import fortlisa.battle.domain.core.MovementIntent
import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.def.BehaviorDef
import fortlisa.battle.domain.def.HeightRange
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

    /** Whether the red unit starts an attack on the blue one, 4 blocks away on open ground. */
    private fun attacks(attacker: UnitDef, target: UnitDef): Boolean {
        val patient = target.copy(id = "patient", hp = 10_000.0, behaviors = listOf(BehaviorDef.Hold))
        val match = CombatWorlds.match(
            red(attacker.id, 10.0, 10.0),
            blue("patient", 14.0, 10.0),
            unitTypes = listOf(attacker, patient),
        )
        return List(100) { match.step() }.any { out -> out.events.any { it is AttackStarted && it.unitId == 1 } }
    }

    @Test
    fun `a blow reaches a flying unit, and a flying unit the ground, as far as its height range`() {
        val claws = TestDefinitions.footman.abilities[0].copy(heightRange = HeightRange(up = 0.0, down = 4.0))
        val harpy = TestDefinitions.footman.copy(id = "harpy", altitude = 4.0, abilities = listOf(claws))
        val tooHigh = harpy.copy(altitude = 4.1)
        fun swordsman(up: Double) = TestDefinitions.footman.copy(
            abilities = listOf(claws.copy(heightRange = HeightRange(up = up, down = 0.0))),
        )

        assertTrue(attacks(harpy, harpy), "both in the air")
        assertFalse(attacks(TestDefinitions.footman, harpy), "a sword goes 1.8 up by default")
        assertTrue(attacks(swordsman(up = 4.0), harpy))
        assertFalse(attacks(swordsman(up = 3.9), harpy))
        assertTrue(attacks(TestDefinitions.archer, harpy))
        assertTrue(attacks(harpy, TestDefinitions.footman))
        assertFalse(attacks(tooHigh, TestDefinitions.footman))
    }

    @Test
    fun `a shot goes up as far as its height range`() {
        val archer = TestDefinitions.archer
        for ((up, reaches) in listOf(4.0 to true, 3.9 to false)) {
            val shot = archer.abilities[0].copy(heightRange = HeightRange(up = up, down = 0.0))

            assertEquals(reaches, attacks(archer.copy(abilities = listOf(shot)), flyer), "up to $up")
        }
    }

    @Test
    fun `a swordsman turns from a flying enemy to a further one on the ground`() {
        val match = CombatWorlds.match(
            red("footman", 10.0, 10.0),
            blue("flyer", 12.0, 10.0),
            blue("bystander", 20.0, 10.0),
            unitTypes = listOf(TestDefinitions.footman, bystander.copy(id = "flyer", altitude = 4.0), bystander),
        )

        assertEquals(3, match.step().units[0].targetId)
    }
}
