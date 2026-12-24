package fortlisa.apps.server.command

import fortlisa.apps.server.RecordingTraceFiles
import fortlisa.apps.server.ServerHarness
import fortlisa.apps.server.chat.ChatLines
import fortlisa.battle.infra.content.YamlContentCatalog
import fortlisa.battle.infra.trace.JsonReplayReader
import fortlisa.battle.infra.trace.JsonReplayWriter
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Path
import kotlin.io.path.readText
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
    fun `battle and trace commands without a scenario say that none is loaded, and leave nothing behind`(env: Env) {
        val traceFiles = RecordingTraceFiles()
        val harness = ServerHarness(env, traceFiles)

        harness.type("battle start", "battle reset", "trace record on", "trace record off")
        harness.tick()
        harness.type("scenario load mixed-20v20")
        harness.tickUntil { harness.chatLines().any { it.startsWith("SCENARIO") } }

        assertEquals(List(4) { ChatLines.NO_SCENARIO }, harness.chatLines().take(4))
        assertEquals(emptyList(), traceFiles.sinks) // no trace request was waiting for the session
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
    fun `a replay recorded on other content answers FINGERPRINT_MISMATCH and plans nothing`(
        env: Env,
        @TempDir dir: Path,
    ) {
        val harness = ServerHarness(env)
        val golden = JsonReplayReader().read(GOLDEN)
        val other = dir.resolve("other-arena.replay.json").toString()
        JsonReplayWriter().write(
            other,
            golden.copy(fingerprints = golden.fingerprints.copy(arenaSha256 = "0".repeat(64))),
        )

        harness.type("replay play $other")

        assertNull(harness.server.matchRunner.currentPlan)
        assertEquals(listOf("FINGERPRINT_MISMATCH arena"), harness.chatLines())
    }

    @Test
    fun `battle start is refused while a replay plays its own commands`(env: Env) {
        val harness = ServerHarness(env)

        harness.type("replay play $GOLDEN", "battle start")

        assertEquals(ChatLines.START_DURING_REPLAY, harness.chatLines().last())
    }

    @Test
    fun `an arena with a block Minecraft does not know is refused by scenario load and replay play`(
        env: Env,
        @TempDir dir: Path,
    ) {
        File("data").copyRecursively(dir.toFile())
        val arenaFile = dir.resolve("arenas/flat-small.yaml")
        arenaFile.writeText(arenaFile.readText().replace("floorBlock: grass_block", "floorBlock: grass_blok"))
        val harness = ServerHarness(env, contentCatalog = YamlContentCatalog(dir))

        harness.type("scenario load mixed-20v20", "replay play $GOLDEN")

        assertNull(harness.server.matchRunner.currentPlan)
        val lines = harness.chatLines()
        assertEquals(2, lines.size, lines.toString())
        assertTrue(lines.all { it.startsWith("ERROR arenas/flat-small.yaml: ") }, lines.toString())
    }

    @Test
    fun `a replay recorded by another engine version is warned about, then played`(env: Env, @TempDir dir: Path) {
        val harness = ServerHarness(env)
        val older = dir.resolve("older.replay.json").toString()
        JsonReplayWriter().write(older, JsonReplayReader().read(GOLDEN).copy(engineVersion = "0.0.9"))

        harness.type("replay play $older")

        assertEquals("WARN engineVersion=0.0.9→${ServerHarness.ENGINE_VERSION}", harness.chatLines().first())
        assertEquals("mixed-20v20", harness.server.matchRunner.currentPlan?.scenarioId)
    }

    @Test
    fun `debug nav answers its new state, on then off`(env: Env) {
        val harness = ServerHarness(env)

        harness.type("debug nav", "debug nav")
        harness.tick()

        assertEquals(listOf("debug nav on", "debug nav off"), harness.chatLines())
    }

    @Test
    fun `battle typed alone answers its usage and asks nothing of the MatchRunner`(env: Env) {
        val harness = ServerHarness(env)

        harness.type("battle")
        harness.tick()

        assertNull(harness.server.matchRunner.currentPlan)
        assertEquals(listOf("usage: /battle start|reset"), harness.chatLines())
    }

    @Test
    fun `every player command has a default executor, so that none typed alone stays silent`(env: Env) {
        ServerHarness(env)

        val commands = env.process().command().commands
        assertEquals(setOf("scenario", "battle", "replay", "trace", "debug"), commands.map { it.name }.toSet())
        assertEquals(emptyList(), commands.filter { it.defaultExecutor == null }.map { it.name })
    }

    private companion object {
        const val GOLDEN = "data/goldens/mixed-20v20.replay.json"
    }
}
