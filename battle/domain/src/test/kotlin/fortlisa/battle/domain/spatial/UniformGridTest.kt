package fortlisa.battle.domain.spatial

import fortlisa.battle.domain.random.Rng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The grid's promise: every point near the disc, in ascending order, no excluded point, and not every point. */
class UniformGridTest {
    private fun candidates(grid: UniformGrid, x: Double, z: Double, radius: Double): List<Int> =
        List(grid.query(x, z, radius)) { grid.candidate(it) }

    @Test
    fun `a query lists every included point within the radius, in ascending order, and no excluded one`() {
        val rng = Rng(11L)
        val count = 400
        // Some points stray beyond the 40 x 30 arena: they must still be found.
        val xs = DoubleArray(count) { rng.nextDouble() * 46.0 - 3.0 }
        val zs = DoubleArray(count) { rng.nextDouble() * 36.0 - 3.0 }
        val included = BooleanArray(count) { it % 7 != 0 }
        val grid = UniformGrid(40, 30)
        grid.rebuild(xs, zs, included, count)

        repeat(1_000) { _ ->
            val x = rng.nextDouble() * 50.0 - 5.0
            val z = rng.nextDouble() * 40.0 - 5.0
            val radius = rng.nextDouble() * 8.0
            val listed = candidates(grid, x, z, radius)
            val within = (0 until count).filter { p ->
                included[p] && (xs[p] - x) * (xs[p] - x) + (zs[p] - z) * (zs[p] - z) < radius * radius
            }

            assertEquals(listed.sorted(), listed, "ascending")
            assertTrue(listed.containsAll(within), "every point within $radius of ($x, $z)")
            assertTrue(listed.all { included[it] }, "no excluded point")
        }
    }

    @Test
    fun `points far apart are not listed by a small query around one of them`() {
        val grid = UniformGrid(100, 100)
        val xs = doubleArrayOf(0.5, 30.5, 99.5, 99.5, 0.5, 0.5)
        val zs = doubleArrayOf(0.5, 0.5, 0.5, 99.5, 30.5, 99.5)
        grid.rebuild(xs, zs, BooleanArray(6) { true }, 6)

        assertEquals(listOf(0), candidates(grid, 0.5, 0.5, 0.5))
        assertEquals(listOf(1), candidates(grid, 30.5, 0.5, 0.5))
        assertEquals(listOf(2), candidates(grid, 99.5, 0.5, 0.5))
        assertEquals(listOf(3), candidates(grid, 99.5, 99.5, 0.5))
        assertEquals(listOf(4), candidates(grid, 0.5, 30.5, 0.5))
        assertEquals(listOf(5), candidates(grid, 0.5, 99.5, 0.5))
    }

    @Test
    fun `a rebuild with more points than before grows the grid`() {
        val grid = UniformGrid(10, 10)
        grid.rebuild(doubleArrayOf(1.0), doubleArrayOf(1.0), booleanArrayOf(true), 1)

        grid.rebuild(doubleArrayOf(1.0, 1.5, 9.0), doubleArrayOf(1.0, 1.5, 9.0), booleanArrayOf(true, true, true), 3)

        assertTrue(candidates(grid, 1.0, 1.0, 1.0).containsAll(listOf(0, 1)))
    }
}
