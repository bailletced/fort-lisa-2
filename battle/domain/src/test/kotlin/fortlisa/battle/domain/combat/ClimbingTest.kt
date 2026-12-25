package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.AttackStarted
import fortlisa.battle.domain.api.BehaviorKind
import fortlisa.battle.domain.api.Damaged
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.api.UnitView
import fortlisa.battle.domain.core.ChargeMotion
import fortlisa.battle.domain.core.KnockbackMotion
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.def.BehaviorDef
import fortlisa.battle.domain.def.EnemyCondition
import fortlisa.battle.domain.def.PerceptionDef
import fortlisa.battle.domain.def.PlaceDef
import fortlisa.battle.domain.def.Terrain
import fortlisa.battle.domain.def.UnitDef
import fortlisa.battle.domain.fixtures.AsciiArena
import fortlisa.battle.domain.fixtures.TestDefinitions
import fortlisa.battle.domain.fixtures.asciiArena
import fortlisa.battle.domain.movement.MovementSystem
import fortlisa.battle.domain.nav.Footing
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** engine.md §8, "Hauteur": ladders lead to the top of the walls, where units stand and fight; swimmers sink. */
class ClimbingTest {
    private val blind = PerceptionDef(radius = 0.5, leash = 0.5)
    private val climber = TestDefinitions.footman.copy(
        id = "climber",
        perception = blind,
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
        assertTrue(rises.size in 38..40, "${rises.size} ticks for 4 blocks") // 4 / 0.1, less the steps at both ends
        assertTrue(climbing.filter { it.y < 69.0 }.all { it.x.toInt() == 4 }, "out of the ladder")
    }

    @Test
    fun `a fast unit that enters a ladder climbs at the cost of the ladder from the first step`() {
        val runner = climber.copy(id = "runner", speed = 16.0, traversal = mapOf(Terrain.LADDER to 8.0))
        val match = CombatWorlds.match(
            red("runner", 2.1, 2.5), // 0.8 a tick: from 3.7, on the ground, to 4.5, on the ladder, in one tick
            blue("sentinel", 11.5, 4.5),
            unitTypes = listOf(runner, sentinel),
            arena = rampart,
        )

        val firstRise = List(20) { match.step() }.unit(1).map { it.y - 65.0 }.first { it > 0.0 }

        assertEquals(0.1, firstRise, 1e-9) // 16 / 20 / 8
    }

