package fortlisa.battle.domain.nav

import fortlisa.battle.domain.math.EngineMath
import fortlisa.battle.domain.tuning.Tuning

/** Where the units of one type can stand, and which way they take (engine.md §8, "Chemin"). */
class UnitPaths(private val grid: NavGrid, private val radius: Double) {
    private val cells = UnitCells(grid, radius)
    private val lines = StraightLines(cells, radius)

    val isOpen: Boolean get() = finder == null

    /** Null on open ground: going straight is always possible and never costs more, so that nothing is searched. */
    private val finder = if (grid.isOpenGround()) null else PathFinder(cells, lines)

    /** engine.md §1, "Position valide", for this type of unit. */
    fun isValid(x: Double, z: Double): Boolean = grid.isValid(x, z, radius)

    /** By how much the terrain at (x, z) divides the speed of the unit. */
    fun costAt(x: Double, z: Double): Double = grid.costAt(x, z)

    /** The unit can go straight from one position to the other, whatever the cost. */
    fun isWayClear(fromX: Double, fromZ: Double, toX: Double, toZ: Double): Boolean =
        isOpen || lines.cost(fromX, fromZ, toX, toZ) < Double.POSITIVE_INFINITY

    /** The first position is within [arrivalDistance] of the other, or a path leads there. */
    fun leads(fromX: Double, fromZ: Double, toX: Double, toZ: Double, arrivalDistance: Double): Boolean = isOpen ||
        distance(fromX, fromZ, toX, toZ) <= arrivalDistance ||
        cells.goalFor(cells.startAt(fromX, fromZ), toX, toZ, arrivalDistance) != UnitCells.NONE

    /** Updates the cells of [route] for a unit at (x, z), and drops those it no longer needs. */
    fun plan(route: Route, x: Double, z: Double) {
        if (finder == null) return
        val start = cells.startAt(x, z)
        val goal = cells.goalFor(start, route.toX, route.toZ, route.arrivalDistance)
        when {
            isGroundOnly(x, z, route.toX, route.toZ) || goal == UnitCells.NONE -> route.clear()
            !isStillGood(route, x, z, goal) -> finder.find(start, goal, route)
        }
        while (canSkip(route, x, z)) route.pass()
    }

    /** The straight line crosses nothing but ground. As no terrain costs less, no way can beat it. */
    fun isGroundOnly(fromX: Double, fromZ: Double, toX: Double, toZ: Double): Boolean = isOpen ||
        lines.cost(fromX, fromZ, toX, toZ) <= distance(fromX, fromZ, toX, toZ) + StraightLines.ROUNDING

    /**
     * It still ends near where the unit can stop, the nearer as the unit approaches, and the unit was not pushed out of
     * sight of its next cell.
     */
    private fun isStillGood(route: Route, x: Double, z: Double, goal: Int): Boolean {
        if (!route.isActive) return false
        val left = distance(x, z, route.toX, route.toZ)
        val end = distance(cells.centreX(route.lastCell), cells.centreZ(route.lastCell), route.toX, route.toZ)
        val nearest = distance(cells.centreX(goal), cells.centreZ(goal), route.toX, route.toZ)
        val drift = end - EngineMath.max(route.arrivalDistance, nearest)
        return drift <= EngineMath.max(Tuning.ROUTE_DRIFT_MIN, left * Tuning.ROUTE_DRIFT) &&
            isWayClear(x, z, nextX(route), nextZ(route))
    }

    /** Going straight to the following cell costs no more than through the next one. */
    private fun canSkip(route: Route, x: Double, z: Double): Boolean {
        if (!route.hasFollowing) return false
        val nextX = nextX(route)
        val nextZ = nextZ(route)
        val followingX = cells.centreX(route.followingCell)
        val followingZ = cells.centreZ(route.followingCell)
        val straight = lines.cost(x, z, followingX, followingZ)
        val throughNext = lines.cost(x, z, nextX, nextZ) + lines.cost(nextX, nextZ, followingX, followingZ)
        return straight < Double.POSITIVE_INFINITY && straight <= throughNext + StraightLines.ROUNDING
    }

    /**
     * Drops the cells of [route] that a unit at (x, z) has reached, being at most [stride] away, or
     * [Tuning.CELL_REACHED] if it is more. At a corner it must also see the following one: turning too early, it would
     * press against the wall.
     */
    fun follow(route: Route, x: Double, z: Double, stride: Double) {
        val near = EngineMath.max(stride, Tuning.CELL_REACHED)
        while (route.isActive && distance(x, z, nextX(route), nextZ(route)) <= near) {
            val turns = route.hasFollowing &&
                !isWayClear(x, z, cells.centreX(route.followingCell), cells.centreZ(route.followingCell))
            if (turns) return
            route.pass()
        }
    }

    fun nextX(route: Route): Double = cells.centreX(route.nextCell)

    fun nextZ(route: Route): Double = cells.centreZ(route.nextCell)
}
