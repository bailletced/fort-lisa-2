package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.AttackStarted
import fortlisa.battle.domain.api.BehaviorKind
import fortlisa.battle.domain.api.Damaged
import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.api.UnitView
import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.def.BehaviorDef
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

/** engine.md §8, "Hauteur": ladders lead to the top of the walls, where units stand and fight; swimmers sink. */
class ClimbingTest {
    private val climber = TestDefinitions.footman.copy(
        id = "climber",
        perception = PerceptionDef(radius = 0.5, leash = 0.5),
        behaviors = listOf(BehaviorDef.Advance("refuge")),
        traversal = mapOf(Terrain.LADDER to 2.0),
    )
    private val hunter = TestDefinitions.footman.copy(id = "hunter", traversal = mapOf(Terrain.LADDER to 2.0))
    private val sentinel = TestDefinitions.archer.copy(
        id = "sentinel",
        hp = 10_000.0,
        behaviors = listOf(BehaviorDef.Hold),
        traversal = mapOf(Terrain.LADDER to 2.0),
    )

    /** A wall three cells thick and 4 blocks high from north to south, with a ladder on each side. */
    private val rampart = arena(
        """
        # # # # # # # # # # # # #
        # . . . . # # # . . . . #
        # . . . H # # # H . . . #
        # . . . . # # # . . . . #
        # . . . . # # # . . . . #
        # # # # # # # # # # # # #
        """,
        PlaceDef(10.5, 2.5),
    )

    private fun arena(text: String, refuge: PlaceDef): ArenaDef =
        asciiArena(text).arena.copy(places = mapOf("refuge" to refuge), borderHeight = 4)

    private fun play(unit: UnitDef, enemy: UnitDef, enemyAt: Pair<Double, Double>, ticks: Int): List<TickOutput> {
        val match = CombatWorlds.match(
            red(unit.id, 2.5, 2.5),
            blue(enemy.id, enemyAt.first, enemyAt.second),
            unitTypes = listOf(unit, enemy).sortedBy { it.id },
            arena = rampart,
        )
        return List(ticks) { match.step() }
    }

    private fun List<TickOutput>.unit(id: Int): List<UnitView> = mapNotNull { out -> out.units.find { it.id == id } }

    private fun List<TickOutput>.attacks(id: Int): Boolean =
        any { out -> out.events.any { it is AttackStarted && it.unitId == id } }

    @Test
    fun `a unit climbs the ladder, walks on the wall and goes down on the other side`() {
        val views = play(climber, sentinel, 11.5 to 4.5, ticks = 300).unit(1)

        assertEquals(65.0, views.first().y)
        assertTrue(views.last().x > 8.0, "at ${views.last().x}")
        assertEquals(65.0, views.last().y)
        for (view in views) {
            when {
                rampart.terrainAt(view.x.toInt(), view.z.toInt()) == Terrain.WALL -> assertEquals(69.0, view.y)
                view.y != 65.0 -> assertTrue(view.x.toInt() == 4 || view.x.toInt() == 8, "in the air at ${view.x}")
            }
        }
    }

    @Test
    fun `a ladder is climbed at the speed its cost allows, without leaving it`() {
        val climbing = play(climber, sentinel, 11.5 to 4.5, ticks = 300).unit(1).filter { it.x < 5.0 && it.y > 65.0 }

        val rises = climbing.zipWithNext { a, b -> b.y - a.y }.filter { it != 0.0 }
        // 4 blocks per second / 20 / 2
        for (rise in rises.dropLast(1)) assertEquals(0.1, rise, 1e-9)
        assertTrue(rises.size in 38..40, "${rises.size} ticks for 4 blocks")
    }

    @Test
    fun `a place on top of a wall is reached only once climbed`() {
        val high = rampart.copy(places = mapOf("refuge" to PlaceDef(6.5, 2.5)))
        val match = CombatWorlds.match(
            red("climber", 3.5, 2.5), // 3 blocks from the place: at the foot of the ladder, less than its arrival distance
            blue("sentinel", 11.5, 4.5),
            unitTypes = listOf(climber, sentinel),
            arena = high,
        )

        val last = List(200) { match.step() }.last().units[0]

        assertEquals(69.0, last.y)
        assertEquals(BehaviorKind.HOLD, last.behavior)
    }

