package fortlisa.battle.domain.spatial

import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.fixtures.TestDefinitions
import kotlin.test.Test
import kotlin.test.assertEquals

class BruteForceSpatialQueryTest {
    private fun unitAt(id: Int, x: Double, hp: Double = 100.0) =
        UnitState(id, Team.RED, TestDefinitions.footman).apply {
            this.x = x
            z = 0.0
            this.hp = hp
        }

    @Test
    fun `near returns living units strictly within the radius, by id`() {
        val units = listOf(unitAt(1, 0.0), unitAt(2, 2.0), unitAt(3, 1.0, hp = 0.0), unitAt(4, 1.5), unitAt(5, -1.9))

        assertEquals(listOf(1, 4, 5), BruteForceSpatialQuery(units).near(0.0, 0.0, 2.0).map { it.id })
    }

    @Test
    fun `distance counts both axes`() {
        val diagonal = unitAt(1, 1.5).apply { z = 1.5 } // 2.12 from the origin

        assertEquals(emptyList(), BruteForceSpatialQuery(listOf(diagonal)).near(0.0, 0.0, 2.0).map { it.id })
    }

    @Test
    fun `each query returns only its own units, even right after another one`() {
        val query = BruteForceSpatialQuery(listOf(unitAt(1, 0.0), unitAt(2, 5.0)))
        query.near(0.0, 0.0, 1.0)

        assertEquals(listOf(2), query.near(5.0, 0.0, 1.0).map { it.id })
    }
}
