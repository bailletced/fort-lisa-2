package fortlisa.apps.server.runner

import fortlisa.apps.server.RecordingTraceFiles
import fortlisa.apps.server.ServerHarness
import fortlisa.apps.server.chat.ChatLines
import fortlisa.apps.server.render.CLIENT_DELAY_TICKS
import fortlisa.apps.server.render.PlaceholderProjectileRenderer
import fortlisa.apps.server.render.RecordingRenderer
import fortlisa.apps.server.render.RenderDriver
import fortlisa.battle.application.fixtures.RecordingTraceSink
import fortlisa.battle.application.port.TeamStats
import fortlisa.battle.application.port.TraceSink
import fortlisa.battle.application.reader.ResolvedScenario
import fortlisa.battle.domain.api.BattleStarted
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.MatchResult
import fortlisa.battle.domain.api.StartBattle
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.hash.StateHash
import fortlisa.battle.infra.trace.JsonReplayReader
import fortlisa.battle.infra.trace.JsonReplayWriter
import net.minestom.server.entity.EntityType
import net.minestom.server.network.packet.server.play.ParticlePacket
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.IOException
import java.nio.file.Path
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.io.path.exists
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The tick task of architecture.md §Serveur, driven by a connected player: commands are typed, the scheduler runs the
 * task, and the session is observed through the chat and the trace it writes.
 */
@EnvTest
internal class MatchRunnerTest {
    @Test
    fun `commands left before a tick are applied at that tick, and the session's units appear`(env: Env) {
        val traceFiles = RecordingTraceFiles()
        val harness = ServerHarness(env, traceFiles)

        harness.type("scenario load mixed-20v20", "trace record on", "battle start")
        harness.tickUntil { traceFiles.sinks.singleOrNull()?.ticks?.isNotEmpty() == true }

        val trace = traceFiles.sinks.single()
        assertEquals(0, trace.header?.firstTick)
        assertEquals(0, trace.ticks.first())
        assertEquals(MatchPhase.BATTLE, trace.outputs.first().phase)
        assertTrue(BattleStarted in trace.outputs.first().events)
        assertEquals(40, unitDisplays(harness)) // mixed-20v20: 20 red + 20 blue
        assertTrue("SCENARIO mixed-20v20 seed=1" in harness.chatLines(), harness.chatLines().toString())
        assertTrue("TRACE memory:mixed-20v20" in harness.chatLines(), harness.chatLines().toString())
    }

    @Test
    fun `a new session closes the old trace without an end line, and shows only its own units`(env: Env) {
        val traceFiles = RecordingTraceFiles()
        val harness = ServerHarness(env, traceFiles)
        harness.type("scenario load mixed-20v20", "trace record on", "battle start")
        harness.tickUntil { traceFiles.sinks.singleOrNull()?.ticks?.size == 3 }

        harness.type("battle reset", "trace record on")
        harness.tickUntil { traceFiles.sinks.size == 2 && traceFiles.sinks[1].ticks.isNotEmpty() }

        val (oldTrace, newTrace) = traceFiles.sinks
        assertEquals(listOf(0, 1, 2), oldTrace.ticks)
        assertEquals(null, oldTrace.end)
        assertTrue(oldTrace.closed)
        // The reset session starts over at tick 0, in DEPLOY: StartBattle belonged to the old one.
        assertEquals(0, newTrace.ticks.first())
        assertEquals(MatchPhase.DEPLOY, newTrace.outputs.first().phase)
        assertEquals(40, unitDisplays(harness))
    }

    @Test
    fun `a command left before a reset does not reach the new session`(env: Env) {
        val traceFiles = RecordingTraceFiles()
        val harness = ServerHarness(env, traceFiles)
        harness.type("scenario load mixed-20v20")
        harness.tickUntil { harness.chatLines().any { it.startsWith("SCENARIO") } }

        harness.type("battle start", "battle reset", "trace record on") // in one tick
        harness.tickUntil { traceFiles.sinks.singleOrNull()?.ticks?.isNotEmpty() == true }

        assertEquals(MatchPhase.DEPLOY, traceFiles.sinks.single().outputs.first().phase)
    }

