package fortlisa.battle.domain.def

import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.fixtures.TestDefinitions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlaceTest {
    private val arena = TestDefinitions.flatSmall.copy(places = mapOf("mill" to PlaceDef(30.0, 5.0)))

    @Test
    fun `each team finds its base and the enemy base at the centre of the deploy zones`() {
        // red cells 2..18 span x ∈ [2, 19), blue 45..61 span [45, 62); z ∈ [2, 38) for both
        val red = PlaceDef(10.5, 20.0)
        val blue = PlaceDef(53.5, 20.0)

        assertEquals(red to blue, find(Place.OWN_BASE, Team.RED) to find(Place.ENEMY_BASE, Team.RED))
        assertEquals(blue to red, find(Place.OWN_BASE, Team.BLUE) to find(Place.ENEMY_BASE, Team.BLUE))
    }

    @Test
    fun `a named place is the same for both teams`() {
        for (team in Team.entries) assertEquals(PlaceDef(30.0, 5.0), find("mill", team))
        assertNull(find("harbour", Team.RED))
    }

    private fun find(name: String, team: Team): PlaceDef? = Place.find(arena, name, team)
}
