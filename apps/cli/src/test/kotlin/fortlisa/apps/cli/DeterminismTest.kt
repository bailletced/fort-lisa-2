package fortlisa.apps.cli

import fortlisa.battle.application.fixtures.RecordingTraceSink
import fortlisa.battle.application.usecase.RunBattle
import fortlisa.battle.infra.content.YamlContentCatalog
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** docs/test-strategy.md, named test: every scenario of data/, played twice, gives the same list of hashes. */
class DeterminismTest {
    @Test
    fun `every scenario of data played twice gives the same hash at every tick`() {
        val catalog = YamlContentCatalog(Path.of("data"))
        val scenarioIds = catalog.scenarioIds()

        assertTrue(scenarioIds.isNotEmpty())
        for (scenarioId in scenarioIds) {
            val hashes = List(2) {
                val sink = RecordingTraceSink(keepOutputs = false)
                RunBattle(catalog, "test")(scenarioId, seedOverride = null, trace = sink, debug = false)
                sink.hashes
            }
            assertEquals(hashes[0], hashes[1], scenarioId)
        }
    }
}
