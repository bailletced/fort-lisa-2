package fortlisa.battle.domain.nav

/**
 * Where a unit goes, and the cells whose centres it goes through to get there. One per unit, mutated in place.
 */
class Route {
    var toX = 0.0
        private set
    var toZ = 0.0
        private set

    /** Being this near (toX, toZ) is enough: between centres, in blocks. */
    var reach = 0.0
        private set
    private var cells = IntArray(0)
    private var size = 0
    private var next = 0

    /** False: nothing stands on the way, the unit goes straight to where it wants. */
    val isActive: Boolean get() = next < size

    val nextCell: Int get() = cells[next]

    val hasFollowing: Boolean get() = next + 1 < size

    val followingCell: Int get() = cells[next + 1]

    val lastCell: Int get() = cells[size - 1]

    fun headTo(x: Double, z: Double, reach: Double) {
        toX = x
        toZ = z
        this.reach = reach
    }

    /** Straight on. */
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
