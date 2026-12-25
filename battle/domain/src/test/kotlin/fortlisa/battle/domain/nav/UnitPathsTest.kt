package fortlisa.battle.domain.nav

import fortlisa.battle.domain.def.Terrain
import fortlisa.battle.domain.fixtures.AsciiArena
import fortlisa.battle.domain.fixtures.TestDefinitions
import fortlisa.battle.domain.fixtures.asciiArena
import fortlisa.battle.domain.random.Rng
import kotlin.math.hypot
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** engine.md §8, "Chemin". */
class UnitPathsTest {
    private val climber = mapOf(Terrain.LADDER to 2.0)

    private fun paths(text: String, traversal: Map<Terrain, Double> = emptyMap(), radius: Double = 0.4): UnitPaths {
        val unit = TestDefinitions.footman.copy(traversal = traversal, radius = radius)
        return asciiArena(text).navigation.pathsOf(unit)
    }

    private fun UnitPaths.route(fromX: Double, fromZ: Double, toX: Double, toZ: Double): List<Pair<Double, Double>> =
        Route().also { plan(it, fromX to fromZ, toX to toZ) }.cells(this)

    private fun UnitPaths.plan(
        route: Route,
        from: Pair<Double, Double>,
        to: Pair<Double, Double>,
        arrivalDistance: Double = 0.0,
    ) {
        route.goal.set(to.first, to.second, arrivalDistance, footing = null)
        plan(route, from.first, from.second, Footing.GROUND)
    }

    private fun within(x: Double, z: Double, distance: Double) = Goal().set(x, z, distance, footing = null)

    private fun Route.cells(paths: UnitPaths): List<Pair<Double, Double>> = buildList {
        while (isActive) {
            add(paths.nextX(this@cells) to paths.nextZ(this@cells))
            pass()
        }
    }

    @Test
    fun `nothing is searched when the straight way is on the ground`() {
        val paths = paths(
            """
            . . . . .
            . . . . .
            . . . . #
            """,
        )

        assertEquals(emptyList(), paths.route(0.5, 0.5, 4.5, 1.5))
    }

    @Test
    fun `a route keeps only the cells where it turns`() {
        val paths = paths(
            """
            . . . # . . .
            . . . # . . .
            . . . . . . .
            """,
        )

        assertEquals(listOf(2.5 to 2.5, 4.5 to 2.5, 4.5 to 0.5), paths.route(2.5, 0.5, 4.5, 0.5))
    }

    @Test
    fun `a route does not cut the corner of a wall`() {
        val paths = paths(
            """
            . #
            . .
            """,
        )

        assertEquals(listOf(0.5 to 1.5, 1.5 to 1.5), paths.route(0.5, 0.5, 1.5, 1.5))
    }

    @Test
    fun `a goal that a unit cannot stand on is replaced by the nearest cell within reach`() {
        val paths = paths(". . ~ ~ .")

        assertFalse(paths.leads(0.5, 0.5, within(3.5, 0.5, 1.9), Footing.GROUND)) // from (1.5, 0.5), 2 blocks
        assertTrue(paths.leads(0.5, 0.5, within(3.5, 0.5, 2.0), Footing.GROUND))
        val route = Route()
        paths.plan(route, 0.5 to 0.5, 3.5 to 0.5, arrivalDistance = 2.0)
        assertEquals(listOf(1.5 to 0.5), route.cells(paths))
    }

    @Test
    fun `a route is kept while its goal stays near, and searched again beyond`() {
        val paths = paths(
            """
            . . . . . . .
            . . . # # # #
            . . . . . . .
            """,
        )
        val route = Route()
        paths.plan(route, 6.5 to 0.5, 4.5 to 2.5)
        val goal = route.lastCell

        paths.plan(route, 6.5 to 0.5, 5.5 to 2.5)
        assertEquals(goal, route.lastCell)

        paths.plan(route, 6.5 to 0.5, 6.5 to 2.5)
        assertEquals(2 * 7 + 6, route.lastCell)
    }

    @Test
    fun `a unit pushed out of sight of its next cell searches again`() {
        val paths = paths(
            """
            . . . . .
            . # # # .
            . . . . .
            """,
        )
        val route = Route()
        paths.plan(route, 1.5 to 0.5, 1.5 to 2.5)
        assertEquals(0.5, paths.nextX(route))

        paths.plan(route, 3.5 to 0.5, 1.5 to 2.5)
        assertTrue(paths.isWayClear(3.5, 0.5, paths.nextX(route), paths.nextZ(route), Footing.GROUND))

        paths.plan(route, 4.5 to 1.5, 1.5 to 2.5) // the west side is behind the wall
        assertEquals(4.5 to 2.5, paths.nextX(route) to paths.nextZ(route))
    }

