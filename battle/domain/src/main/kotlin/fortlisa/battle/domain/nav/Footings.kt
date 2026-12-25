package fortlisa.battle.domain.nav

/** What each cell of the [grid] offers to stand on, and how one goes from one to the next (engine.md §8, "Hauteur"). */
internal class Footings(private val grid: NavGrid, private val wallHeight: Int) {
    private val footings = Array(grid.sizeX * grid.sizeZ) { grid.cell(it % grid.sizeX, it / grid.sizeX).footing }

    operator fun get(cell: Int): Footing = footings[cell]

    /** One step leads from one to the other, both being fit: only a ladder leads to the top of a wall. */
    fun areJoined(cell: Int, neighbour: Int): Boolean =
        footings[cell] == Footing.LADDER || footings[cell].fits(footings[neighbour])

    /** What the height of a wall costs, counted between its top and the ladder. */
    fun climbCost(cell: Int, neighbour: Int): Double = when {
        footings[cell] == Footing.LADDER && footings[neighbour] == Footing.TOP -> climbCost(cell)
        footings[cell] == Footing.TOP && footings[neighbour] == Footing.LADDER -> climbCost(neighbour)
        else -> 0.0
    }

    private fun climbCost(ladder: Int): Double =
        wallHeight * grid.costAt(ladder % grid.sizeX + 0.5, ladder / grid.sizeX + 0.5)
}
