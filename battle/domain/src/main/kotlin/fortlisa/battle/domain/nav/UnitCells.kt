package fortlisa.battle.domain.nav

import fortlisa.battle.domain.math.EngineMath

/**
 * The [grid] as units of [radius] see it: the cells they fit in, and which of them a path joins (engine.md §8,
 * "Chemin").
 */
internal class UnitCells(val grid: NavGrid, radius: Double) {
    val count: Int = grid.sizeX * grid.sizeZ
    private val fits = BooleanArray(count) {
        grid.isValid(it % grid.sizeX + CENTRE, it / grid.sizeX + CENTRE, radius + MARGIN)
    }

    /** Cells of the same region are joined by a path. */
    private val regions = IntArray(count) { NONE }

    init {
        val stack = IntArray(count)
        for (cell in 0 until count) if (fits[cell] && regions[cell] == NONE) fillRegion(cell, stack)
    }

    /** By cell: a unit that stands there finds a cell to leave from. */
    private val hasStart = BooleanArray(count) { startAt(it % grid.sizeX + CENTRE, it / grid.sizeX + CENTRE) != NONE }

    private val regionCells = RegionCells(regions, grid.sizeX, grid.sizeZ)

    /** Diagonal steps need both cells beside them, so that they join nothing more: four neighbours are enough. */
    private fun fillRegion(first: Int, stack: IntArray) {
        var size = 0
        regions[first] = first
        stack[size++] = first
        while (size > 0) {
            val cell = stack[--size]
            for (side in 0 until SIDES) {
                val i = cell % grid.sizeX + SIDE_I[side]
                val j = cell / grid.sizeX + SIDE_J[side]
                if (!fits(i, j) || regions[j * grid.sizeX + i] != NONE) continue
                regions[j * grid.sizeX + i] = first
                stack[size++] = j * grid.sizeX + i
            }
        }
    }

    fun fits(i: Int, j: Int): Boolean = i in 0 until grid.sizeX && j in 0 until grid.sizeZ && fits[j * grid.sizeX + i]

    /** Per block, 1 on the ground. */
    fun cost(cell: Int): Double = grid.costAt(centreX(cell), centreZ(cell))

    fun centreX(cell: Int): Double = cell % grid.sizeX + CENTRE

    fun centreZ(cell: Int): Double = cell / grid.sizeX + CENTRE

    /** The cell a unit at (x, z) leaves from: its own, or the nearest around it if it stands too near an obstacle. */
    fun startAt(x: Double, z: Double): Int = nearest(x, z, ANY_REGION, maxDistance = Double.MAX_VALUE, around = 1)

    /** False where a wide unit fits but would be stuck, too far from any cell: no way may go through (x, z). */
    fun canLeave(x: Double, z: Double): Boolean = hasStart[cellIndex(z) * grid.sizeX + cellIndex(x)]

    /**
     * Where to go from [start] to be at (x, z): its cell, else the nearest one whose centre is within
     * [arrivalDistance] of it. [NONE] if no path leads there.
     */
    fun goalFor(start: Int, x: Double, z: Double, arrivalDistance: Double): Int {
        if (start == NONE) return NONE
        val around = EngineMath.ceil(arrivalDistance).toInt()
        val near = regionCells.isAnyAround(regions[start], cellIndex(x), cellIndex(z), around)
        return if (near) nearest(x, z, regions[start], arrivalDistance, around) else NONE
    }

    /**
     * The cell of (x, z), else the nearest one at most [maxDistance] away, among those up to [around] cells aside. On
     * a tie, the lowest index.
     */
    private fun nearest(x: Double, z: Double, region: Int, maxDistance: Double, around: Int): Int {
        val i = cellIndex(x)
        val j = cellIndex(z)
        if (isIn(region, i, j)) return j * grid.sizeX + i
        var best = NONE
        var bestDistance = Double.MAX_VALUE
        for (cellJ in j - around..j + around) {
            for (cellI in i - around..i + around) {
                if (!isIn(region, cellI, cellJ)) continue
                val distance = distance(x, z, cellI + CENTRE, cellJ + CENTRE)
                if (distance <= maxDistance && distance < bestDistance) {
                    best = cellJ * grid.sizeX + cellI
                    bestDistance = distance
                }
            }
        }
        return best
    }

    private fun cellIndex(position: Double): Int = EngineMath.floor(position).toInt()

    private fun isIn(region: Int, i: Int, j: Int): Boolean =
        fits(i, j) && (region == ANY_REGION || regions[j * grid.sizeX + i] == region)

    companion object {
        /** No cell, no region. */
        const val NONE = -1
        private const val ANY_REGION = -2

        /**
         * Added to the radius, in blocks: a unit exactly as wide as a passage could only enter it at an exact
         * position, which rounding forbids.
         */
        private const val MARGIN = 0.01
        private const val CENTRE = 0.5
        private const val SIDES = 4
        private val SIDE_I = intArrayOf(1, -1, 0, 0)
        private val SIDE_J = intArrayOf(0, 0, 1, -1)
    }
}
