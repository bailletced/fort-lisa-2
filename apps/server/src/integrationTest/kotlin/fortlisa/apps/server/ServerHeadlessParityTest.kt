package fortlisa.apps.server

import fortlisa.battle.application.fixtures.RecordingTraceSink
import fortlisa.battle.application.usecase.RunBattle
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

/**
 * docs/test-strategy.md, ServerHeadlessParityTest: the server runs the same battle as the headless use case (CLAUDE.md
 * rule 1: nothing Minestom computes flows back into the engine), hash for hash.
 */
@EnvTest
internal class ServerHeadlessParityTest {
    @Test
    fun `mixed-20v20 has the same hash on every tick in the server and in RunBattle`(env: Env) {
        val traceFiles = RecordingTraceFiles(keepOutputs = false)
        val harness = ServerHarness(env, traceFiles)

        // All typed before the first scheduled tick, as RunBattle submits StartBattle(0) before its first step.
        harness.type("scenario load mixed-20v20", "trace record on", "battle start")
        harness.tickUntil { traceFiles.sinks.singleOrNull()?.closed == true }
        val headlessTrace = RecordingTraceSink(keepOutputs = false)
        RunBattle(harness.contentCatalog, ServerHarness.ENGINE_VERSION)(
            "mixed-20v20",
            seedOverride = null,
            trace = headlessTrace,
            debug = false,
        )

        val serverTrace = traceFiles.sinks.single()
        assertEquals(headlessTrace.ticks, serverTrace.ticks)
        assertEquals(headlessTrace.hashes, serverTrace.hashes)
        assertEquals(headlessTrace.end?.result, serverTrace.end?.result)
    }
}
