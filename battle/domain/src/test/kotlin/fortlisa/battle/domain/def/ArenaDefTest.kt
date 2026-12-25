package fortlisa.battle.domain.def

import fortlisa.battle.domain.fixtures.TestDefinitions
import kotlin.test.Test
import kotlin.test.assertEquals

/** engine.md §8, "Grille". */
class ArenaDefTest {
    private val wall = TerrainZone(Terrain.WALL, CellRect(minX = 5, maxX = 5, minZ = 1, maxZ = 9))
    private val ladder = TerrainZone(Terrain.LADDER, CellRect(minX = 5, maxX = 5, minZ = 4, maxZ = 4))

    @Test
    fun `where two zones overlap the last one counts`() {
        val open = TestDefinitions.flatSmall.copy(terrain = listOf(wall, ladder))
        val closed = TestDefinitions.flatSmall.copy(terrain = listOf(ladder, wall))

        assertEquals(Terrain.LADDER, open.terrainAt(5, 4))
        assertEquals(Terrain.WALL, open.terrainAt(5, 5))
        assertEquals(Terrain.WALL, closed.terrainAt(5, 4))
    }

    @Test
    fun `a cell outside every zone is ground`() {
        assertEquals(Terrain.GROUND, TestDefinitions.flatSmall.copy(terrain = listOf(wall)).terrainAt(6, 4))
    }
}
