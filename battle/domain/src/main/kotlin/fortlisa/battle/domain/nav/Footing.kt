package fortlisa.battle.domain.nav

/**
 * What a cell offers to stand on, and what a unit stands on (engine.md §8, "Hauteur"). A ladder joins the other two: a
 * unit at its foot is on the GROUND, at its top on the TOP, in between on the LADDER.
 */
enum class Footing {
    GROUND,
    LADDER,

    /** The top of a wall. */
    TOP,
    ;

    /** A unit that stands on this can be in a cell that offers [cell]. */
    fun fits(cell: Footing): Boolean = cell == LADDER || cell == this
}

/** What a unit that is not climbing stands on at (x, z): the top of a wall, else the ground, even beside a ladder. */
internal fun NavGrid.restingFootingAt(x: Double, z: Double): Footing =
    if (footingAt(x, z) == Footing.TOP) Footing.TOP else Footing.GROUND
