package fortlisa.battle.domain.nav

import fortlisa.battle.domain.math.EngineMath

/**
 * The [grid] as units of [radius] see it: the cells they fit in, and which of them a path joins (engine.md §8,
 * "Chemin").
 */
internal class UnitCells(val grid: NavGrid, radius: Double) {
    val count: Int = grid.sizeX * grid.sizeZ
    private val fits = BooleanArray(count) {
        grid.isValid(it % grid.sizeX + CENTRE, it / grid.sizeX + CENTRE, radius)
    }

    /** Cells of the same region are joined by a path. */
    private val regions = IntArray(count) { NONE }

    init {
        val stack = IntArray(count)
        for (cell in 0 until count) if (fits[cell] && regions[cell] == NONE) fillRegion(cell, stack)
    }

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
    fun startAt(x: Double, z: Double): Int = nearest(x, z, reach = 0.0, region = NONE, around = 1)

    /**
     * Where to go from [start] to be at (x, z): its cell, else the nearest one whose centre is within [reach] of it.
     * [NONE] if no path leads there.
     */
    fun goalFor(start: Int, x: Double, z: Double, reach: Double): Int {
        if (start == NONE) return NONE
        val around = EngineMath.ceil(reach).toInt()
        return nearest(x, z, reach, regions[start], around)
    }

    private fun nearest(x: Double, z: Double, reach: Double, region: Int, around: Int): Int {
        val i = EngineMath.floor(x).toInt()
        val j = EngineMath.floor(z).toInt()
        if (fits(i, j) && isIn(region, j * grid.sizeX + i)) return j * grid.sizeX + i
        var best = NONE
        var bestDistance = if (reach > 0.0) reach else Double.MAX_VALUE
        for (cellJ in j - around..j + around) {
            for (cellI in i - around..i + around) {
                val cell = cellJ * grid.sizeX + cellI
                if (!fits(cellI, cellJ) || !isIn(region, cell)) continue
                val distance = distance(x, z, centreX(cell), centreZ(cell))
                if (distance < bestDistance || (distance == bestDistance && best == NONE)) {
                    best = cell
                    bestDistance = distance
                }
            }
        }
        return best
    }

    private fun isIn(region: Int, cell: Int): Boolean = region == NONE || regions[cell] == region

    companion object {
        /** No cell, no region. */
        const val NONE = -1
        private const val CENTRE = 0.5
        private const val SIDES = 4
        private val SIDE_I = intArrayOf(1, -1, 0, 0)
        private val SIDE_J = intArrayOf(0, 0, 1, -1)
    }
}