    @Test
    fun `trace record off closes the trace without an end line, and later ticks are not recorded`(env: Env) {
        val traceFiles = RecordingTraceFiles()
        val harness = ServerHarness(env, traceFiles)
        harness.type("scenario load mixed-20v20", "trace record on", "battle start")
        harness.tickUntil { traceFiles.sinks.singleOrNull()?.ticks?.size == 2 }

        harness.type("trace record off") // applied at the next tick, before its step
        harness.tick(times = 5)
        harness.type("trace record off")
        harness.tick()

        val trace = traceFiles.sinks.single()
        assertEquals(listOf(0, 1), trace.ticks)
        assertEquals(RecordingTraceSink.Call.Close, trace.calls.last())
        assertEquals(null, trace.end)
        val lines = harness.chatLines()
        assertTrue(ChatLines.BATTLE_STARTING in lines, lines.toString())
        assertEquals(
            listOf("TRACE stopped memory:mixed-20v20", ChatLines.NO_TRACE),
            lines.filter { it.startsWith("TRACE stopped") || it == ChatLines.NO_TRACE },
        )
    }

    @Test
    fun `a trace file is named after the session, announced, and written`(env: Env, @TempDir dir: Path) {
        val clock = Clock.fixed(Instant.parse("2026-12-23T21:05:00.123Z"), ZoneOffset.UTC)
        val harness = ServerHarness(env, JsonlTraceFiles(dir, clock))

        harness.type("scenario load mixed-20v20", "trace record on")
        harness.tickUntil { harness.chatLines().any { it.startsWith("TRACE") } }

        val file = dir.resolve("mixed-20v20-20261223-210500-123.jsonl.gz")
        assertTrue("TRACE $file" in harness.chatLines(), harness.chatLines().toString())
        assertTrue(file.exists())
    }

    @Test
    fun `an ended battle gives its result, is no longer stepped, and records no late trace`(env: Env) {
        val traceFiles = RecordingTraceFiles()
        val harness = ServerHarness(env, traceFiles)
        val scenario = withMaxTicks(harness.contentCatalog.resolve("mixed-20v20"), maxTicks = 3)
        harness.server.matchRunner.replaceSession(SessionPlan(scenario, seed = 1))
        harness.type("trace record on", "battle start")
        harness.tickUntil { harness.chatLines().any { it.startsWith("RESULT") } }

        harness.type("trace record on")
        harness.tick(times = 5)

        // engine.md §9: TIMEOUT at battleStartTick + maxTicks − 1 = 0 + 3 − 1
        val trace = traceFiles.sinks.single()
        assertEquals(listOf(0, 1, 2), trace.ticks)
        assertTrue(harness.chatLines().any { it.startsWith("RESULT winner=draw reason=timeout tick=2 hash=") })
        assertEquals("TRACE not recorded: the battle has ended", harness.chatLines().last())
    }

    @Test
    fun `the wounds of the last blow are shown after the end`(env: Env) {
        val harness = ServerHarness(env)
        harness.type("replay play $GOLDEN")
        harness.tickUntil { harness.chatLines().any { it.startsWith("RESULT") } }

        val wounds = harness.connection.trackIncoming(ParticlePacket::class.java)
        harness.tick(times = CLIENT_DELAY_TICKS)

        assertTrue(wounds.collect().isNotEmpty())
    }

    @Test
    fun `whoever still lives stands at rest after the end, and the dead lie where they fell`(env: Env) {
        val renderer = RecordingRenderer()
        val matchRunner = MatchRunner(
            RenderDriver(renderer, PlaceholderProjectileRenderer(env.createFlatInstance())),
            engineVersion = "test",
            traceFiles = RecordingTraceFiles(),
            listener = MatchRunnerListeners(emptyList()),
        )
        val scenario = withMaxTicks(ServerHarness(env).contentCatalog.resolve("mixed-20v20"), maxTicks = 400)
        val plan = SessionPlan(scenario, seed = 1)
        matchRunner.replaceSession(plan)
        matchRunner.submit(StartBattle(0), plan)

        repeat(400) { matchRunner.tick() }
        assertTrue("walk" in renderer.animations.values)
        matchRunner.tick()

        assertEquals(setOf("idle", "death"), renderer.animations.values.toSet())
    }

    @Test
    fun `a trace that fails at its last line costs the battle neither its result nor the next reset`(env: Env) {
        val fullDisk = object : TraceSink by RecordingTraceSink() {
            override fun end(result: MatchResult, stats: Map<Team, TeamStats>) = throw IOException("disk full")

            override fun close() = throw IOException("disk full")
        }
        val harness = ServerHarness(env, traceFiles = { TraceFile("memory:$it", fullDisk) })
        val scenario = withMaxTicks(harness.contentCatalog.resolve("mixed-20v20"), maxTicks = 3)
        harness.server.matchRunner.replaceSession(SessionPlan(scenario, seed = 1))

        harness.type("trace record on", "battle start")
        harness.tickUntil { harness.chatLines().any { it.startsWith("RESULT") } }
        harness.type("trace record on", "battle reset")
        harness.tick(times = 2)

        assertEquals(1, harness.chatLines().count { it == "ERROR trace memory:mixed-20v20: disk full" })
        assertEquals(2, harness.chatLines().count { it.startsWith("SCENARIO") })
    }

