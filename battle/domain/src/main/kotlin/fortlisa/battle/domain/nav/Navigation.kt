package fortlisa.battle.domain.nav

import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.def.Terrain
import fortlisa.battle.domain.def.UnitDef

/** The [UnitPaths] of each unit type, built once: types that cross the same terrains share their grid. */
class Navigation(private val wallHeight: Int, private val gridFor: (crossings: Map<Terrain, Double>) -> NavGrid) {
    private val grids = mutableMapOf<Map<Terrain, Double>, NavGrid>()
    private val pathsById = mutableMapOf<String, UnitPaths>()

    fun pathsOf(unitDef: UnitDef): UnitPaths = pathsById.getOrPut(unitDef.id) {
        val grid = grids.getOrPut(unitDef.crossings) { gridFor(unitDef.crossings) }
        UnitPaths(grid, unitDef.radius, wallHeight)
    }

    /** Reused for every question asked to [UnitPaths.leads]. */
    val goal = Goal()

    companion object {
        fun of(arena: ArenaDef): Navigation = Navigation(arena.borderHeight) { crossings -> NavGrid.of(arena, crossings) }
    }
}
