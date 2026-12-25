package fortlisa.battle.domain.nav

/** What each cell of the [grid] offers to stand on, and how units step between them (engine.md §8, "Hauteur"). */
internal class Footings(private val grid: NavGrid) {
    private val offered = Array(grid.sizeX * grid.sizeZ) { cell(it).footing }

    operator fun get(cell: Int): Footing = offered[cell]

    /** For a unit that fits in both cells: only its own ladders lead to the top of a wall. */
    fun areJoined(cell: Int, neighbour: Int): Boolean =
        offered[cell].fits(offered[neighbour]) || offered[neighbour].fits(offered[cell])

    /**
     * A diagonal step also passes over the cell [beside] it. Between two ladders, a unit may be at either height: only
     * another ladder of the same height is open to it at both.
     */
    fun canGraze(from: Int, to: Int, beside: Int): Boolean = when {
        offered[from].isLadder && offered[to].isLadder -> offered[beside] == offered[from]
        else -> areJoined(from, beside) && areJoined(beside, to)
    }

    /** What the height of a wall costs, counted between its top and the ladder. */
    fun climbCost(cell: Int, neighbour: Int): Double = when {
        offered[cell].isLadder && offered[neighbour].isTop -> climbCostOf(cell)
        offered[cell].isTop && offered[neighbour].isLadder -> climbCostOf(neighbour)
        else -> 0.0
    }

    private fun climbCostOf(ladder: Int): Double = offered[ladder].height * cell(ladder).costPerBlock

    private fun cell(index: Int): NavCell = grid.cell(index % grid.sizeX, index / grid.sizeX)
}