    @Test
    fun `a trace that fails when it is closed is not announced as stopped`(env: Env) {
        val fullDisk = object : TraceSink by RecordingTraceSink() {
            override fun close() = throw IOException("disk full")
        }
        val harness = ServerHarness(env, traceFiles = { TraceFile("memory:$it", fullDisk) })

        harness.type("scenario load mixed-20v20", "trace record on")
        harness.tickUntil { harness.chatLines().any { it.startsWith("TRACE") } }
        harness.type("trace record off")
        harness.tick()

        assertEquals("ERROR trace memory:mixed-20v20: disk full", harness.chatLines().last())
    }

    @Test
    fun `a session that cannot start is reported once, and the battle in progress goes on`(env: Env) {
        val failures = mutableListOf<Throwable>()
        env.process().exception().setExceptionHandler(failures::add)
        val traceFiles = RecordingTraceFiles()
        val harness = ServerHarness(env, traceFiles)
        harness.type("scenario load mixed-20v20", "trace record on", "battle start")
        harness.tickUntil { traceFiles.sinks.singleOrNull()?.ticks?.size == 2 }

        val scenario = harness.contentCatalog.resolve("mixed-20v20")
        val arena = scenario.definition.arena.copy(id = "broken", floorBlock = "grass_blok")
        val broken = scenario.copy(definition = scenario.definition.copy(arena = arena))
        harness.server.matchRunner.replaceSession(SessionPlan(broken, seed = 1))
        harness.tick(times = 4)

        assertEquals(1, failures.size, failures.toString())
        // The failed tick steps nothing; the three others do.
        assertEquals(listOf(0, 1, 2, 3, 4), traceFiles.sinks.single().ticks)
    }

    @Test
    fun `a replayed golden ends with REPLAY OK and its expected hash`(env: Env) {
        val harness = ServerHarness(env)
        val expected = checkNotNull(JsonReplayReader().read(GOLDEN).expected)

        harness.type("replay play $GOLDEN")
        harness.tickUntil { harness.chatLines().any { it.startsWith("RESULT") } }

        assertTrue("SCENARIO pikemen-vs-troll seed=1 (replay)" in harness.chatLines(), harness.chatLines().toString())
        val replayOk = "REPLAY OK tick=${expected.endTick} hash=${StateHash.toHex(expected.finalHash)}"
        assertTrue(replayOk in harness.chatLines(), harness.chatLines().toString())
    }

    @Test
    fun `a replay with one changed hash reports DIVERGED at that tick`(env: Env, @TempDir dir: Path) {
        val harness = ServerHarness(env)
        val golden = JsonReplayReader().read(GOLDEN)
        val expected = checkNotNull(golden.expected)
        val changed = dir.resolve("changed.replay.json").toString()
        val realHash = expected.hashes.getValue(TICK_100)
        JsonReplayWriter().write(
            changed,
            golden.copy(expected = expected.copy(hashes = expected.hashes + (TICK_100 to 1L))),
        )

        harness.type("replay play $changed")
        harness.tickUntil { harness.chatLines().any { it.startsWith("RESULT") } }

        val diverged = "DIVERGED tick=100 expected=0000000000000001 actual=${StateHash.toHex(realHash)}"
        assertEquals(
            listOf(diverged),
            harness.chatLines().filter { it.startsWith("DIVERGED") || it.startsWith("REPLAY") },
        )
    }

    private fun unitDisplays(harness: ServerHarness) =
        harness.server.instance.entities.count { it.entityType == EntityType.BLOCK_DISPLAY }

    private fun withMaxTicks(scenario: ResolvedScenario, maxTicks: Int): ResolvedScenario {
        val definition = scenario.definition
        return scenario.copy(definition = definition.copy(scenario = definition.scenario.copy(maxTicks = maxTicks)))
    }

    private companion object {
        const val GOLDEN = "data/goldens/pikemen-vs-troll.replay.json"
        const val TICK_100 = 100
    }
}
