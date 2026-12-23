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

        ReplayBattle(catalog, "0.1.0")(late, trace = sink, debug = true)

        val outputs = sink.outputs
        assertEquals(listOf(MatchPhase.DEPLOY, MatchPhase.DEPLOY, MatchPhase.DEPLOY), outputs.take(3).map { it.phase })
        assertEquals(MatchPhase.BATTLE, outputs[3].phase)
        assertTrue(BattleStarted in outputs[3].events)
        assertTrue(outputs.all { it.debug != null })
    }

    @Test
    fun `commands are played in tick order, even when the file lists them otherwise`() {
        val sink = RecordingTraceSink(keepOutputs = false)
        val report = RunBattle(catalog, "0.1.0")("duel", seedOverride = null, trace = null, debug = false)
        val unsorted = report.replay.copy(
            commands = listOf(
                RecordedCommand(tick = 5, playerId = 0, type = "StartBattle"),
                RecordedCommand(tick = 2, playerId = 0, type = "StartBattle"),
            ),
        )

        val replayed = ReplayBattle(catalog, "0.1.0")(unsorted, trace = sink, debug = false)

        // maxTicks 30 from a start at tick 2: the timeout ends the match at tick 2 + 29 at the latest.
        assertEquals(2, replayed.replay.commands.first().tick)
        assertTrue(replayed.result.endTick <= 31)
    }

    @Test
    fun `the replay seed is used`() {
        val report = RunBattle(catalog, "0.1.0")("duel", seedOverride = 77, trace = null, debug = false)

        assertEquals(77L, ReplayBattle(catalog, "0.1.0")(report.replay, trace = null, debug = false).replay.seed)
    }

    @Test
    fun `an unknown command type is refused`() {
        val report = RunBattle(catalog, "0.1.0")("duel", seedOverride = null, trace = null, debug = false)
        val unknown = report.replay.copy(commands = listOf(RecordedCommand(tick = 0, playerId = 0, type = "PlaceUnit")))

        assertFailsWith<IllegalArgumentException> {
            ReplayBattle(catalog, "0.1.0")(unknown, trace = null, debug = false)
        }
    }
}
