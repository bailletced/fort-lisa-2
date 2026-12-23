package fortlisa.apps.server.runner

import fortlisa.apps.server.FortLisaServer
import fortlisa.apps.server.RecordingSender
import fortlisa.apps.server.RecordingTraceFiles
import fortlisa.battle.application.fixtures.RecordingTraceSink
import fortlisa.battle.application.reader.ResolvedScenario
import fortlisa.battle.domain.api.BattleStarted
import fortlisa.battle.domain.api.EndReason
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.StartBattle
import fortlisa.battle.infra.content.YamlContentCatalog
import fortlisa.battle.infra.trace.JsonReplayReader
import net.minestom.server.entity.EntityType
import net.minestom.server.instance.Instance
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import org.junit.jupiter.api.Test
import java.nio.file.Path
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The tick task of architecture.md §Serveur, driven like a player would: requests are left by commands, and the
 * scheduler runs the task (env.tick()); the session is observed through the trace it writes.
 */
@EnvTest
internal class MatchRunnerTest {
    private val contentCatalog = YamlContentCatalog(Path.of("data"))

    @Test
    fun `commands left before a tick are applied at that tick, and the session's units appear`(env: Env) {
        val traceFiles = RecordingTraceFiles()
        val server = server(env, traceFiles)

        execute(env, "scenario load mixed-20v20", "trace record on", "battle start")
        env.tick()

        val trace = traceFiles.sinks.single()
        assertEquals(0, trace.header?.firstTick)
        assertEquals(listOf(0), trace.ticks)
        assertEquals(MatchPhase.BATTLE, trace.outputs.single().phase)
        assertTrue(BattleStarted in trace.outputs.single().events)
        assertEquals(40, unitDisplays(server.instance)) // mixed-20v20: 20 red + 20 blue
    }

    @Test
    fun `a new session closes the old trace without an end line, and shows only its own units`(env: Env) {
        val traceFiles = RecordingTraceFiles()
        val server = server(env, traceFiles)
        execute(env, "scenario load mixed-20v20", "trace record on", "battle start")
        repeat(times = 3) { env.tick() }

        execute(env, "battle reset", "trace record on")
        env.tick()

        val (oldTrace, newTrace) = traceFiles.sinks
        assertEquals(listOf(0, 1, 2), oldTrace.ticks)
        assertEquals(null, oldTrace.end)
        assertTrue(oldTrace.closed)
        // The reset session starts over at tick 0, in DEPLOY: StartBattle belonged to the old one.
        assertEquals(listOf(0), newTrace.ticks)
        assertEquals(MatchPhase.DEPLOY, newTrace.outputs.single().phase)
        assertEquals(40, unitDisplays(server.instance))
    }

    @Test
    fun `an ended battle is no longer stepped, and a trace asked for afterwards is closed at once`(env: Env) {
        val server = server(env, RecordingTraceFiles())
        val runner = server.matchRunner
        val trace = RecordingTraceSink()
        runner.replaceSession(SessionPlan(withMaxTicks(contentCatalog.resolve("mixed-20v20"), maxTicks = 3), seed = 1))
        runner.startTrace(TraceFile("memory", trace))
        runner.submit(StartBattle(0))
        repeat(times = 10) { env.tick() }

        val late = RecordingTraceSink()
        runner.startTrace(TraceFile("memory", late))
        env.tick()

        // engine.md §9: TIMEOUT at battleStartTick + maxTicks − 1 = 0 + 3 − 1
        assertEquals(listOf(0, 1, 2), trace.ticks)
        assertEquals(EndReason.TIMEOUT, trace.end?.result?.reason)
        assertEquals(listOf<RecordingTraceSink.Call>(RecordingTraceSink.Call.Close), late.calls)
    }

    @Test
    fun `a replayed golden reaches every expected hash at its tick, and its end`(env: Env) {
        val traceFiles = RecordingTraceFiles(keepOutputs = false)
        server(env, traceFiles)
        val golden = "data/goldens/pikemen-vs-troll.replay.json"
        val expected = checkNotNull(JsonReplayReader().read(golden).expected)

        execute(env, "replay play $golden", "trace record on")
        val ended = env.tickWhile(
            { traceFiles.sinks.single().closed.not() },
            Duration.ofMinutes(BATTLE_TIMEOUT_MINUTES),
        )

        val trace = traceFiles.sinks.single()
        val hashByTick = trace.ticks.zip(trace.hashes).toMap()
        assertTrue(ended, "the replayed battle did not end in time")
        assertEquals(expected.hashes, expected.hashes.keys.associateWith { hashByTick[it] })
        assertEquals(expected.endTick, trace.ticks.last())
        assertEquals(expected.finalHash, trace.hashes.last())
    }

    private fun execute(env: Env, vararg commands: String) {
        val sender = RecordingSender()
        for (command in commands) env.process().command().execute(sender, command)
    }

    private fun unitDisplays(instance: Instance) = instance.entities.count { it.entityType == EntityType.BLOCK_DISPLAY }

    private fun withMaxTicks(scenario: ResolvedScenario, maxTicks: Int): ResolvedScenario {
        val definition = scenario.definition
        return scenario.copy(definition = definition.copy(scenario = definition.scenario.copy(maxTicks = maxTicks)))
    }

    private fun server(env: Env, traceFiles: RecordingTraceFiles) =
        FortLisaServer(env.process(), contentCatalog, ENGINE_VERSION, JsonReplayReader(), traceFiles)

    private companion object {
        const val ENGINE_VERSION = "test"
        const val BATTLE_TIMEOUT_MINUTES = 5L
    }
}
