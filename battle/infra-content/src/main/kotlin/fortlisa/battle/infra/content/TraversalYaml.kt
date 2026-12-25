package fortlisa.battle.infra.content

import fortlisa.battle.domain.def.Terrain
import fortlisa.battle.domain.tuning.Tuning

/** The keys `traversal` and `altitude` of a unit (data-formats.md §Unité): what it crosses, on the ground or flying. */
internal object TraversalYaml {
    private const val MAX_COST = 20.0

    /** A tower exceeds the walls by TOWER_RISE blocks: up to this altitude, no unit passes over one. */
    private const val MAX_ALTITUDE = Tuning.TOWER_RISE.toDouble()

    /** The ground is for everyone, a wall for flying units, a tower for no one. */
    private val CROSSABLE = listOf(Terrain.WATER, Terrain.LADDER)

    fun readTraversal(unit: YamlFields): Map<Terrain, Double> =
        unit.enumDoubles("traversal", CROSSABLE, "terrain", Bound.between(1.0, MAX_COST))

    fun readAltitude(unit: YamlFields): Double {
        val altitude = unit.optional("altitude")?.double(Bound.aboveUpTo(0.0, MAX_ALTITUDE)) ?: return 0.0
        if (unit.contains("traversal")) {
            unit.fail(unit.keyPath("traversal"), "a flying unit crosses all but the towers: remove it")
        }
        return altitude
    }
}
