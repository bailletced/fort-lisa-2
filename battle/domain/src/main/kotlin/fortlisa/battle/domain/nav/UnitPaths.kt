package fortlisa.battle.domain.nav

import fortlisa.battle.domain.math.EngineMath
import fortlisa.battle.domain.tuning.Tuning

/** Where the units of one type can stand, and which way they take (engine.md §8, "Chemin"). */
class UnitPaths(private val grid: NavGrid, private val radius: Double) {
    private val cells = UnitCells(grid, radius)
    private val lines = StraightLines(grid, radius)

    val isOpen: Boolean get() = finder == null

    /** Null on open ground: going straight is always possible and never costs more, so that nothing is searched. */
    private val finder = if (grid.isOpenGround()) null else PathFinder(cells, lines)

    /** engine.md §1, "Position valide", for this type of unit. */
    fun isValid(x: Double, z: Double): Boolean = grid.isValid(x, z, radius)

    /** By how much the terrain at (x, z) divides the speed of the unit. */
    fun costAt(x: Double, z: Double): Double = grid.costAt(x, z)

    /** The unit can go straight from one position to the other, whatever the cost. */
    fun isWayClear(fromX: Double, fromZ: Double, toX: Double, toZ: Double): Boolean =
        finder == null || lines.cost(fromX, fromZ, toX, toZ) < Double.POSITIVE_INFINITY

    /** A path leads from one position to the other, or within [reach] of it. */
    fun leads(fromX: Double, fromZ: Double, toX: Double, toZ: Double, reach: Double): Boolean =
        finder == null || cells.goalFor(cells.startAt(fromX, fromZ), toX, toZ, reach) != UnitCells.NONE

    /** Updates the cells of [route] for a unit at (x, z). */
    fun plan(route: Route, x: Double, z: Double) {
        if (finder == null) return
        val start = cells.startAt(x, z)
        val goal = cells.goalFor(start, route.toX, route.toZ, route.reach)
        when {
            isStraightCheapest(route, x, z) || goal == UnitCells.NONE -> route.clear()
            !isStillGood(route, x, z, goal) -> finder.find(start, goal, route)
        }
    }

    /** No terrain costs less than the ground: a straight line on the ground cannot be beaten. */
    private fun isStraightCheapest(route: Route, x: Double, z: Double): Boolean =
        lines.cost(x, z, route.toX, route.toZ) <= distance(x, z, route.toX, route.toZ) + COST_MARGIN

    /**
     * It still leads near [goal], the nearer as the unit approaches, and the unit was not pushed out of sight of its
     * next cell.
     */
    private fun isStillGood(route: Route, x: Double, z: Double, goal: Int): Boolean {
        if (!route.isActive) return false
        val left = distance(x, z, cells.centreX(goal), cells.centreZ(goal))
        val drift = distance(
            cells.centreX(route.lastCell),
            cells.centreZ(route.lastCell),
            cells.centreX(goal),
            cells.centreZ(goal),
        )
        return drift <= EngineMath.max(Tuning.ROUTE_DRIFT_MIN, left * Tuning.ROUTE_DRIFT) &&
            isWayClear(x, z, nextX(route), nextZ(route))
    }

    /**
     * Drops the cells of [route] that a unit at (x, z) has reached, being at most [stride] away, or no longer needs:
     * going straight to the following one costs no more than through the next.
     */
    fun follow(route: Route, x: Double, z: Double, stride: Double) {
        val near = EngineMath.max(stride, Tuning.CELL_REACHED)
        while (route.isActive) {
            val reached = distance(x, z, nextX(route), nextZ(route)) <= near
            if (!reached && !canSkip(route, x, z)) return
            route.pass()
        }
    }

    private fun canSkip(route: Route, x: Double, z: Double): Boolean {
        if (!route.hasFollowing) return false
        val nextX = nextX(route)
        val nextZ = nextZ(route)
        val followingX = cells.centreX(route.followingCell)
        val followingZ = cells.centreZ(route.followingCell)
        val straight = lines.cost(x, z, followingX, followingZ)
        return straight < Double.POSITIVE_INFINITY &&
            straight <= lines.cost(x, z, nextX, nextZ) + lines.cost(nextX, nextZ, followingX, followingZ)
    }

    fun nextX(route: Route): Double = cells.centreX(route.nextCell)

    fun nextZ(route: Route): Double = cells.centreZ(route.nextCell)

    private companion object {
        /** Rounding only. */
        const val COST_MARGIN = 1e-6
    }
}
