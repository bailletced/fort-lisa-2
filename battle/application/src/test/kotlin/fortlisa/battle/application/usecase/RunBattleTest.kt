package fortlisa.battle.application.usecase

import fortlisa.battle.application.fixtures.InMemoryContentCatalog
import fortlisa.battle.application.fixtures.RecordingTraceSink
import fortlisa.battle.application.reader.Fingerprints
import fortlisa.battle.application.reader.ResolvedScenario
import fortlisa.battle.application.replay.RecordedCommand
import fortlisa.battle.domain.api.BattleStarted
import fortlisa.battle.domain.api.EndReason
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.MatchResult
import fortlisa.battle.domain.fixtures.TestDefinitions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class RunBattleTest {
    private val catalog = InMemoryContentCatalog(
        ResolvedScenario(
            TestDefinitions.duel(maxTicks = 5),
            Fingerprints("a".repeat(64), "b".repeat(64), "c".repeat(64)),
        ),
    )

    @Test
    fun `the battle starts at tick 0 and is played to the end`() {
        val sink = RecordingTraceSink()

        val report = RunBattle(catalog, "0.1.0")("duel", seedOverride = null, trace = sink, debug = false)

        val outputs = sink.outputs
        assertEquals(MatchPhase.BATTLE, outputs.first().phase)
        assertTrue(BattleStarted in outputs.first().events)
        assertEquals(MatchPhase.ENDED, outputs.last().phase)
        assertEquals(MatchResult(winner = null, endTick = 4, reason = EndReason.TIMEOUT), report.result)
        assertEquals(outputs.last().stateHash, report.finalHash)
        assertEquals(listOf(RecordedCommand(tick = 0, playerId = 0, type = "StartBattle")), report.replay.commands)
        assertEquals(report.finalHash, assertNotNull(report.replay.expected).finalHash)
    }

    @Test
    fun `the scenario seed is used unless a seed is given`() {
        val runBattle = RunBattle(catalog, "0.1.0")

        assertEquals(1L, runBattle("duel", seedOverride = null, trace = null, debug = false).replay.seed)
        assertEquals(42L, runBattle("duel", seedOverride = 42, trace = null, debug = false).replay.seed)
    }

    @Test
    fun `debug outputs carry the debug information`() {
        val sink = RecordingTraceSink()

        RunBattle(catalog, "0.1.0")("duel", seedOverride = null, trace = sink, debug = true)

        assertTrue(sink.outputs.all { it.debug != null })
    }
}
