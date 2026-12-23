package fortlisa.apps.server

import fortlisa.battle.application.fixtures.RecordingTraceSink
import fortlisa.battle.application.usecase.RunBattle
import fortlisa.battle.infra.content.YamlContentCatalog
import fortlisa.battle.infra.trace.JsonReplayReader
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import org.junit.jupiter.api.Test
import java.nio.file.Path
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * docs/test-strategy.md, ServerHeadlessParityTest: the server runs the same battle as the headless use case (CLAUDE.md
 * rule 1: nothing Minestom computes flows back into the engine), hash for hash.
 */
@EnvTest
internal class ServerHeadlessParityTest {
    @Test
    fun `mixed-20v20 has the same hash on every tick in the server and in RunBattle`(env: Env) {
        val contentCatalog = YamlContentCatalog(Path.of("data"))
        val traceFiles = RecordingTraceFiles(keepOutputs = false)
        FortLisaServer(env.process(), contentCatalog, ENGINE_VERSION, JsonReplayReader(), traceFiles)
        val sender = RecordingSender()

        // All left before the first scheduled tick, as RunBattle submits StartBattle(0) before its first step.
        for (command in listOf("scenario load mixed-20v20", "trace record on", "battle start")) {
            env.process().command().execute(sender, command)
        }
        val ended = env.tickWhile(
            { traceFiles.sinks.singleOrNull()?.closed != true },
            Duration.ofMinutes(BATTLE_TIMEOUT_MINUTES),
        )
        val headlessTrace = RecordingTraceSink(keepOutputs = false)
        RunBattle(contentCatalog, ENGINE_VERSION)(
            "mixed-20v20",
            seedOverride = null,
            trace = headlessTrace,
            debug = false,
        )

        val serverTrace = traceFiles.sinks.single()
        assertTrue(ended, "the server battle did not end in time")
        assertEquals(headlessTrace.ticks, serverTrace.ticks)
        assertEquals(headlessTrace.hashes, serverTrace.hashes)
        assertEquals(headlessTrace.end?.result, serverTrace.end?.result)
    }

    private companion object {
        const val ENGINE_VERSION = "test"
        const val BATTLE_TIMEOUT_MINUTES = 5L
    }
}
