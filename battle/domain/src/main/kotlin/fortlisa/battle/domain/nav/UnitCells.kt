package fortlisa.battle.domain.nav

import fortlisa.battle.domain.math.EngineMath

/**
 * The [grid] as units of [radius] see it: the cells they fit in, and which of them a path joins (engine.md §8,
 * "Chemin").
 */
internal class UnitCells(val grid: NavGrid, radius: Double) {
    val count: Int = grid.sizeX * grid.sizeZ
    private val fits = BooleanArray(count) {
        val x = it % grid.sizeX + CENTRE
        val z = it / grid.sizeX + CENTRE
        grid.isValid(x, z, radius + MARGIN)
    }
    val footings = Footings(grid)

    /** Cells of the same region are joined by a path. */
    private val regions = IntArray(count) { NONE }

    init {
        val stack = IntArray(count)
        for (cell in 0 until count) if (fits[cell] && regions[cell] == NONE) fillRegion(cell, stack)
    }

    /** By cell: a unit that stands there finds a cell to leave from. */
    private val hasStart = BooleanArray(count) { startAt(centreX(it), centreZ(it), footings[it]) != NONE }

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
                val neighbour = j * grid.sizeX + i
                if (!fits(i, j) || regions[neighbour] != NONE || !footings.areJoined(cell, neighbour)) continue
                regions[neighbour] = first
                stack[size++] = neighbour
            }
        }
    }

    fun fits(i: Int, j: Int): Boolean = i in 0 until grid.sizeX && j in 0 until grid.sizeZ && fits[j * grid.sizeX + i]

    /** Per block, 1 on the ground. */
    fun cost(cell: Int): Double = grid.costAt(centreX(cell), centreZ(cell))

    fun centreX(cell: Int): Double = cell % grid.sizeX + CENTRE

    fun centreZ(cell: Int): Double = cell / grid.sizeX + CENTRE

    /** The cell a unit at (x, z) leaves from: its own, or the nearest around it if it stands too near an obstacle. */
    fun startAt(x: Double, z: Double, footing: Footing): Int {
        val i = cellIndex(x)
        val j = cellIndex(z)
        if (isStart(i, j, footing)) return j * grid.sizeX + i
        var best = NONE
        var bestDistance = Double.MAX_VALUE
        for (side in 0 until AROUND) {
            val cellI = i + side % SQUARE - 1
            val cellJ = j + side / SQUARE - 1
            val distance = distance(x, z, cellI + CENTRE, cellJ + CENTRE)
            if (distance < bestDistance && isStart(cellI, cellJ, footing)) {
                best = cellJ * grid.sizeX + cellI
                bestDistance = distance
            }
        }
        return best
    }

    /** A unit may start from the ladder it is on. */
    private fun isStart(i: Int, j: Int, footing: Footing): Boolean =
        fits(i, j) && footing.fits(footings[j * grid.sizeX + i])

    /** False where a wide unit fits but would be stuck, too far from any cell: no way may go through (x, z). */
    fun canLeave(x: Double, z: Double): Boolean = hasStart[cellIndex(z) * grid.sizeX + cellIndex(x)]

    /**
     * Where to go from [start] to be at [goal]: its cell, else the nearest one whose centre is within its arrival
     * distance. [NONE] if no path leads there.
     */
    fun goalFor(start: Int, goal: Goal): Int {
        if (start == NONE) return NONE
        val around = EngineMath.ceil(goal.arrivalDistance).toInt()
        val near = regionCells.isAnyAround(regions[start], cellIndex(goal.x), cellIndex(goal.z), around)
        return if (near) nearest(goal, regions[start], around) else NONE
    }

    /**
     * The cell of [goal], else the nearest one within its arrival distance, among those up to [around] cells aside. On
     * a tie, the lowest index.
     */
    private fun nearest(goal: Goal, region: Int, around: Int): Int {
        val i = cellIndex(goal.x)
        val j = cellIndex(goal.z)
        if (isIn(region, i, j, goal)) return j * grid.sizeX + i
        var best = NONE
        var bestDistance = Double.MAX_VALUE
        for (cellJ in j - around..j + around) {
            for (cellI in i - around..i + around) {
                if (!isIn(region, cellI, cellJ, goal)) continue
                val distance = distance(goal.x, goal.z, cellI + CENTRE, cellJ + CENTRE)
                if (distance <= goal.arrivalDistance && distance < bestDistance) {
                    best = cellJ * grid.sizeX + cellI
                    bestDistance = distance
                }
            }
        }
        return best
    }

    private fun isIn(region: Int, i: Int, j: Int, goal: Goal): Boolean {
        val cell = j * grid.sizeX + i
        return fits(i, j) && regions[cell] == region && goal.accepts(footings[cell])
    }

    companion object {
        /** No cell, no region. */
        const val NONE = -1

        /** The cells looked at to find a start: a square of this side, and how many they are. */
        private const val SQUARE = 3
        private const val AROUND = 9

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

private fun cellIndex(position: Double): Int = EngineMath.floor(position).toInt()
