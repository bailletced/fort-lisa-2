package fortlisa.battle.domain.nav

/**
 * What a cell offers to stand on, and what a unit stands on (engine.md §8, "Hauteur"). A ladder joins the ground and
 * the top of its wall: a unit at its foot is on the ground, at its top on the top, in between on the ladder.
 */
data class Footing(
    val kind: Kind,
    /** Of the wall, or of the one a ladder leans on, in blocks; 0 for the ground. */
    val height: Double,
) {
    enum class Kind { GROUND, LADDER, TOP }

    val isLadder: Boolean get() = kind == Kind.LADDER

    val isTop: Boolean get() = kind == Kind.TOP

    /** A unit that stands on this can be in a cell that offers [cell]. The foot of every ladder is on the ground. */
    fun fits(cell: Footing): Boolean = when (kind) {
        Kind.GROUND -> !cell.isTop
        Kind.LADDER, Kind.TOP -> cell.height == height && (cell.isLadder || cell.kind == kind)
    }

    companion object {
        val GROUND = Footing(Kind.GROUND, height = 0.0)

        fun ladder(height: Double): Footing = Footing(Kind.LADDER, height)

        /** The top of a wall. */
        fun top(height: Double): Footing = Footing(Kind.TOP, height)
    }
}

/** What a unit that is not climbing stands on at (x, z): the top of a wall, else the ground, even beside a ladder. */
internal fun NavGrid.restingFootingAt(x: Double, z: Double): Footing =
    footingAt(x, z).takeIf { it.isTop } ?: Footing.GROUND