    @Test
    fun `a sword does not reach the top of a wall from its foot, so that the unit climbs`() {
        val outputs = play(hunter, sentinel, 5.5 to 3.5, ticks = 300)

        val first = outputs.first { out -> out.events.any { it is AttackStarted && it.unitId == 1 } }
        assertEquals(69.0, first.units[0].y)
        assertTrue(outputs.any { out -> out.events.any { it is Damaged && it.targetId == 2 } })
    }

    @Test
    fun `a unit that does not climb ignores an enemy on a wall, and an archer shoots it`() {
        val walker = hunter.copy(traversal = emptyMap())
        assertFalse(play(walker, sentinel, 5.5 to 3.5, ticks = 100).attacks(1))

        val archer = TestDefinitions.archer
        assertTrue(play(archer, sentinel, 5.5 to 3.5, ticks = 100).attacks(1))
    }

    @Test
    fun `an archer on a wall shoots at the ground`() {
        val archer = TestDefinitions.archer.copy(traversal = mapOf(Terrain.LADDER to 2.0))
        val target = TestDefinitions.footman.copy(id = "target", hp = 10_000.0, behaviors = listOf(BehaviorDef.Hold))
        val match = CombatWorlds.match(
            red("archer", 6.5, 2.5),
            blue("target", 10.5, 2.5),
            unitTypes = listOf(archer, target),
            arena = rampart,
        )

        val outputs = List(60) { match.step() }

        assertTrue(outputs.any { out -> out.events.any { it is Damaged && it.targetId == 2 } })
        assertTrue(outputs.unit(1).all { it.y == 69.0 })
    }

    @Test
    fun `units climb one after the other`() {
        val match = CombatWorlds.match(
            red("climber", 3.5, 1.6),
            red("climber", 3.5, 2.5),
            red("climber", 3.5, 3.4),
            red("climber", 2.5, 2.5),
            blue("sentinel", 11.5, 4.5),
            unitTypes = listOf(climber, sentinel),
            arena = rampart,
        )

        val last = List(500) { match.step() }.last()

        for (unit in last.units.take(4)) assertTrue(unit.x > 8.0, "unit ${unit.id} at ${unit.x}, ${unit.y}, ${unit.z}")
    }

    @Test
    fun `nobody falls from a wall, and a unit knocked back there lands on it`() {
        val troll = TestDefinitions.troll.copy(radius = 0.4, traversal = mapOf(Terrain.LADDER to 2.0))
        val match = CombatWorlds.match(
            red("troll", 6.5, 1.5),
            blue("sentinel", 6.5, 2.5),
            unitTypes = listOf(sentinel, troll),
            arena = rampart,
        )

        val heights = List(200) { match.step() }.unit(2).map { it.y }

        assertTrue(heights.max() > 69.0, "never knocked back")
        assertEquals(69.0, heights.min())
    }

    @Test
    fun `a swimmer sinks into the water and comes out of it`() {
        val pond = arena(
            """
            # # # # # # # # # # #
            # . . . ~ ~ ~ . . . #
            # . . . ~ ~ ~ . . . #
            # # # # # # # # # # #
            """,
            PlaceDef(9.5, 1.5),
        )
        val swimmer = climber.copy(traversal = mapOf(Terrain.WATER to 2.0))
        val match = CombatWorlds.match(
            red("climber", 2.5, 1.5),
            blue("sentinel", 9.5, 2.5),
            unitTypes = listOf(swimmer, sentinel),
            arena = pond,
        )

        val views = List(200) { match.step() }.unit(1)

        for (view in views) {
            val swims = pond.terrainAt(view.x.toInt(), view.z.toInt()) == Terrain.WATER
            assertEquals(if (swims) 65.0 - 1.2 else 65.0, view.y, 1e-9, "at ${view.x}")
        }
        assertTrue(views.last().x > 7.0)
    }
}
