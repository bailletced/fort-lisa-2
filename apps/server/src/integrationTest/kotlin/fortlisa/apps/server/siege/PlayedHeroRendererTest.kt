package fortlisa.apps.server.siege

import fortlisa.apps.server.ServerTestData.unitDef
import fortlisa.apps.server.ServerTestData.view
import fortlisa.apps.server.render.RecordingRenderer
import fortlisa.apps.server.runner.SessionPlan
import fortlisa.battle.domain.api.Died
import fortlisa.battle.domain.api.Team
import fortlisa.battle.infra.content.YamlContentCatalog
import org.junit.jupiter.api.Test
import java.nio.file.Path
import kotlin.test.assertEquals

/** docs/battle/features/siege.md: a player is the body of their hero; a replay, which nobody plays, shows it. */
internal class PlayedHeroRendererTest {
    private val champion = unitDef("champion")
    private val guard = unitDef("guard")
    private val heroDies = Died(unitId = 1, killerId = 2)

    @Test
    fun `a hero that a player controls is not shown, the other units are`() {
        val siege = YamlContentCatalog(Path.of("data")).resolve("last-keep")
        val siegeDef = checkNotNull(siege.definition.scenario.siege)
        val siegeRoster = SiegeRoster().apply { this.siege = LiveSiege(SessionPlan(siege, seed = 1L), siegeDef) }

        val expected = listOf("spawn 2 guard", "update 2", "despawn 2")
        assertEquals(expected, callsOfALife(siegeRoster))
    }

    @Test
    fun `without a siege to play, a hero is shown like any unit`() {
        val expected = listOf(
            "spawn 1 champion",
            "spawn 2 guard",
            "event $heroDies",
            "update 1",
            "update 2",
            "despawn 1",
            "despawn 2",
        )
        assertEquals(expected, callsOfALife(SiegeRoster()))
    }

    private fun callsOfALife(siegeRoster: SiegeRoster): List<String> {
        val shown = RecordingRenderer()
        val renderer = PlayedHeroRenderer(shown, siegeRoster)
        renderer.spawn(view(id = 1, type = "champion", Team.BLUE), champion)
        renderer.spawn(view(id = 2, type = "guard"), guard)
        renderer.onEvent(heroDies)
        renderer.update(view(id = 1, type = "champion", Team.BLUE))
        renderer.update(view(id = 2, type = "guard"))
        renderer.despawn(1)
        renderer.despawn(2)
        return shown.calls
    }
}
