package fortlisa.apps.server.dwelling

import fortlisa.apps.server.ServerTestData.unitDef
import fortlisa.apps.server.ServerTestData.view
import fortlisa.apps.server.render.RecordingRenderer
import fortlisa.apps.server.siege.SiegeRoster
import fortlisa.battle.domain.api.DwellingView
import fortlisa.battle.domain.api.HeroView
import fortlisa.battle.domain.api.Team
import net.minestom.server.coordinate.Pos
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

/** docs/battle/features/dwelling.md: a player has the light in hand, anybody else shows it. */
@EnvTest
internal class CarriedLightRendererTest {
    private val light = view(id = 1, type = "light", Team.BLUE)

    @Test
    fun `the light disappears while a player carries it, and comes back once it is put down`(env: Env) {
        val player = env.createConnection().connect(env.createFlatInstance(), Pos(0.0, 42.0, 0.0))
        val siegeRoster = SiegeRoster().apply {
            lightType = "light"
            admit(player)
            heroPlayers.getValue(player).hero =
                HeroView(playerId = 1, unitId = 5, respawnTicks = 0, cooldowns = emptyList())
        }
        val shown = RecordingRenderer()
        val renderer = CarriedLightRenderer(shown, siegeRoster)
        renderer.spawn(light, unitDef("light"))

        for (bearerId in listOf(null, 5, 5, null, 9)) { // 9: a companion
            siegeRoster.dwelling = carriedBy(bearerId)
            renderer.update(light)
        }

        val expected = listOf("spawn 1 light", "update 1", "despawn 1", "spawn 1 light", "update 1", "update 1")
        assertEquals(expected, shown.calls)
    }

    private fun carriedBy(bearerId: Int?) = DwellingView(
        lightId = light.id,
        bearerId = bearerId,
        isLightSet = false,
        shards = 0,
        shardsLeft = emptyList(),
        raisedRuins = emptyList(),
    )
}
