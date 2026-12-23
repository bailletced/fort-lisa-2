package fortlisa.apps.server.command

import fortlisa.apps.server.ChatLines
import fortlisa.apps.server.ServerHarness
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
 * The player commands of architecture.md §Serveur, typed by a connected player: what they answer and what they ask
 * the MatchRunner for. What the tick task does with the requests is MatchRunnerTest's subject.
 */
@EnvTest
internal class ServerCommandsTest {
    @Test
    fun `scenario load plans a session with the scenario's own seed`(env: Env) {
        val harness = ServerHarness(env)

        harness.type("scenario load mixed-20v20")
        harness.tick()

        val plan = harness.server.matchRunner.currentPlan
        assertEquals("mixed-20v20", plan?.scenarioId)
        assertEquals(harness.contentCatalog.resolve("mixed-20v20").definition.scenario.seed, plan?.seed)
        assertEquals("loading mixed-20v20", harness.chatLines().first())
    }

    @Test
    fun `an unknown scenario answers the loader's error and plans nothing`(env: Env) {
        val harness = ServerHarness(env)

        harness.type("scenario load no-such-scenario")
        harness.tick()

        assertNull(harness.server.matchRunner.currentPlan)
        assertEquals(
            listOf("ERROR scenarios/no-such-scenario.yaml: unknown scenario 'no-such-scenario'"),
            harness.chatLines(),
        )
    }

    @Test
    fun `battle and trace commands without a scenario say that none is loaded`(env: Env) {
        val harness = ServerHarness(env)

        harness.type("battle start", "battle reset", "trace record on")
        harness.tick()

        assertEquals(List(3) { ChatLines.NO_SCENARIO }, harness.chatLines())
    }

    @Test
    fun `battle reset plans the same definition and seed, without the replay`(env: Env) {
        val harness = ServerHarness(env)
        harness.type("replay play $GOLDEN")
        harness.tick()
        val replayed = harness.server.matchRunner.currentPlan

        harness.type("battle reset")
        harness.tick()

        assertEquals(replayed?.copy(replay = null), harness.server.matchRunner.currentPlan)
        assertTrue("resetting mixed-20v20" in harness.chatLines())
    }

    @Test
    fun `replay play plans the replay's scenario and seed, with the replay`(env: Env) {
        val harness = ServerHarness(env)

        harness.type("replay play $GOLDEN")
        harness.tick()

        val replay = JsonReplayReader().read(GOLDEN)
        val plan = harness.server.matchRunner.currentPlan
        assertEquals("mixed-20v20", plan?.scenarioId)
        assertEquals(replay, plan?.replay)
        assertEquals(replay.seed, plan?.seed)
        assertEquals("replaying $GOLDEN (mixed-20v20, seed ${replay.seed})", harness.chatLines().first())
    }

    @Test
    fun `a replay that cannot be read answers the reader's error and plans nothing`(env: Env, @TempDir dir: Path) {
        val harness = ServerHarness(env)
        val broken = dir.resolve("broken.replay.json").also { it.writeText("{") }

        harness.type("replay play $broken")
        harness.tick()

        assertNull(harness.server.matchRunner.currentPlan)
        assertTrue(harness.chatLines().single().startsWith("ERROR $broken"), harness.chatLines().single())
    }

    @Test
    fun `debug nav answers its new state, on then off`(env: Env) {
        val harness = ServerHarness(env)

        harness.type("debug nav", "debug nav")
        harness.tick()

        assertEquals(listOf("debug nav on", "debug nav off"), harness.chatLines())
    }

    private companion object {
        const val GOLDEN = "data/goldens/mixed-20v20.replay.json"
    }
}