    @Test
    fun `a unit leaves a cell behind once near its centre`() {
        val paths = paths(
            """
            . . . # . . .
            . . . H . . .
            . . . # . . .
            """,
            traversal = climber,
        )
        val route = Route()
        paths.plan(route, 0.5 to 1.5, 6.5 to 1.5)
        paths.follow(route, 6.1, 1.5, stride = 0.1, Footing.GROUND)
        assertTrue(route.isActive)

        paths.follow(route, 6.25, 1.5, stride = 0.1, Footing.GROUND)

        assertFalse(route.isActive)
    }

    @Test
    fun `a goal far away may move further before a new search`() {
        val paths = paths(FAR)
        val route = Route()
        // 30 blocks away: up to 0.125 × 30 = 3.75.
        paths.plan(route, 0.5 to 0.5, 29.5 to 2.5)
        val far = route.lastCell
        paths.plan(route, 0.5 to 0.5, 26.5 to 2.5) // 26 blocks: 3 ≤ 3.25
        assertEquals(far, route.lastCell)

        paths.plan(route, 0.5 to 0.5, 25.5 to 2.5) // 25 blocks: 4 > 3.1
        assertEquals(2 * 30 + 25, route.lastCell)
    }

    @Test
    fun `a fast unit leaves a cell behind within one stride`() {
        val paths = paths(". # .\n. . .")
        val route = Route()
        paths.plan(route, 0.5 to 0.5, 2.5 to 1.5)
        while (route.hasFollowing) route.pass()
        paths.follow(route, 2.0, 1.5, stride = 0.4, Footing.GROUND)
        assertTrue(route.isActive)

        paths.follow(route, 2.0, 1.5, stride = 0.5, Footing.GROUND)

        assertFalse(route.isActive)
    }

    @Test
    fun `a wall is climbed as long as its height costs less than the way round`() {
        val drawn = asciiArena(
            """
            . . H # H . .
            . . . # . . .
            . . . # . . .
            . . . . . . .
            """,
        )
        // From one side to the other: 4 blocks along, then up and down.
        // The way round: 2 diagonal steps and 6 straight ones, 2 × √2 + 6 = 8.8.
        for ((height, ladder, climbs) in listOf(
            Triple(2, 1.0, true), // 4 + 2 × 2 = 8
            Triple(3, 1.0, false), // 4 + 2 × 3 = 10
            Triple(2, 2.0, false), // 6 + 2 × 2 × 2 = 14
        )) {
            val arena = AsciiArena(drawn.arena.copy(borderHeight = height))
            val unit = TestDefinitions.footman.copy(traversal = mapOf(Terrain.LADDER to ladder))

            val route = arena.navigation.pathsOf(unit).route(1.5, 0.5, 5.5, 0.5)

            assertEquals(climbs, route.all { (_, z) -> z == 0.5 }, "$height blocks, $ladder a block: $route")
        }
    }

    @Test
    fun `of two ways that cost the same the one of lowest index is taken`() {
        val paths = paths(
            """
            . . . . .
            . . # . .
            . . . . .
            """,
        )

        assertEquals(listOf(1.5 to 0.5, 3.5 to 0.5, 4.5 to 1.5), paths.route(0.5, 1.5, 4.5, 1.5))
    }

    @Test
    fun `a unit as wide as a passage does not take it`() {
        val text = """
            # . #
            . . .
            # . #
        """
        assertFalse(paths(text, radius = 0.5).leads(0.5, 1.5, within(2.5, 1.5, 0.0), Footing.GROUND))
        assertTrue(paths(text, radius = 0.49).leads(0.5, 1.5, within(2.5, 1.5, 0.0), Footing.GROUND))
    }

    @Test
    fun `types that cross the same terrains share their grid, others do not`() {
        val built = mutableListOf<Map<Terrain, Double>>()
        val arena = asciiArena(". H .")
        val navigation = Navigation { traversal ->
            built += traversal
            NavGrid.of(arena.arena, traversal)
        }
        val footman = TestDefinitions.footman

        val paths = navigation.pathsOf(footman)
        navigation.pathsOf(footman.copy(id = "wide", radius = 1.0))
        navigation.pathsOf(footman.copy(id = "climber", traversal = climber))

        assertSame(paths, navigation.pathsOf(footman))
        assertEquals(listOf(emptyMap(), climber), built)
    }

