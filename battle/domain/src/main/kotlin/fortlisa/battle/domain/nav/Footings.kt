package fortlisa.battle.domain.nav

import fortlisa.battle.domain.math.EngineMath

/** What each cell of the [grid] offers to stand on, and how units step between them (engine.md §8, "Hauteur"). */
internal class Footings(private val grid: NavGrid) {
    private val offered = Array(grid.sizeX * grid.sizeZ) { cell(it).footing }

    operator fun get(cell: Int): Footing = offered[cell]

    /** For a unit that fits in both cells: only a ladder leads to the top of a wall. */
    fun areJoined(cell: Int, neighbour: Int): Boolean =
        offered[cell] == Footing.LADDER || offered[cell].fits(offered[neighbour])

    /** What the height of a wall costs, counted between its top and the ladder. */
    fun climbCost(cell: Int, neighbour: Int): Double = when {
        offered[cell] == Footing.LADDER && offered[neighbour] == Footing.TOP -> climbCostOf(cell, neighbour)
        offered[cell] == Footing.TOP && offered[neighbour] == Footing.LADDER -> climbCostOf(neighbour, cell)
        else -> 0.0
    }

    private fun climbCostOf(ladder: Int, top: Int): Double =
        EngineMath.abs(cell(top).floorY - cell(ladder).floorY) * cell(ladder).costPerBlock

    private fun cell(index: Int): NavCell = grid.cell(index % grid.sizeX, index / grid.sizeX)
}
