package fortlisa.battle.domain.nav

/**
 * What a cell offers to stand on, and what a unit stands on (engine.md §8, "Hauteur"). A ladder joins the other two: a
 * unit at its foot is on the GROUND, at its top on the TOP, in between on the LADDER.
 */
enum class Footing {
    GROUND,
    LADDER,

    /** Of a wall. */
    TOP,
    ;

    /** A unit that stands on this can be in a cell that offers [cell]. */
    fun fits(cell: Footing): Boolean = cell == LADDER || cell == this
}
