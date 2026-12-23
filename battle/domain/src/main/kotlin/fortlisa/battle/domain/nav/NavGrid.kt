package fortlisa.battle.domain.nav

import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.math.EngineMath

// contracts.md C1b: J0 implements flat, cell and isValid; stream B owns this file afterwards.

data class NavCell(val walkable: Boolean, val floorY: Double, val cost: Int, val clearance: Double)

/** Cell (i, j) covers [i, i+1) × [j, j+1); index = j * sizeX + i (engine.md §1). */
class NavGrid(val sizeX: Int, val sizeZ: Int, cells: Array<NavCell>) {
    private val cells: Array<NavCell> = cells.copyOf()

    init {
        require(cells.size == sizeX * sizeZ) { "expected ${sizeX * sizeZ} cells, got ${cells.size}" }
    }

    /**
     * Exact clearance of each cell, recomputed from walkability (squares beyond the grid included) rather than
     * read from NavCell.clearance: the fast path of isValid must never trust a value it cannot check.
     */
    private val clearances: DoubleArray = run {
        val blocked = this.cells.indices.filter { !this.cells[it].walkable }.toIntArray()
        DoubleArray(sizeX * sizeZ) { index ->
            if (this.cells[index].walkable) exactClearance(index % sizeX, index / sizeX, blocked) else 0.0
        }
    }

    fun cell(i: Int, j: Int): NavCell {
        require(i in 0 until sizeX && j in 0 until sizeZ) { "cell ($i, $j) outside the ${sizeX}x$sizeZ grid" }
        return cells[j * sizeX + i]
    }

    /**
     * engine.md §1, "Position valide": the centre's cell is walkable, and the distance from the centre to every
     * non-walkable square is ≥ radius. Outside the grid counts as non-walkable.
     *
     * Fast path: a point of the cell is at most half a diagonal from its centre, so every blocked square is at
     * least `clearance − HALF_DIAGONAL_BOUND` away (triangle inequality). The bound exceeds √0.5 by far more than
     * any rounding error, so the fast path answers exactly as the square-by-square scan would.
     */
    fun isValid(x: Double, z: Double, radius: Double): Boolean {
        val i = EngineMath.floor(x).toInt()
        val j = EngineMath.floor(z).toInt()
        return when {
            !walkable(i, j) -> false
            radius + HALF_DIAGONAL_BOUND <= clearances[j * sizeX + i] -> true
            else -> !blockedWithin(x, z, radius)
        }
    }

    /** Only squares that intersect the bounding box of the disc can be closer than radius. */
    private fun blockedWithin(x: Double, z: Double, radius: Double): Boolean {
        for (j in EngineMath.floor(z - radius).toInt()..EngineMath.floor(z + radius).toInt()) {
            for (i in EngineMath.floor(x - radius).toInt()..EngineMath.floor(x + radius).toInt()) {
                if (!walkable(i, j) && distanceToSquare(x, z, i, j) < radius) return true
            }
        }
        return false
    }

    private fun walkable(i: Int, j: Int): Boolean =
        i in 0 until sizeX && j in 0 until sizeZ && cells[j * sizeX + i].walkable

    /** Distance from the centre of (i, j) to the nearest non-walkable square; built once, outside the hot loop. */
    private fun exactClearance(i: Int, j: Int, blocked: IntArray): Double {
        val cx = i + CENTRE
        val cz = j + CENTRE
        // The squares just beyond each side of the grid.
        var best = EngineMath.min(EngineMath.min(cx, sizeX - cx), EngineMath.min(cz, sizeZ - cz))
        for (index in blocked) best = EngineMath.min(best, distanceToSquare(cx, cz, index % sizeX, index / sizeX))
        return best
    }

    private fun distanceToSquare(x: Double, z: Double, i: Int, j: Int): Double {
        val dx = EngineMath.max(EngineMath.max(i - x, x - (i + 1)), 0.0)
        val dz = EngineMath.max(EngineMath.max(j - z, z - (j + 1)), 0.0)
        return EngineMath.sqrt(dx * dx + dz * dz)
    }

    companion object {
        private const val DEFAULT_COST = 10
        private const val CENTRE = 0.5

        /** √0.5 = 0.70710678…, rounded up with a margin of 9e-5 that dwarfs any rounding error. */
        private const val HALF_DIAGONAL_BOUND = 0.7072

        /** engine.md §8, "Grille": the outer ring is not walkable, the rest is. */
        fun flat(arena: ArenaDef): NavGrid {
            val sizeX = arena.sizeX
            val sizeZ = arena.sizeZ
            val floorY = arena.floorY.toDouble()
            val cells = Array(sizeX * sizeZ) { index ->
                val i = index % sizeX
                val j = index / sizeX
                val ring = i == 0 || j == 0 || i == sizeX - 1 || j == sizeZ - 1
                // Distance from the cell centre to the nearest ring square, along the closest axis.
                val clearance = if (ring) 0.0 else minOf(i - 0.5, sizeX - i - 1.5, j - 0.5, sizeZ - j - 1.5)
                NavCell(walkable = !ring, floorY = floorY, cost = DEFAULT_COST, clearance = clearance)
            }
            return NavGrid(sizeX, sizeZ, cells)
        }
    }
}