    @Test
    fun `a place on top of a wall is reached only once climbed`() {
        val high = rampart.copy(places = mapOf("refuge" to PlaceDef(5.5, 2.5)))
        val match = CombatWorlds.match(
            red("climber", 3.5, 2.5), // as near as its arrival distance, but at the foot of the wall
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
    fun `units that reach a ladder together all get over the wall`() {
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

    private fun onTheLadder(id: Int, elevation: Double, def: UnitDef = climber, team: Team = Team.RED) =
        UnitState(id, team, def).apply {
            x = 4.5
            z = 2.5
            footing = Footing.LADDER
            this.elevation = elevation
        }

    @Test
    fun `a unit that stops climbing goes back down`() {
        val unit = onTheLadder(1, elevation = 0.25)
        val world = AsciiArena(rampart).world(listOf(unit))

        val heights = List(4) {
            MovementSystem().run(world)
            unit.y
        }

        // 4 blocks per second / 20 / 2 = 0.1 per tick
        for ((expected, y) in listOf(65.15, 65.05, 65.0, 65.0).zip(heights)) assertEquals(expected, y, 1e-9)
        assertEquals(Footing.GROUND, unit.footing)
    }

    @Test
    fun `nobody attacks from the middle of a ladder`() {
        val shooter = sentinel.copy(behaviors = listOf(BehaviorDef.Engage(EnemyCondition.ENEMY_PERCEIVED)))
        for ((footing, state) in listOf(
            Footing.LADDER to UnitStateKind.MOVING,
            Footing.GROUND to UnitStateKind.WINDUP,
        )) {
            val archer = onTheLadder(1, elevation = 1.0, shooter)
            archer.footing = footing
            archer.state = UnitStateKind.MOVING
            archer.fights(targetId = 2)
            val enemy = UnitState(2, Team.BLUE, TestDefinitions.footman).apply {
                x = 2.5
                z = 2.5
            }

            DecisionSystem().run(AsciiArena(rampart).world(listOf(archer, enemy)))

            assertEquals(state, archer.state)
        }
    }

    @Test
    fun `whether two allies push each other does not depend on who climbs first`() {
        for (climbingId in 1..2) {
            // Level at the start of the tick, but no longer once it has climbed by 0.1.
            val climbing = onTheLadder(climbingId, elevation = 1.75).apply {
                intent.approach(4.5, 2.5, 0.0, 0.0)
                intent.climb = Footing.TOP
            }
            val waiting = UnitState(3 - climbingId, Team.RED, climber).apply {
                x = 3.7
                z = 2.5
                intent.separateOnly()
            }

            MovementSystem().run(AsciiArena(rampart).world(listOf(climbing, waiting).sortedBy { it.id }))

            assertEquals(1.85, climbing.elevation, 1e-9)
            assertTrue(waiting.vx < 0.0, "not pushed when the climber is unit $climbingId")
        }
    }

    @Test
    fun `on a wall lower than a body, swords reach from its top as from its foot`() {
        val low = rampart.copy(borderHeight = 1)
        val walker = hunter.copy(id = "walker", hp = 10_000.0, traversal = emptyMap())
        for ((x, enemy) in listOf(6.5 to walker.copy(traversal = hunter.traversal), 3.5 to walker)) {
            val match = CombatWorlds.match(
                red("hunter", 6.5, 1.5),
                blue("walker", x, 3.5),
                unitTypes = listOf(hunter, enemy),
                arena = low,
            )

            val outputs = List(60) { match.step() }

            assertTrue(outputs.attacks(1), "enemy at $x")
        }
    }

    @Test
    fun `a unit starts at the foot of a ladder, even with its body beside it`() {
        val match = CombatWorlds.match(
            red("climber", 4.2, 2.5),
            blue("sentinel", 6.5, 2.5),
            unitTypes = listOf(climber, sentinel),
            arena = rampart,
        )

        assertEquals(listOf(65.0, 69.0), match.step().units.map { it.y })
    }

    @Test
    fun `an enemy on a wall that fills one side of the arena is out of reach of who does not climb`() {
        val match = CombatWorlds.match(
            red("hunter", 3.5, 2.0),
            blue("sentinel", 4.5, 2.0),
            unitTypes = listOf(hunter.copy(traversal = emptyMap()), sentinel),
            arena = arena(
                """
                # # # # # # #
                # . . . # # #
                # . . . # # #
                # # # # # # #
                """,
                PlaceDef(1.5, 1.5),
            ),
        )

        val behaviors = List(60) { match.step().units[0].behavior }

        assertEquals(setOf(BehaviorKind.HOLD), behaviors.toSet())
    }

    @Test
    fun `an enemy halfway up a ladder is awaited on top of the wall`() {
        val enemy = onTheLadder(2, elevation = 2.0, sentinel, Team.BLUE) // 2 blocks from both ends, more than a body
        val unit = UnitState(1, Team.RED, hunter).apply {
            x = 6.5
            z = 2.5
            footing = Footing.TOP
            elevation = 4.0
        }

        DecisionSystem().run(AsciiArena(rampart).world(listOf(unit, enemy)))

        assertEquals(2, unit.targetId)
        assertEquals(Footing.TOP, unit.route.goal.footing)
    }

    @Test
    fun `a flying unit attacks an enemy on a wall`() {
        val harpy = TestDefinitions.footman.copy(id = "harpy", altitude = 6.0)

        assertTrue(play(harpy, sentinel, 5.5 to 3.5, ticks = 100).attacks(1))
    }

    @Test
    fun `two climbers that hunt each other from two ladders side by side end up fighting`() {
        val scout = hunter.copy(id = "scout", traversal = mapOf(Terrain.LADDER to 1.0))
        val ladders = arena(
            """
            # # # # # # # # #
            # . . . # # # # #
            # . . . H # # # #
            # . . . # # # # #
            # . . . H # # # #
            # . . . # # # # #
            # # # # # # # # #
            """,
            PlaceDef(1.5, 1.5),
        )
        for ((left, right) in listOf(2.4 to 1.6, 1.6 to 2.4, 2.0 to 2.0, 1.0 to 1.0, 3.0 to 3.0)) {
            // Ids 1 and 6 decide at the same ticks: each would follow the other to the end it leaves.
            val hunters = listOf(
                onTheLadder(1, left, scout),
                onTheLadder(6, right, scout, Team.BLUE).apply { z = 4.5 },
            )
            for (unit in hunters) unit.state = UnitStateKind.MOVING
            val world = AsciiArena(ladders).world(hunters)

            val fights = (0 until 200).any {
                DecisionSystem().run(world)
                MovementSystem().run(world)
                world.nextTick()
                hunters.any { unit -> unit.state == UnitStateKind.WINDUP }
            }

            assertTrue(fights, "from $left and $right")
        }
    }

    @Test
    fun `a charge on a wall ends at its edge`() {
        val unit = UnitState(1, Team.RED, climber).apply {
            x = 6.5
            z = 2.0
            footing = Footing.TOP
            elevation = 4.0
            charge = ChargeMotion(dirX = 1.0, dirZ = 0.0, perTick = 0.5, totalTicks = 20)
        }
        val world = AsciiArena(rampart).world(listOf(unit))

        repeat(5) { MovementSystem().run(world) }

        assertEquals(20, unit.charge?.elapsed)
        assertEquals(69.0, unit.y)
        assertTrue(unit.x < 8.0, "at ${unit.x}")
    }

    @Test
    fun `a unit knocked back on a ladder keeps its height`() {
        val unit = onTheLadder(1, elevation = 2.0).apply {
            knockback = KnockbackMotion(1.0, 0.0, perTick = 0.1, height = 1.0, totalTicks = 8, elapsed = 0)
        }

        MovementSystem().run(AsciiArena(rampart).world(listOf(unit)))

        assertEquals(2.0, unit.elevation)
    }
}
