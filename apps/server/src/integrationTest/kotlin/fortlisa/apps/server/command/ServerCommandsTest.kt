package fortlisa.apps.server.command

import fortlisa.apps.server.FortLisaServer
import fortlisa.apps.server.RecordingSender
import fortlisa.battle.infra.content.YamlContentCatalog
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import org.junit.jupiter.api.Test
import java.nio.file.Path
import kotlin.test.assertEquals
import kotlin.test.assertNull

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
    fun `without the trace and replay adapters, trace and replay commands say they are unavailable`(env: Env) {
        server(env)
        val sender = RecordingSender()
        env.process().command().execute(sender, "scenario load mixed-20v20")

        env.process().command().execute(sender, "trace record on")
        env.process().command().execute(sender, "replay play data/goldens/mixed-20v20.replay.json")

        assertEquals(
            listOf(
                "ERROR trace: traces cannot be written yet (no TraceSink is wired into the server)",
                "ERROR data/goldens/mixed-20v20.replay.json: " +
                    "replays cannot be read yet (no ReplayReader is wired into the server)",
            ),
            sender.messages.drop(1),
        )
    }

    @Test
    fun `debug nav toggles the engine's particles`(env: Env) {
        server(env)
        val sender = RecordingSender()

        repeat(times = 2) { env.process().command().execute(sender, "debug nav") }

        assertEquals(listOf("debug nav on", "debug nav off"), sender.messages)
    }

    private val contentCatalog = YamlContentCatalog(Path.of("data"))

    private fun server(env: Env) = FortLisaServer(env.process(), contentCatalog, engineVersion = "test")
}
