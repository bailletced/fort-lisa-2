package fortlisa.battle.domain.spatial

import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.def.ArmyEntry
import kotlin.test.Test
import kotlin.test.assertEquals

class FormationTest {
    // 5 units in 2 rows: cols = ceil(5 / 2) = 3; rank 0 is the front rank.
    private val entry = ArmyEntry("footman", atX = 10.0, atZ = 20.0, count = 5, rows = 2, spacing = 2.0)

    @Test
    fun `red ranks face plus X, front rank first`() {
        assertEquals(
            listOf(
                Position(11.0, 18.0),
                Position(11.0, 20.0),
                Position(11.0, 22.0),
                Position(9.0, 18.0),
                Position(9.0, 20.0),
            ),
            Formation.positions(entry, Team.RED),
        )
    }

    @Test
    fun `blue ranks face minus X`() {
        assertEquals(listOf(9.0, 9.0, 9.0, 11.0, 11.0), Formation.positions(entry, Team.BLUE).map { it.x })
    }

    @Test
    fun `a single unit stands on its anchor`() {
        assertEquals(listOf(Position(10.0, 20.0)), Formation.positions(entry.copy(count = 1, rows = 1), Team.RED))
    }
}
