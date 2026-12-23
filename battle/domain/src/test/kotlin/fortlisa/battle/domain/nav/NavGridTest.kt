package fortlisa.battle.domain.nav

import fortlisa.battle.domain.fixtures.TestDefinitions
import fortlisa.battle.domain.fixtures.asciiArena
import fortlisa.battle.domain.random.Rng
import kotlin.math.floor
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NavGridTest {
    private val grid = NavGrid.flat(TestDefinitions.flatSmall.copy(sizeX = 10, sizeZ = 8))

    @Test
    fun `the outer ring is not walkable and the rest is`() {
        assertFalse(grid.cell(0, 3).walkable)
        assertFalse(grid.cell(9, 3).walkable)
        assertFalse(grid.cell(4, 0).walkable)
        assertFalse(grid.cell(4, 7).walkable)
        assertTrue(grid.cell(1, 1).walkable)
        assertTrue(grid.cell(8, 6).walkable)
    }

    @Test
    fun `cells carry the floor, the default cost and the clearance to the ring`() {
        assertEquals(NavCell(walkable = true, floorY = 64.0, cost = 10, clearance = 0.5), grid.cell(1, 4))
        assertEquals(1.5, grid.cell(3, 2).clearance)
        assertEquals(1.5, grid.cell(4, 5).clearance)
        assertEquals(2.5, grid.cell(4, 3).clearance)
        assertEquals(0.5, grid.cell(8, 3).clearance)
        assertEquals(0.5, grid.cell(4, 6).clearance)
        assertEquals(0.0, grid.cell(0, 0).clearance)
    }

    @Test
    fun `a position is valid when its cell is walkable and no blocked square is closer than the radius`() {
        assertTrue(grid.isValid(5.0, 4.0, 0.4))
        assertFalse(grid.isValid(0.5, 4.0, 0.0))
        assertTrue(grid.isValid(1.5, 4.0, 0.5)) // the disc's bounding box stops at x = 1: the ring is not scanned
        assertFalse(grid.isValid(1.49, 4.0, 0.5))
        assertFalse(grid.isValid(8.7, 4.0, 0.4)) // the ring square starts at x = 9
        assertTrue(grid.isValid(1.35, 1.35, 0.3))
        assertFalse(grid.isValid(1.35, 1.25, 0.3)) // 0.25 from the ring row j = 0
    }

    @Test
    fun `squares beyond the grid block like walls`() {
        val open = NavGrid(3, 3, Array(9) { NavCell(true, 64.0, 10, 1.0) })

        assertTrue(open.isValid(2.5, 1.5, 0.4))
        assertFalse(open.isValid(2.7, 1.5, 0.4)) // 0.3 from the square at i = 3
        assertFalse(open.isValid(1.5, 2.7, 0.4)) // 0.3 from the square at j = 3
        assertFalse(open.isValid(0.3, 1.5, 0.4)) // 0.3 from the square at i = -1
        assertFalse(open.isValid(1.5, 0.3, 0.4))
        assertTrue(open.isValid(0.5, 1.5, 0.4)) // column 0 is walkable here: only the outside blocks
        assertTrue(open.isValid(1.5, 0.5, 0.4))
    }

    @Test
    fun `a blocked square inside the bounding box but farther than the radius does not block`() {
        // Only (2, 2) is blocked.
        val cells = Array(9) { NavCell(walkable = it != 8, floorY = 64.0, cost = 10, clearance = 1.0) }
        val grid = NavGrid(3, 3, cells)

        assertTrue(grid.isValid(1.7, 1.7, 0.4)) // 0.42 from the corner of (2, 2)
        assertFalse(grid.isValid(1.8, 1.8, 0.4)) // 0.28
    }

    @Test
    fun `a blocked square exactly at the radius does not block`() {
        // Only (3, 3) is blocked; from (2.25, 2.0) its corner is at dx 0.75, dz 1.0: exactly 1.25, inside the box.
        val grid = NavGrid(5, 5, Array(25) { NavCell(walkable = it != 18, floorY = 64.0, cost = 10, clearance = 1.0) })

        assertTrue(grid.isValid(2.25, 2.0, 1.25))
        assertFalse(grid.isValid(2.3, 2.0, 1.25)) // 1.22
    }

    @Test
    fun `outside the grid nothing is valid`() {
        assertFalse(grid.isValid(-0.5, 4.0, 0.1))
        assertFalse(grid.isValid(4.0, 12.0, 0.1))
        assertFalse(grid.isValid(10.5, 4.0, 0.1))
    }

    @Test
    fun `cell rejects coordinates outside the grid`() {
        assertFailsWith<IllegalArgumentException> { grid.cell(10, 0) }
        assertFailsWith<IllegalArgumentException> { grid.cell(0, 8) }
        assertFailsWith<IllegalArgumentException> { grid.cell(0, -1) }
        assertFailsWith<IllegalArgumentException> { grid.cell(-1, 0) }
    }

    @Test
    fun `the grid needs exactly sizeX times sizeZ cells`() {
        val cell = NavCell(true, 64.0, 10, 1.0)

        assertFailsWith<IllegalArgumentException> { NavGrid(2, 2, arrayOf(cell)) }
        assertEquals(3, NavGrid(2, 3, Array(6) { cell }).sizeZ)
    }

    @Test
    fun `the grid keeps its own copy of the cells`() {
        val cells = Array(4) { NavCell(true, 64.0, 10, 1.0) }
        val own = NavGrid(2, 2, cells)
        cells[0] = NavCell(false, 64.0, 10, 0.0)

        assertTrue(own.cell(0, 0).walkable)
    }

    @Test
    fun `isValid agrees with the definition of a valid position everywhere, obstacles included`() {
        val nav = asciiArena(
            """
            # # # # # # # # # # # #
            # . . . . . . . . . . #
            # . . # # . . . . . . #
            # . . # . . . . # . . #
            # . . . . . . . . . . #
            # . . . . . # . . . . #
            # . . . . . . . . . . #
            # # # # # # # # # # # #
            """,
        ).nav
        val rng = Rng(7L)
        repeat(20_000) {
            val x = rng.nextDouble() * 13.0 - 0.5
            val z = rng.nextDouble() * 9.0 - 0.5
            val radius = rng.nextDouble() * 3.0

            assertEquals(byDefinition(nav, x, z, radius), nav.isValid(x, z, radius), "($x, $z, r = $radius)")
        }
    }

    @Test
    fun `a disc that touches the far corner of its own clear cell is judged square by square`() {
        // (3, 3) has clearance 2.5; from (3.875, 3.875) the ring square at i = 6 is 2.125 away.
        val nav = NavGrid.flat(TestDefinitions.flatSmall.copy(sizeX = 7, sizeZ = 7))

        assertTrue(nav.isValid(3.875, 3.875, 2.125))
        assertFalse(nav.isValid(3.875, 3.875, 2.126))
        assertTrue(nav.isValid(3.5, 3.5, 1.7))
    }

    @Test
    fun `on a grid taller than wide, the fast path reads the clearance of the right cell`() {
        // (2.5, 7.5) is 0.5 from the square beyond x = 3; the cell (1, 1) would have room for 0.7.
        val tall = NavGrid(3, 12, Array(36) { NavCell(walkable = true, floorY = 64.0, cost = 10, clearance = 1.5) })

        assertFalse(tall.isValid(2.5, 7.5, 0.7))
        assertTrue(tall.isValid(1.5, 7.5, 0.7))
    }

    @Test
    fun `isValid trusts the walkability of the cells, not their declared clearance`() {
        // Every cell claims a clearance of 9, but (2, 2) is blocked and the grid edge is near.
        val cells = Array(25) { NavCell(walkable = it != 12, floorY = 64.0, cost = 10, clearance = 9.0) }
        val grid = NavGrid(5, 5, cells)

        assertFalse(grid.isValid(1.5, 1.5, 0.8)) // 0.71 from the corner of (2, 2)
        assertFalse(grid.isValid(0.5, 3.5, 0.6)) // 0.5 from the square beyond x = 0
        assertTrue(grid.isValid(0.6, 0.6, 0.6))
    }

    /** engine.md §1, square by square: the centre's cell is walkable and no blocked square is closer than r. */
    private fun byDefinition(nav: NavGrid, x: Double, z: Double, radius: Double): Boolean {
        fun walkable(i: Int, j: Int) = i in 0 until nav.sizeX && j in 0 until nav.sizeZ && nav.cell(i, j).walkable
        fun blocksDisc(i: Int, j: Int): Boolean {
            val dx = maxOf(i - x, x - (i + 1), 0.0)
            val dz = maxOf(j - z, z - (j + 1), 0.0)
            return !walkable(i, j) && sqrt(dx * dx + dz * dz) < radius
        }
        val squares = (-4..nav.sizeZ + 3).flatMap { j -> (-4..nav.sizeX + 3).map { i -> i to j } }
        return walkable(floor(x).toInt(), floor(z).toInt()) && squares.none { (i, j) -> blocksDisc(i, j) }
    }
}
