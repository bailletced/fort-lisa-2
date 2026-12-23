package fortlisa.apps.server.command

import fortlisa.apps.server.FortLisaServer
import fortlisa.apps.server.RecordingSender
import fortlisa.apps.server.RecordingTraceFiles
import fortlisa.battle.infra.content.YamlContentCatalog
import fortlisa.battle.infra.trace.JsonReplayReader
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.writeText
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The player commands of architecture.md §Serveur, as a player types them: what they answer and what they ask the
 * MatchRunner for. Nothing here ticks: what the tick does with the requests is MatchRunnerTest's subject.
 */
@EnvTest
internal class ServerCommandsTest {
    @Test
    fun `scenario load plans a session with the scenario's own seed`(env: Env) {
        val server = server(env)
        val sender = RecordingSender()

        env.process().command().execute(sender, "scenario load mixed-20v20")

        val plan = server.matchRunner.currentPlan
        assertEquals("mixed-20v20", plan?.scenarioId)
        assertEquals(contentCatalog.resolve("mixed-20v20").definition.scenario.seed, plan?.seed)
        assertEquals(listOf("loading mixed-20v20"), sender.messages)
    }

    @Test
    fun `an unknown scenario answers the loader's error and plans nothing`(env: Env) {
        val server = server(env)
        val sender = RecordingSender()

        env.process().command().execute(sender, "scenario load no-such-scenario")

        assertNull(server.matchRunner.currentPlan)
        assertEquals(
            listOf("ERROR scenarios/no-such-scenario.yaml: unknown scenario 'no-such-scenario'"),
            sender.messages,
        )
    }

    @Test
    fun `battle and trace commands without a scenario say that none is loaded`(env: Env) {
        server(env)
        val sender = RecordingSender()

        for (command in listOf("battle start", "battle reset", "trace record on")) {
            env.process().command().execute(sender, command)
        }

        assertEquals(List(3) { NO_SCENARIO }, sender.messages)
    }

    @Test
    fun `battle reset plans the same definition and seed, without the replay`(env: Env) {
        val server = server(env)
        val sender = RecordingSender()
        env.process().command().execute(sender, "scenario load pikemen-vs-troll")
        val loaded = server.matchRunner.currentPlan

        env.process().command().execute(sender, "battle reset")

        assertEquals(loaded, server.matchRunner.currentPlan)
        assertEquals("resetting pikemen-vs-troll", sender.messages.last())
    }

    @Test
    fun `replay play plans the replay's scenario and seed, with the replay`(env: Env) {
        val server = server(env)
        val sender = RecordingSender()
        val golden = "data/goldens/mixed-20v20.replay.json"

        env.process().command().execute(sender, "replay play $golden")

        val plan = server.matchRunner.currentPlan
        assertEquals("mixed-20v20", plan?.scenarioId)
        assertEquals(JsonReplayReader().read(golden), plan?.replay)
        assertEquals(plan?.replay?.seed, plan?.seed)
        assertEquals(listOf("replaying $golden (mixed-20v20, seed ${plan?.seed})"), sender.messages)
    }

    @Test
    fun `a replay that cannot be read answers the reader's error and plans nothing`(env: Env, @TempDir dir: Path) {
        val server = server(env)
        val sender = RecordingSender()
        val broken = dir.resolve("broken.replay.json").also { it.writeText("{") }

        env.process().command().execute(sender, "replay play $broken")

        assertNull(server.matchRunner.currentPlan)
        assertTrue(sender.messages.single().startsWith("ERROR $broken"), sender.messages.single())
    }

    @Test
    fun `trace record on opens a trace file named after the loaded scenario`(env: Env) {
        val traceFiles = RecordingTraceFiles()
        server(env, traceFiles)
        val sender = RecordingSender()
        env.process().command().execute(sender, "scenario load mixed-20v20")

        env.process().command().execute(sender, "trace record on")

        assertEquals(1, traceFiles.sinks.size)
        assertEquals(listOf("loading mixed-20v20"), sender.messages) // the runner announces the file at the next tick
    }

    @Test
    fun `debug nav toggles the engine's particles`(env: Env) {
        server(env)
        val sender = RecordingSender()

        repeat(times = 2) { env.process().command().execute(sender, "debug nav") }

        assertEquals(listOf("debug nav on", "debug nav off"), sender.messages)
    }

    private val contentCatalog = YamlContentCatalog(Path.of("data"))

    private fun server(env: Env, traceFiles: RecordingTraceFiles = RecordingTraceFiles()) =
        FortLisaServer(env.process(), contentCatalog, "test", JsonReplayReader(), traceFiles)
}
