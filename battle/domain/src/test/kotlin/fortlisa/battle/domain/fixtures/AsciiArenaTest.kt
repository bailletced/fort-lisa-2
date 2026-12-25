package fortlisa.battle.domain.fixtures

import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.def.CellRect
import fortlisa.battle.domain.def.Terrain
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AsciiArenaTest {
    @Test
    fun `a line is a z, a token is an x, and each symbol a terrain`() {
        val ascii = asciiArena(
            """
            . . . . . .
            . . # # ~ H
            """,
        )

        assertEquals(6, ascii.arena.sizeX)
        assertEquals(2, ascii.arena.sizeZ)
        assertFalse(ascii.walkerGrid.cell(2, 1).walkable)
        assertFalse(ascii.walkerGrid.cell(3, 1).walkable)
        assertTrue(ascii.walkerGrid.cell(3, 0).walkable)
        val terrains = (1..5).map { ascii.arena.terrainAt(it, 1) }
        assertEquals(listOf(Terrain.GROUND, Terrain.WALL, Terrain.WALL, Terrain.WATER, Terrain.LADDER), terrains)
    }

    @Test
    fun `both deploy zones cover the whole arena and the floor is configurable`() {
        val ascii = asciiArena(". . .\n. . .", floorY = 70)

        assertEquals(CellRect(0, 2, 0, 1), ascii.arena.deployZones.getValue(Team.RED))
        assertEquals(CellRect(0, 2, 0, 1), ascii.arena.deployZones.getValue(Team.BLUE))
        assertEquals(70, ascii.arena.floorY)
        assertEquals(70.0, ascii.walkerGrid.cell(1, 1).floorY)
    }

    @Test
    fun `an unknown cell or a ragged line is rejected`() {
        assertFailsWith<IllegalArgumentException> { asciiArena(". x .") }
        assertFailsWith<IllegalArgumentException> { asciiArena(". . .\n. .") }
        assertFailsWith<IllegalArgumentException> { asciiArena("\n  \n") }
    }

    @Test
    fun `the world it builds is in battle at tick 0 and holds the units`() {
        val ascii = asciiArena(". . .\n. . .")
        val units = listOf(
            UnitState(1, Team.RED, TestDefinitions.footman),
            UnitState(4, Team.BLUE, TestDefinitions.archer),
        )

        val world = ascii.world(units)

        assertEquals(MatchPhase.BATTLE, world.phase)
        assertEquals(0, world.tick)
        assertEquals(listOf(1, 4), world.units.map { it.id })
        assertNull(world.debug)
        assertNotNull(ascii.world(units, debug = true).debug)
        assertFailsWith<IllegalArgumentException> { ascii.world(units.reversed()) }
    }
}
