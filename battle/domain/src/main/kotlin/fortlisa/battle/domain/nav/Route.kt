package fortlisa.battle.domain.nav

/**
 * Where a unit goes, and the cells whose centres it goes through to get there. One per unit, mutated in place.
 */
class Route {
    val goal = Goal()
    private var cells = IntArray(0)
    private var size = 0
    private var next = 0

    /** False: no cell left to go through, the unit heads straight for its goal. */
    val isActive: Boolean get() = next < size

    val nextCell: Int get() = cells[next]

    val hasFollowing: Boolean get() = next + 1 < size

    val followingCell: Int get() = cells[next + 1]

    val lastCell: Int get() = cells[size - 1]

    fun clear() {
        size = 0
        next = 0
    }

    fun add(cell: Int) {
        if (size == cells.size) cells = cells.copyOf(maxOf(FIRST_CAPACITY, size * 2))
        cells[size] = cell
        size += 1
    }

    /** The next cell is behind. */
    fun pass() {
        next += 1
    }

    private companion object {
        const val FIRST_CAPACITY = 8
    }
}
