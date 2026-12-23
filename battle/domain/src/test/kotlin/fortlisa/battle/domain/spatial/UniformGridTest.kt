package fortlisa.battle.domain.spatial

import kotlin.test.Test
import kotlin.test.assertEquals

/** The grid's promise: every point near the disc, in ascending order, and not much else. */
class UniformGridTest {
    private fun candidates(grid: UniformGrid, x: Double, z: Double, radius: Double): List<Int> =
        List(grid.query(x, z, radius)) { grid.candidate(it) }

    @Test
    fun `a query lists only the points of the buckets around the disc`() {
        val grid = UniformGrid(20, 20)
        val xs = doubleArrayOf(19.0, 1.0, 10.5, 10.0, 19.0)
        val zs = doubleArrayOf(19.0, 1.0, 10.5, 1.0, 10.5)
        grid.rebuild(xs, zs, booleanArrayOf(true, true, true, true, true), 5)

        assertEquals(listOf(1), candidates(grid, 1.0, 1.0, 0.5))
        assertEquals(listOf(2), candidates(grid, 10.5, 10.5, 1.0))
        assertEquals(listOf(0), candidates(grid, 19.5, 19.5, 0.5))
        assertEquals(listOf(1, 3), candidates(grid, 5.0, 1.0, 5.5))
    }

    @Test
    fun `excluded points are never listed and the whole arena lists the rest in ascending order`() {
        val grid = UniformGrid(20, 20)
        val xs = doubleArrayOf(19.0, 1.0, 10.5, 10.0)
        val zs = doubleArrayOf(19.0, 1.0, 10.5, 1.0)
        grid.rebuild(xs, zs, booleanArrayOf(true, true, false, true), 4)

        assertEquals(listOf(0, 1, 3), candidates(grid, 10.0, 10.0, 30.0))
    }

    @Test
    fun `points beyond the arena land in the nearest edge bucket`() {
        val grid = UniformGrid(10, 10)
        grid.rebuild(doubleArrayOf(-4.0, 14.0), doubleArrayOf(5.0, 5.0), booleanArrayOf(true, true), 2)

        assertEquals(listOf(0), candidates(grid, 0.5, 5.0, 0.5))
        assertEquals(listOf(1), candidates(grid, 9.5, 5.0, 0.5))
    }

    @Test
    fun `a rebuild with more points than before grows the grid`() {
        val grid = UniformGrid(10, 10)
        grid.rebuild(doubleArrayOf(1.0), doubleArrayOf(1.0), booleanArrayOf(true), 1)

        grid.rebuild(doubleArrayOf(1.0, 1.5, 9.0), doubleArrayOf(1.0, 1.5, 9.0), booleanArrayOf(true, true, true), 3)

        assertEquals(listOf(0, 1), candidates(grid, 1.0, 1.0, 1.0))
    }
}
