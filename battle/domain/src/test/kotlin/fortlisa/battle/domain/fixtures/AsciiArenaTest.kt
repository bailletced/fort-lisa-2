package fortlisa.battle.domain.fixtures

import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.def.CellRect
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AsciiArenaTest {
    @Test
    fun `a line is a z, a token is an x, and only hashes block`() {
        val ascii = asciiArena(
            """
            . . . . . .
            . . # # . .
            """,
        )

        assertEquals(6, ascii.arena.sizeX)
        assertEquals(2, ascii.arena.sizeZ)
        assertFalse(ascii.nav.cell(2, 1).walkable)
        assertFalse(ascii.nav.cell(3, 1).walkable)
        assertTrue(ascii.nav.cell(3, 0).walkable)
        assertTrue(ascii.nav.cell(1, 1).walkable)
    }

    @Test
    fun `the clearance is the distance from the cell centre to the nearest blocked square, outside included`() {
        val ascii = asciiArena(
            """
            . . . . . . .
            . . . . . . .
            . . . . . . .
            . . . . . # .
            . . . . . . .
            . . . . . . .
            . . . . . . .
            """,
        )

        assertEquals(1.5, ascii.nav.cell(3, 3).clearance) // (5, 3) starts at x = 5; the edges are 3.5 away
        assertEquals(1.5, ascii.nav.cell(2, 1).clearance) // the square beyond z = 0 is closer than (5, 3)
        // From (3.5, 4.5) to the edge (5, 4) of the blocked square: hypot(1.5, 0.5).
        assertEquals(1.5811388300841898, ascii.nav.cell(3, 4).clearance, 1e-12)
        assertEquals(0.5, ascii.nav.cell(0, 3).clearance) // the square beyond x = 0
        assertEquals(0.0, ascii.nav.cell(5, 3).clearance)
        // From (4.5, 4.5) to the corner (5, 4) of the blocked square: hypot(0.5, 0.5).
        assertEquals(0.7071067811865476, ascii.nav.cell(4, 4).clearance, 1e-12)
    }

    @Test
    fun `both deploy zones cover the whole arena and the floor is configurable`() {
        val ascii = asciiArena(". . .\n. . .", floorY = 70)

        assertEquals(CellRect(0, 2, 0, 1), ascii.arena.deployZones.getValue(Team.RED))
        assertEquals(CellRect(0, 2, 0, 1), ascii.arena.deployZones.getValue(Team.BLUE))
        assertEquals(70, ascii.arena.floorY)
        assertEquals(70.0, ascii.nav.cell(1, 1).floorY)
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
