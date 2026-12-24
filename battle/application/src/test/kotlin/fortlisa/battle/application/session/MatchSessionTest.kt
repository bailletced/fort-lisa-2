package fortlisa.battle.application.session

import fortlisa.battle.application.fixtures.RecordingTraceSink
import fortlisa.battle.application.fixtures.RecordingTraceSink.Call
import fortlisa.battle.application.port.TeamStats
import fortlisa.battle.application.port.TraceHeader
import fortlisa.battle.application.port.TraceSink
import fortlisa.battle.application.reader.Fingerprints
import fortlisa.battle.application.reader.ResolvedScenario
import fortlisa.battle.application.replay.RecordedCommand
import fortlisa.battle.domain.api.Match
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.StartBattle
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.fixtures.TestDefinitions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class MatchSessionTest {
    private val fingerprints = Fingerprints("a".repeat(64), "b".repeat(64), "c".repeat(64))

    private fun duel(maxTicks: Int) = ResolvedScenario(TestDefinitions.duel(maxTicks), fingerprints)

    @Test
    fun `a trace given at construction starts at tick 0 with the session inputs`() {
        val scenario = duel(maxTicks = 5)
        val sink = RecordingTraceSink()

        MatchSession(scenario, seed = 7, engineVersion = "0.1.0", trace = sink)

        assertEquals(
            listOf<Call>(
                Call.Header(TraceHeader("0.1.0", 7, "duel", "b".repeat(64), scenario.definition, firstTick = 0)),
            ),
            sink.calls,
        )
    }

    @Test
    fun `every tick goes to the sink, then the end line and close when the match ends`() {
        val sink = RecordingTraceSink()
        val session = MatchSession(duel(maxTicks = 5), seed = 1, engineVersion = "0.1.0", trace = sink)
        session.submit(StartBattle(0))

        val outputs = buildList { while (session.match.phase != MatchPhase.ENDED) add(session.step()) }

        val result = assertNotNull(session.match.result)
        assertEquals((0..result.endTick).toList(), sink.ticks)
        assertEquals(outputs.map { it.stateHash }, sink.hashes)
        // Nobody reaches anybody in 5 ticks: both footmen survive, unharmed.
        val alive = TeamStats(survivors = 1, damageDealt = 0.0, kills = 0)
        assertEquals(
            listOf(Call.End(result, mapOf(Team.RED to alive, Team.BLUE to alive)), Call.Close),
            sink.calls.takeLast(2),
        )
    }

    @Test
    fun `the end line counts the kills and the damage of the team that eliminated the other`() {
        val sink = RecordingTraceSink(keepOutputs = false)
        val session = MatchSession(duel(maxTicks = 6000), seed = 1, engineVersion = "0.1.0", trace = sink)
        session.submit(StartBattle(0))
        while (session.match.phase != MatchPhase.ENDED) session.step()

        val end = assertNotNull(sink.end)

        assertEquals(Team.RED, end.result.winner)
        val red = end.stats.getValue(Team.RED)
        val blue = end.stats.getValue(Team.BLUE)
        assertEquals(1 to 1, red.survivors to red.kills)
        assertEquals(0 to 0, blue.survivors to blue.kills)
        // A sword_slash deals 16 × (1 − 0.2) = 12.8: red lands 10 hits (overkill included), blue 9 before dying.
        assertEquals(10 * 12.8, red.damageDealt, absoluteTolerance = 1e-9)
        assertEquals(9 * 12.8, blue.damageDealt, absoluteTolerance = 1e-9)
    }

    @Test
    fun `the session exposes a view of the match, never the aggregate`() {
        val session = MatchSession(duel(maxTicks = 5), seed = 1, engineVersion = "0.1.0")
        session.step()

        assertFalse(session.match is Match)
        assertEquals(0, session.match.tick)
    }

    @Test
    fun `a trace started mid-match begins at the next tick and replaces the active one without an end line`() {
        val first = RecordingTraceSink()
        val second = RecordingTraceSink()
        val session = MatchSession(duel(maxTicks = 50), seed = 1, engineVersion = "0.1.0", trace = first)
        repeat(3) { session.step() } // ticks 0..2

        session.startTrace(second)
        session.step()

        assertEquals(listOf(0, 1, 2), first.ticks)
        assertTrue(first.closed)
        assertNull(first.end)
        assertEquals(3, assertNotNull(second.header).firstTick)
        assertEquals(listOf(3), second.ticks)
    }

    @Test
    fun `a sink that fails is closed and dropped, and the battle goes on without a trace`() {
        val recorded = RecordingTraceSink()
        val full = object : TraceSink by recorded {
            override fun tick(output: TickOutput) = if (output.tick < 2) recorded.tick(output) else error("disk full")
        }
        val session = MatchSession(duel(maxTicks = 50), seed = 1, engineVersion = "0.1.0", trace = full)
        repeat(2) { session.step() } // ticks 0 and 1

        assertFailsWith<IllegalStateException> { session.step() }

        assertEquals(3, session.step().tick)
        assertEquals(listOf(0, 1), recorded.ticks)
        assertEquals(1, recorded.calls.count { it == Call.Close })
    }

    @Test
    fun `starting a trace after the end has no effect`() {
        val session = MatchSession(duel(maxTicks = 1), seed = 1, engineVersion = "0.1.0")
        session.submit(StartBattle(0))
        session.step()
        val late = RecordingTraceSink()

        session.startTrace(late)

        assertEquals(MatchPhase.ENDED, session.match.phase)
        assertEquals(emptyList(), late.calls)
    }

    @Test
    fun `stopping closes the active trace once, and later ticks are not written`() {
        val sink = RecordingTraceSink()
        val session = MatchSession(duel(maxTicks = 50), seed = 1, engineVersion = "0.1.0", trace = sink)
        session.step()

        session.stopTrace()
        session.stopTrace()
        session.step()

        assertEquals(listOf(0), sink.ticks)
        assertEquals(1, sink.calls.count { it == Call.Close })
        assertTrue(sink.closed)
    }

    @Test
    fun `a command is recorded with the tick it applies at`() {
        val session = MatchSession(duel(maxTicks = 50), seed = 1, engineVersion = "0.1.0")
        repeat(3) { session.step() } // ticks 0..2

        session.submit(StartBattle(0))
        session.step()
        session.submit(StartBattle(1)) // ignored by the engine outside DEPLOY, recorded all the same

        assertEquals(3, session.match.battleStartTick)
        assertEquals(
            listOf(RecordedCommand(3, 0, "StartBattle"), RecordedCommand(4, 1, "StartBattle")),
            session.toReplay().commands,
        )
    }

    @Test
    fun `the replay carries the session inputs and no expected outcome before the end`() {
        val scenario = duel(maxTicks = 50)
        val session = MatchSession(scenario, seed = 9, engineVersion = "1.2.3")
        session.step()

        val replay = session.toReplay()

        assertEquals(1, replay.format)
        assertEquals("1.2.3", replay.engineVersion)
        assertEquals(9L, replay.seed)
        assertEquals("flat-small", replay.arenaId)
        assertSame(fingerprints, replay.fingerprints)
        assertEquals("duel", replay.scenarioId)
        assertNull(replay.expected)
    }

    @Test
    fun `the replay of an ended match expects its result, final hash and the hash of every hundredth tick`() {
        val sink = RecordingTraceSink()
        val session = MatchSession(duel(maxTicks = 250), seed = 1, engineVersion = "0.1.0", trace = sink)
        session.submit(StartBattle(0))
        while (session.match.phase != MatchPhase.ENDED) session.step()

        val expected = assertNotNull(session.toReplay().expected)
        val result = assertNotNull(session.match.result)

        assertEquals(result.endTick, expected.endTick)
        assertEquals(result.winner, expected.winner)
        assertEquals(result.reason, expected.reason)
        assertEquals(session.match.stateHash, expected.finalHash)
        val hashOf = sink.ticks.zip(sink.hashes).toMap()
        val hundreds = (0..result.endTick step 100).toList()
        assertEquals(hundreds.associateWith { hashOf.getValue(it) }, expected.hashes)
        assertEquals(hundreds, expected.hashes.keys.toList())
    }
}