    @Test
    fun `on random grids a route exists exactly when one can be found, and none is cheaper`() {
        val rng = Rng(7)
        var found = 0
        repeat(200) { case ->
            val text = (0 until SIZE).joinToString("\n") {
                (0 until SIZE).joinToString(" ") { listOf(".", ".", ".", "#", "~")[rng.nextInt(5)] }
            }
            val swimmer = mapOf(Terrain.WATER to 2.5)
            val arena = asciiArena(text)
            val unit = TestDefinitions.footman.copy(traversal = swimmer)
            val paths = arena.navigation.pathsOf(unit)
            val grid = arena.gridFor(swimmer)
            val open = (0 until SIZE * SIZE).filter { grid.cell(it % SIZE, it / SIZE).walkable }
            val start = open.first()
            val goal = open.last()
            val expected = cheapest(grid, start, goal)

            val leads = paths.leads(start.x, start.z, within(goal.x, goal.z, 0.0), Footing.GROUND)

            assertEquals(expected != null, leads, "case $case\n$text")
            if (expected == null) return@repeat
            found += 1
            val stops = listOf(start.x to start.z) + paths.route(start.x, start.z, goal.x, goal.z) + (goal.x to goal.z)
            val cost = stops.zipWithNext().sumOf { (a, b) -> lineCost(grid, a, b) }
            assertTrue(cost <= expected + 1e-2, "case $case: $cost instead of $expected\n$text")
        }
        assertTrue(found > 50, "only $found grids with a way")
    }

    private val Int.x get() = this % SIZE + 0.5
    private val Int.z get() = this / SIZE + 0.5

    /** Every cost relaxed as many times as there are cells: slow, but plainly right. */
    private fun cheapest(grid: NavGrid, start: Int, goal: Int): Double? {
        val steps = (0 until SIZE * SIZE).flatMap { stepsFrom(grid, it) }
        val costs = DoubleArray(SIZE * SIZE) { Double.POSITIVE_INFINITY }
        costs[start] = 0.0
        repeat(SIZE * SIZE) {
            for ((from, to, cost) in steps) costs[to] = minOf(costs[to], costs[from] + cost)
        }
        return costs[goal].takeIf { it < Double.POSITIVE_INFINITY }
    }

    private fun stepsFrom(grid: NavGrid, cell: Int): List<Triple<Int, Int, Double>> {
        fun cost(i: Int, j: Int): Double {
            val inside = i in 0 until SIZE && j in 0 until SIZE && grid.cell(i, j).walkable
            return if (inside) grid.cell(i, j).cost / 10.0 else Double.POSITIVE_INFINITY
        }
        val i = cell % SIZE
        val j = cell / SIZE
        val sides = (-1..1).flatMap { dj -> (-1..1).map { di -> di to dj } } - (0 to 0)
        return sides.mapNotNull { (di, dj) ->
            val each = (cost(i, j) + cost(i + di, j + dj)) / 2
            val blocked = di != 0 && dj != 0 && maxOf(cost(i + di, j), cost(i, j + dj)) > each
            val length = sqrt((di * di + dj * dj).toDouble())
            Triple(cell, (j + dj) * SIZE + i + di, length * each).takeIf { each < Double.POSITIVE_INFINITY && !blocked }
        }
    }

    private fun lineCost(grid: NavGrid, a: Pair<Double, Double>, b: Pair<Double, Double>): Double {
        val steps = 1000
        val length = hypot(b.first - a.first, b.second - a.second)
        return (0 until steps).sumOf { k ->
            val t = (k + 0.5) / steps
            val x = a.first + (b.first - a.first) * t
            val z = a.second + (b.second - a.second) * t
            assertTrue(grid.isValid(x, z, 0.39), "through a wall at ($x, $z)")
            grid.costAt(x, z) * length / steps
        }
    }

    private companion object {
        const val SIZE = 9

        /** A long wall, open at its west end only. */
        val FAR = listOf(". " + ". ".repeat(29), ". " + "# ".repeat(29), ". " + ". ".repeat(29)).joinToString("\n")
    }
}
