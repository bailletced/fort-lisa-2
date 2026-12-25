package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.UnitView
import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.def.BehaviorDef
import fortlisa.battle.domain.def.PerceptionDef
import fortlisa.battle.domain.def.PlaceDef
import fortlisa.battle.domain.def.Terrain
import fortlisa.battle.domain.fixtures.TestDefinitions
import fortlisa.battle.domain.fixtures.asciiArena
import fortlisa.battle.domain.nav.Goal
import fortlisa.battle.domain.nav.Navigation
import fortlisa.battle.domain.nav.restingFootingAt
import fortlisa.battle.domain.random.Rng
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** engine.md §8, "Chemin" and "Hauteur": a unit can walk and climb every path found for it. */
class ClimbingRoutesTest {
    private val climber = TestDefinitions.footman.copy(
        id = "climber",
        perception = PerceptionDef(radius = 0.5, leash = 0.5),
        behaviors = listOf(BehaviorDef.Advance("refuge")),
        traversal = mapOf(Terrain.LADDER to 1.0),
    )

    /** The enemy that keeps the battle going: it stays in the air, where it hinders nobody. */
    private val balloon = TestDefinitions.footman.copy(
        id = "balloon",
        altitude = 6.0,
        behaviors = listOf(BehaviorDef.Hold),
    )

    @Test
    fun `a unit goes from a ladder to the one round the corner of the wall`() {
        val arena = asciiArena(
            """
            # # # # # # # # # # #
            # . . H # # . . . . #
            # . T . H T . . . . #
            # . T . . . . . . . #
            # # # # # # # # # # #
            """,
        ).arena.withRefuge(8.5, 3.5)

        assertTrue(arrives(arena, from = PlaceDef(3.5, 1.5)))
    }

    @Test
    fun `on random arenas, a unit arrives wherever a path leads`() {
        val rng = Rng(11)
        var ways = 0
        repeat(ARENAS) { case ->
            val rows = List(SIZE) { "# " + List(SIZE) { ".....###HH"[rng.nextInt(10)] }.joinToString(" ") + " #" }
            val ring = List(SIZE + 2) { "#" }.joinToString(" ")
            val text = (listOf(ring) + rows + ring).joinToString("\n")
            val arena = asciiArena(text).arena.withRefuge(SIZE + 0.5, SIZE + 0.5).withLowWalls()
                .withoutRefusedLadders()
            val start = PlaceDef(1.5, 1.5)
            val paths = Navigation.of(arena).pathsOf(climber)
            val refuge = arena.places.getValue("refuge")
            if (!paths.isValid(start.x, start.z) || !paths.isValid(refuge.x, refuge.z)) return@repeat
            val height = arena.heightAt(refuge)
            val goal = Goal().set(refuge.x, refuge.z, ARRIVED).between(height, height)
            val leads = paths.leads(start.x, start.z, goal, paths.grid.restingFootingAt(start.x, start.z))
            if (leads) ways += 1

            assertEquals(isJoined(arena, start, refuge), leads, "case $case\n$text")
            assertEquals(leads, arrives(arena, start), "case $case\n$text")
        }
        assertTrue(ways > ARENAS / 4, "only $ways arenas with a way")
    }

    /** From cell to cell, by the sides: the ground and the top of a wall meet only through a ladder of its height. */
    private fun isJoined(arena: ArenaDef, start: PlaceDef, refuge: PlaceDef): Boolean {
        fun at(cell: Pair<Int, Int>) = arena.terrainAt(cell.first, cell.second)
        val seen = mutableSetOf(start.x.toInt() to start.z.toInt())
        val left = ArrayDeque(seen)
        while (left.isNotEmpty()) {
            val cell = left.removeFirst()
            val (i, j) = cell
            for (next in listOf(i - 1 to j, i + 1 to j, i to j - 1, i to j + 1)) {
                val isInside = next.first in 1..SIZE && next.second in 1..SIZE
                val isLevel = arena.wallHeightAt(i, j) == arena.wallHeightAt(next.first, next.second)
                val isFoot = setOf(at(cell), at(next)) == setOf(Terrain.GROUND, Terrain.LADDER)
                val meets = isFoot || isLevel
                if (isInside && meets && seen.add(next)) left += next
            }
        }
        return seen.any { (i, j) ->
            val isStop = at(i to j) != Terrain.LADDER && arena.wallHeightAt(i, j) == arena.heightAt(refuge).toInt()
            isStop && hypot(i + 0.5 - refuge.x, j + 0.5 - refuge.z) <= ARRIVED
        }
    }

    private fun ArenaDef.withRefuge(x: Double, z: Double) =
        copy(places = mapOf("refuge" to PlaceDef(x, z)), borderHeight = 4)

    /** On the right half; the others are as high as the border. */
    private fun ArenaDef.withLowWalls() = copy(
        terrain = terrain.map {
            if (it.terrain == Terrain.WALL && it.cells.minX > SIZE / 2) it.copy(height = LOW) else it
        },
    )

    /** Without a wall (`LaddersLeanOnAWallRule`), or between two heights (`LaddersLeadToOneHeightRule`). */
    private fun ArenaDef.withoutRefusedLadders() = copy(
        terrain = terrain.filter { (type, cell) ->
            val i = cell.minX
            val j = cell.minZ
            val walls = listOf(i - 1 to j, i + 1 to j, i to j - 1, i to j + 1)
                .filter { terrainAt(it.first, it.second) == Terrain.WALL }
            type != Terrain.LADDER || walls.map { wallHeightAt(it.first, it.second) }.distinct().size == 1
        },
    )

    /** A place on a ladder is at its foot. */
    private fun ArenaDef.heightAt(place: PlaceDef): Double {
        val i = place.x.toInt()
        val j = place.z.toInt()
        return if (terrainAt(i, j) == Terrain.WALL) wallHeightAt(i, j).toDouble() else 0.0
    }

    private fun arrives(arena: ArenaDef, from: PlaceDef): Boolean {
        val match = CombatWorlds.match(
            red("climber", from.x, from.z),
            blue("balloon", from.x, from.z),
            unitTypes = listOf(climber, balloon),
            arena = arena,
        )
        val refuge = arena.places.getValue("refuge")
        val height = 65.0 + arena.heightAt(refuge)
        fun UnitView.isThere() = hypot(x - refuge.x, z - refuge.z) <= ARRIVED + CELL_REACHED && y == height
        return (0 until MAX_TICKS).any { match.step().units[0].isThere() }
    }

    private companion object {
        const val SIZE = 7
        const val ARENAS = 200
        const val LOW = 2

        /** Enough for the longest way, every climb included. */
        const val MAX_TICKS = 1_000

        /** Tuning.ADVANCE_ARRIVED. */
        const val ARRIVED = 2.0

        /** Tuning.CELL_REACHED: against a wall, a unit may stop this short of the last cell of its way. */
        const val CELL_REACHED = 0.3
    }
}
