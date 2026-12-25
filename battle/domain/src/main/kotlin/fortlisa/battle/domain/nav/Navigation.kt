package fortlisa.battle.domain.nav

import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.def.Terrain
import fortlisa.battle.domain.def.UnitDef

/** The [UnitPaths] of each unit type, built once: types that cross the same terrains share their grid. */
class Navigation(private val gridFor: (traversal: Map<Terrain, Double>) -> NavGrid) {
    private val grids = mutableMapOf<Map<Terrain, Double>, NavGrid>()
    private val pathsById = mutableMapOf<String, UnitPaths>()

    fun pathsOf(unitDef: UnitDef): UnitPaths = pathsById.getOrPut(unitDef.id) {
        UnitPaths(grids.getOrPut(unitDef.traversal) { gridFor(unitDef.traversal) }, unitDef.radius)
    }

    companion object {
        fun of(arena: ArenaDef): Navigation = Navigation { traversal -> NavGrid.of(arena, traversal) }
    }
}
