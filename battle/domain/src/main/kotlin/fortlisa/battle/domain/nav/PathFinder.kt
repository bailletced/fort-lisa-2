package fortlisa.battle.domain.nav

import fortlisa.battle.domain.math.EngineMath

/**
 * A* over the cells where a unit type fits (engine.md §8, "Chemin"). Its buffers are reused, a search only resets the
 * cells it reads: `visit` tells in which search a cell was last reached.
 */
internal class PathFinder(private val cells: UnitCells, private val lines: StraightLines) {
    private val sizeX = cells.grid.sizeX
    private val costSoFar = DoubleArray(cells.count)
    private val cameFrom = IntArray(cells.count)
    private val visit = IntArray(cells.count)
    private val done = BooleanArray(cells.count)
    private val queue = CellQueue(FIRST_CAPACITY)
    private var search = 0
    private var path = IntArray(0)

    /** Replaces [route] by the cheapest way from [start] to [goal], two cells that a path joins. */
    fun find(start: Int, goal: Int, route: Route) {
        search += 1
        queue.clear()
        record(start, from = start, cost = 0.0, goal)
        var cell = nextCell(start, goal)
        while (cell != goal) {
            done[cell] = true
            visitNeighbours(cell, goal)
            cell = nextCell(start, goal)
        }
        straighten(start, goal, route)
    }

    /** The cheapest cell not yet done: a cell reached again at a lower cost is still queued at the higher one. */
    private fun nextCell(start: Int, goal: Int): Int {
        var cell: Int
        do {
            check(!queue.isEmpty()) { "no path from cell $start to cell $goal" }
            cell = queue.poll()
        } while (done[cell])
        return cell
    }

    private fun visitNeighbours(cell: Int, goal: Int) {
        for (dj in -1..1) {
            for (di in -1..1) if (di != 0 || dj != 0) step(cell, di, dj, goal)
        }
    }

    private fun step(cell: Int, di: Int, dj: Int, goal: Int) {
        val i = cell % sizeX
        val j = cell / sizeX
        if (!cells.fits(i + di, j + dj)) return
        val neighbour = (j + dj) * sizeX + i + di
        val cost = (cells.cost(cell) + cells.cost(neighbour)) / 2.0
        val diagonal = di != 0 && dj != 0
        if (diagonal && !(isFree(i + di, j, cost) && isFree(i, j + dj, cost))) return
        record(neighbour, from = cell, costSoFar[cell] + if (diagonal) DIAGONAL * cost else cost, goal)
    }

    /** A diagonal step also grazes the two cells beside it: they must not block it, nor cost more than it does. */
    private fun isFree(i: Int, j: Int, cost: Double): Boolean = cells.fits(i, j) && cells.cost(j * sizeX + i) <= cost

    private fun record(cell: Int, from: Int, cost: Double, goal: Int) {
        if (visit[cell] == search && cost >= costSoFar[cell]) return
        visit[cell] = search
        done[cell] = false
        costSoFar[cell] = cost
        cameFrom[cell] = from
        queue.add(cell, cost + distanceLeft(cell, goal))
    }

    /** Never more than the real cost, since no terrain costs less than 1 per block: the path found is the cheapest. */
    private fun distanceLeft(cell: Int, goal: Int): Double {
        val di = EngineMath.abs((cell % sizeX - goal % sizeX).toDouble())
        val dj = EngineMath.abs((cell / sizeX - goal / sizeX).toDouble())
        return EngineMath.max(di, dj) + (DIAGONAL - 1.0) * EngineMath.min(di, dj)
    }

    /**
     * Keeps [start], which the unit may have to join first, and the cells where the path turns: those a straight line
     * cannot skip without costing more.
     */
    private fun straighten(start: Int, goal: Int, route: Route) {
        val length = readPath(start, goal)
        route.clear()
        route.add(start)
        var anchor = start
        for (k in 1 until length) {
            val cell = path[k]
            val straight =
                lines.cost(cells.centreX(anchor), cells.centreZ(anchor), cells.centreX(cell), cells.centreZ(cell))
            if (straight > costSoFar[cell] - costSoFar[anchor] + StraightLines.ROUNDING) {
                anchor = path[k - 1]
                if (anchor != start) route.add(anchor)
            }
        }
        if (goal != start) route.add(goal)
    }

    /** Fills [path] from [start] to [goal], both included; returns its length. */
    private fun readPath(start: Int, goal: Int): Int {
        var length = 1
        var cell = goal
        while (cell != start) {
            cell = cameFrom[cell]
            length += 1
        }
        if (path.size < length) path = IntArray(length * 2)
        cell = goal
        for (k in length - 1 downTo 0) {
            path[k] = cell
            cell = cameFrom[cell]
        }
        return length
    }

    private companion object {
        const val FIRST_CAPACITY = 256

        /** √2. */
        const val DIAGONAL = 1.4142135623730951
    }
}
