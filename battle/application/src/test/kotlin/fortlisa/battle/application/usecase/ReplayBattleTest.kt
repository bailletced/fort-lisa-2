package fortlisa.battle.application.usecase

import fortlisa.battle.application.fixtures.InMemoryContentCatalog
import fortlisa.battle.application.fixtures.RecordingTraceSink
import fortlisa.battle.application.reader.Fingerprints
import fortlisa.battle.application.reader.ResolvedScenario
import fortlisa.battle.application.replay.RecordedCommand
import fortlisa.battle.domain.api.BattleStarted
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.fixtures.TestDefinitions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ReplayBattleTest {
    private val catalog = InMemoryContentCatalog(
        ResolvedScenario(
            TestDefinitions.duel(maxTicks = 30),
            Fingerprints("a".repeat(64), "b".repeat(64), "c".repeat(64)),
        ),
    )

    @Test
    fun `replaying a battle reproduces every tick, its result and its replay`() {
        val original = RecordingTraceSink()
        val replayed = RecordingTraceSink()
        val report = RunBattle(catalog, "0.1.0")("duel", seedOverride = 5, trace = original, debug = false)

        val again = ReplayBattle(catalog, "0.1.0")(report.replay, trace = replayed, debug = false)

        assertEquals(original.hashes, replayed.hashes)
        assertEquals(report, again)
    }

    @Test
    fun `a recorded command is submitted just before the step that produces its tick`() {
        val sink = RecordingTraceSink()
        val report = RunBattle(catalog, "0.1.0")("duel", seedOverride = null, trace = null, debug = false)
        val late = report.replay.copy(commands = listOf(RecordedCommand(tick = 3, playerId = 0, type = "StartBattle")))

        ReplayBattle(catalog, "0.1.0")(late, trace = sink, debug = false)

        val outputs = sink.outputs
        assertEquals(listOf(MatchPhase.DEPLOY, MatchPhase.DEPLOY, MatchPhase.DEPLOY), outputs.take(3).map { it.phase })
        assertEquals(MatchPhase.BATTLE, outputs[3].phase)
        assertTrue(BattleStarted in outputs[3].events)
    }

    @Test
    fun `a replay that ReplayFormat refuses is not played`() {
        val report = RunBattle(catalog, "0.1.0")("duel", seedOverride = null, trace = null, debug = false)

        val error = assertFailsWith<IllegalArgumentException> {
            ReplayBattle(catalog, "0.1.0")(report.replay.copy(commands = emptyList()), trace = null, debug = false)
        }
        assertEquals("commands: no StartBattle: the battle would never start", error.message)
    }

    @Test
    fun `the replay seed is used`() {
        val report = RunBattle(catalog, "0.1.0")("duel", seedOverride = 77, trace = null, debug = false)

        assertEquals(77L, ReplayBattle(catalog, "0.1.0")(report.replay, trace = null, debug = false).replay.seed)
    }
}
