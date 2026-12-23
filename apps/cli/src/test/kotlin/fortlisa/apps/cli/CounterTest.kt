package fortlisa.apps.cli

import fortlisa.battle.application.fixtures.RecordingTraceSink
import fortlisa.battle.application.usecase.RunBattle
import fortlisa.battle.domain.api.Team
import fortlisa.battle.infra.content.YamlContentCatalog
import org.junit.jupiter.api.Disabled
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** docs/test-strategy.md, named test: the counters wanted by the J1 balance. */
@Disabled("needs stream C: balancing of data/units/ in j1/c-balance (docs/roadmap.md §Équilibrage)")
class CounterTest {
    private val catalog = YamlContentCatalog(Path.of("data"))

    @Test
    fun `pikemen beat a troll of the same cost`() {
        val report = RunBattle(catalog, "test")("pikemen-vs-troll", seedOverride = null, trace = null, debug = false)

        assertEquals(Team.RED, report.result.winner)
    }

    @Test
    fun `a troll beats archers of the same cost and keeps at least half of its hit points`() {
        val sink = RecordingTraceSink()

        val report = RunBattle(catalog, "test")("archers-vs-troll", seedOverride = null, trace = sink, debug = false)

        assertEquals(Team.BLUE, report.result.winner)
        val troll = sink.outputs.last().units.single { it.type == "troll" }
        assertTrue(troll.hp >= troll.maxHp / 2, "troll hp ${troll.hp} of ${troll.maxHp}")
    }
}
