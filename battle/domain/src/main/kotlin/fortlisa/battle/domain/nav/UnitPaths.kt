package fortlisa.battle.domain.nav

import fortlisa.battle.domain.math.EngineMath
import fortlisa.battle.domain.tuning.Tuning

/** Where the units of one type can stand, and which way they take (engine.md §8, "Chemin"). */
class UnitPaths(val grid: NavGrid, private val radius: Double, wallHeight: Int) {
    private val cells = UnitCells(grid, radius, wallHeight)
    private val lines = StraightLines(cells, radius)

    val isOpen: Boolean get() = finder == null

    /** Null on open ground: going straight is always possible and never costs more, so that nothing is searched. */
    private val finder = if (grid.isOpenGround()) null else PathFinder(cells, lines)

    /** engine.md §1, "Position valide", for a unit of this type on [footing]. */
    fun isValid(x: Double, z: Double, footing: Footing = grid.footingAt(x, z)): Boolean =
        grid.isValid(x, z, radius, footing)

    /** A unit on [footing] can go straight from one position to the other, whatever the cost. */
    fun isWayClear(
        fromX: Double,
        fromZ: Double,
        toX: Double,
        toZ: Double,
        footing: Footing = Footing.GROUND,
    ): Boolean = isOpen || lines.cost(fromX, fromZ, toX, toZ, footing) < Double.POSITIVE_INFINITY

    /** A unit at (x, z) on [footing] is at [goal], or a path leads there. */
    fun leads(x: Double, z: Double, goal: Goal, footing: Footing = Footing.GROUND): Boolean = isOpen ||
        (distance(x, z, goal.x, goal.z) <= goal.arrivalDistance && goal.accepts(footing)) ||
        cells.goalFor(cells.startAt(x, z, footing), goal) != UnitCells.NONE

    /** Updates the cells of [route] for a unit at (x, z) on [footing], and drops those it no longer needs. */
    fun plan(route: Route, x: Double, z: Double, footing: Footing = Footing.GROUND) {
        if (finder == null) return
        val start = cells.startAt(x, z, footing)
        val end = cells.goalFor(start, route.goal)
        val goesStraight = route.goal.accepts(footing) && isGroundOnly(x, z, route.goal.x, route.goal.z, footing)
        when {
            goesStraight || end == UnitCells.NONE -> route.clear()
            !isStillGood(route, x, z, footing, end) -> finder.find(start, end, route)
        }
        while (canSkip(route, x, z, footing)) route.pass()
    }

    /** The straight line crosses nothing but ground. As no terrain costs less, no way can beat it. */
    fun isGroundOnly(
        fromX: Double,
        fromZ: Double,
        toX: Double,
        toZ: Double,
        footing: Footing = Footing.GROUND,
    ): Boolean = isOpen ||
        lines.cost(fromX, fromZ, toX, toZ, footing) <= distance(fromX, fromZ, toX, toZ) + StraightLines.ROUNDING

    /**
     * It still ends near where the unit can stop, the nearer as the unit approaches, and the unit was not pushed out of
     * sight of its next cell.
     */
    private fun isStillGood(route: Route, x: Double, z: Double, footing: Footing, end: Int): Boolean {
        val goal = route.goal
        if (!route.isActive || !goal.accepts(cells.footings[route.lastCell])) return false
        val left = distance(x, z, goal.x, goal.z)
        val nearest = distance(cells.centreX(end), cells.centreZ(end), goal.x, goal.z)
        val last = distance(cells.centreX(route.lastCell), cells.centreZ(route.lastCell), goal.x, goal.z)
        val drift = last - EngineMath.max(goal.arrivalDistance, nearest)
        return drift <= EngineMath.max(Tuning.ROUTE_DRIFT_MIN, left * Tuning.ROUTE_DRIFT) &&
            isWayClear(x, z, nextX(route), nextZ(route), footing)
    }

    /** Going straight to the following cell costs no more than through the next one. */
    private fun canSkip(route: Route, x: Double, z: Double, footing: Footing): Boolean {
        if (!route.hasFollowing) return false
        val nextX = nextX(route)
        val nextZ = nextZ(route)
        val followingX = cells.centreX(route.followingCell)
        val followingZ = cells.centreZ(route.followingCell)
        val straight = lines.cost(x, z, followingX, followingZ, footing)
        val throughNext = lines.cost(x, z, nextX, nextZ, footing) +
            lines.costBetween(route.nextCell, route.followingCell)
        return straight < Double.POSITIVE_INFINITY && straight <= throughNext + StraightLines.ROUNDING
    }

    /**
     * Drops the cells of [route] that a unit at (x, z) has reached, being at most [stride] away, or
     * [Tuning.CELL_REACHED] if it is more. At a corner it must also see the following one: turning too early, it would
     * press against the wall. From a ladder, it sees the top of the wall only once it has climbed.
     */
    fun follow(route: Route, x: Double, z: Double, stride: Double, footing: Footing = Footing.GROUND) {
        val near = EngineMath.max(stride, Tuning.CELL_REACHED)
        while (route.isActive && distance(x, z, nextX(route), nextZ(route)) <= near) {
            val turns = route.hasFollowing &&
                !isWayClear(x, z, cells.centreX(route.followingCell), cells.centreZ(route.followingCell), footing)
            if (turns) return
            route.pass()
        }
    }

    fun nextX(route: Route): Double = cells.centreX(route.nextCell)

    fun nextZ(route: Route): Double = cells.centreZ(route.nextCell)

    /** What [route] wants the unit to stand on once on its next cell, a ladder; null if it does not climb there. */
    fun climbOf(route: Route): Footing? {
        val climbs = route.isActive && route.hasFollowing && cells.footings[route.nextCell] == Footing.LADDER
        return if (climbs) cells.footings[route.followingCell].takeIf { it != Footing.LADDER } else null
    }
}
