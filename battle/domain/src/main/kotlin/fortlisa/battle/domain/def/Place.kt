package fortlisa.battle.domain.def

import fortlisa.battle.domain.api.Team

/** The places a unit may advance to: those named by the arena, and the two bases, relative to its team. */
object Place {
    /** The centre of the unit's own deploy zone. */
    const val OWN_BASE = "own_base"

    /** The centre of the opposing deploy zone. */
    const val ENEMY_BASE = "enemy_base"

    /** Null if [arena] has no such place. */
    fun find(arena: ArenaDef, name: String, team: Team): PlaceDef? = when (name) {
        OWN_BASE -> arena.deployZones[team]?.centre()
        ENEMY_BASE -> arena.deployZones[Team.entries.first { it != team }]?.centre()
        else -> arena.places[name]
    }

    /** Bounds are inclusive cells, hence the + 1. */
    private fun CellRect.centre() = PlaceDef((minX + maxX + 1) * HALF, (minZ + maxZ + 1) * HALF)

    private const val HALF = 0.5
}
