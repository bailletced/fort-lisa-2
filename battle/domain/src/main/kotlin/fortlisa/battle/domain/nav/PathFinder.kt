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

    // Of the current search.
    private var goal = 0
    private var route = Route()

    private var path = IntArray(0)

    /**
     * Replaces [route] by the cheapest way from [start] to a cell within its arrival distance, or to [goal], the cell
     * nearest to where it heads, which a path joins.
     */
    fun find(start: Int, goal: Int, route: Route) {
        search += 1
        queue.clear()
        this.goal = goal
        this.route = route
        record(start, from = start, cost = 0.0)
        var cell = nextCell(start)
        while (cell != goal && !isArrival(cell)) {
            done[cell] = true
            visitNeighbours(cell)
            cell = nextCell(start)
        }
        straighten(start, cell)
        // Another unit may stand on that cell: going on to the goal, this one finds its place beside it.
        if (cell != goal && lines.costBetween(cell, goal) < Double.POSITIVE_INFINITY) route.add(goal)
    }

    private fun isArrival(cell: Int): Boolean =
        distanceTo(cell) <= route.goal.arrivalDistance && route.goal.accepts(cells.footings[cell])

    private fun distanceTo(cell: Int): Double =
        distance(cells.centreX(cell), cells.centreZ(cell), route.goal.x, route.goal.z)

    /** The cheapest cell not yet done: a cell reached again at a lower cost is still queued at the higher one. */
    private fun nextCell(start: Int): Int {
        var cell: Int
        do {
            check(!queue.isEmpty()) { "no path from cell $start to cell $goal" }
            cell = queue.poll()
        } while (done[cell])
        return cell
    }

    private fun visitNeighbours(cell: Int) {
        for (dj in -1..1) {
            for (di in -1..1) if (di != 0 || dj != 0) step(cell, di, dj)
        }
    }

    private fun step(cell: Int, di: Int, dj: Int) {
        val i = cell % sizeX
        val j = cell / sizeX
        val neighbour = (j + dj) * sizeX + i + di
        if (!cells.fits(i + di, j + dj) || !cells.footings.areJoined(cell, neighbour)) return
        val cost = (cells.cost(cell) + cells.cost(neighbour)) / 2.0
        val diagonal = di != 0 && dj != 0
        if (diagonal && !isDiagonalFree(cell, neighbour, cost)) return
        val length = if (diagonal) DIAGONAL else 1.0
        record(neighbour, from = cell, costSoFar[cell] + length * cost + cells.footings.climbCost(cell, neighbour))
    }

    /** A diagonal step also grazes the two cells beside it: they must not block it, nor cost more than it does. */
    private fun isDiagonalFree(from: Int, to: Int, cost: Double): Boolean {
        for (side in 0..1) {
            val i = (if (side == 0) from else to) % sizeX
            val j = (if (side == 0) to else from) / sizeX
            val beside = j * sizeX + i
            val isJoined = cells.footings.areJoined(from, beside) && cells.footings.areJoined(beside, to)
            if (!cells.fits(i, j) || !isJoined || cells.cost(beside) > cost) return false
        }
        return true
    }

    private fun record(cell: Int, from: Int, cost: Double) {
        if (visit[cell] == search && cost >= costSoFar[cell]) return
        visit[cell] = search
        done[cell] = false
        costSoFar[cell] = cost
        cameFrom[cell] = from
        queue.add(cell, cost + distanceLeft(cell))
    }

    /**
     * Never more than the real cost, since no terrain costs less than 1 per block and the way may end short of the
     * centre by the arrival distance: the path found is the cheapest.
     */
    private fun distanceLeft(cell: Int): Double {
        val dx = EngineMath.abs(cells.centreX(cell) - route.goal.x)
        val dz = EngineMath.abs(cells.centreZ(cell) - route.goal.z)
        val steps = EngineMath.max(dx, dz) + (DIAGONAL - 1.0) * EngineMath.min(dx, dz)
        val short = EngineMath.max(route.goal.arrivalDistance, distanceTo(goal)) * LONGEST_IN_STEPS
        return EngineMath.max(steps - short, 0.0)
    }

    /**
     * Keeps [start], which the unit may have to join first, and the cells where the path turns: those a straight line
     * cannot skip without costing more.
     */
    private fun straighten(start: Int, end: Int) {
        val length = readPath(start, end)
        route.clear()
        route.add(start)
        var anchor = start
        for (k in 1 until length) {
            val cell = path[k]
            if (lines.costBetween(anchor, cell) > costSoFar[cell] - costSoFar[anchor] + StraightLines.ROUNDING) {
                anchor = path[k - 1]
                if (anchor != start) route.add(anchor)
            }
        }
        if (end != start) route.add(end)
    }

    /** Fills [path] from [start] to [end], both included; returns its length. */
    private fun readPath(start: Int, end: Int): Int {
        var length = 1
        var cell = end
        while (cell != start) {
            cell = cameFrom[cell]
            length += 1
        }
        if (path.size < length) path = IntArray(length * 2)
        cell = end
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

        /** What a block takes at most in straight and diagonal steps, rounded up: √(4 − 2√2) = 1.08239… */
        const val LONGEST_IN_STEPS = 1.0824
    }
}
