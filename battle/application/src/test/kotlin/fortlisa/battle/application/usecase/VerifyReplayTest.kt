package fortlisa.battle.application.usecase

import fortlisa.battle.application.fixtures.InMemoryContentCatalog
import fortlisa.battle.application.fixtures.RecordingTraceSink
import fortlisa.battle.application.reader.Fingerprints
import fortlisa.battle.application.reader.ResolvedScenario
import fortlisa.battle.application.replay.Expected
import fortlisa.battle.application.replay.Replay
import fortlisa.battle.domain.fixtures.TestDefinitions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull

class VerifyReplayTest {
    private val fingerprints = Fingerprints("a".repeat(64), "b".repeat(64), "c".repeat(64))

    // maxTicks 250 with StartBattle at tick 0: the match ends at tick 249 at the latest (engine.md §9).
    private val catalog = InMemoryContentCatalog(ResolvedScenario(TestDefinitions.duel(maxTicks = 250), fingerprints))
    private val sink = RecordingTraceSink(keepOutputs = false)
    private val golden: Replay =
        RunBattle(catalog, "0.1.0")("duel", seedOverride = null, trace = sink, debug = false).replay
    private val hashOf: Map<Int, Long> = sink.ticks.zip(sink.hashes).toMap()
    private val expected: Expected = assertNotNull(golden.expected)
    private val end: Int = expected.endTick.also {
        check(it >= 200) { "the duel ended at tick $it: these tests need the hashes of ticks 100 and 200" }
    }
    private val verify = VerifyReplay(catalog, "0.1.0")

    private fun withExpected(change: (Expected) -> Expected) = golden.copy(expected = change(expected))

    @Test
    fun `an untouched replay is ok`() {
        assertEquals(Verdict.Ok, verify(golden))
    }

    @Test
    fun `a replay without expected outcome cannot be verified`() {
        assertFailsWith<IllegalArgumentException> { verify(golden.copy(expected = null)) }
    }

    @Test
    fun `the first differing fingerprint is reported, in the order arena, scenario, content`() {
        val other = "f".repeat(64)

        assertEquals(
            Verdict.FingerprintMismatch("arena"),
            verify(golden.copy(fingerprints = Fingerprints(other, other, other))),
        )
        assertEquals(
            Verdict.FingerprintMismatch("scenario"),
            verify(golden.copy(fingerprints = fingerprints.copy(scenarioSha256 = other, contentSha256 = other))),
        )
        assertEquals(
            Verdict.FingerprintMismatch("content"),
            verify(golden.copy(fingerprints = fingerprints.copy(contentSha256 = other))),
        )
    }

    @Test
    fun `the earliest differing hash is reported, whatever the order of the map`() {
        val tampered = withExpected { it.copy(hashes = linkedMapOf(0 to hashOf.getValue(0), 200 to 1L, 100 to 2L)) }

        assertEquals(Verdict.Diverged(tick = 100, expected = 2L, actual = hashOf.getValue(100)), verify(tampered))
    }

    @Test
    fun `an expected hash of a tick the match never reaches diverges with actual 0`() {
        val never = end + 100 - end % 100
        val tampered = withExpected { it.copy(hashes = it.hashes + (never to 3L)) }

        assertEquals(Verdict.Diverged(tick = never, expected = 3L, actual = 0L), verify(tampered))
    }

    @Test
    fun `a different final hash diverges at the end tick`() {
        val tampered = withExpected { it.copy(finalHash = 4L) }

        assertEquals(Verdict.Diverged(tick = end, expected = 4L, actual = hashOf.getValue(end)), verify(tampered))
    }

    @Test
    fun `an earlier expected end diverges with the hash obtained at that tick`() {
        val tampered = withExpected { it.copy(endTick = end - 1) }

        assertEquals(
            Verdict.Diverged(tick = end - 1, expected = expected.finalHash, actual = hashOf.getValue(end - 1)),
            verify(tampered),
        )
    }

    @Test
    fun `a later expected end, never reached, diverges with actual 0`() {
        val tampered = withExpected { it.copy(endTick = end + 11) }

        assertEquals(Verdict.Diverged(tick = end + 11, expected = expected.finalHash, actual = 0L), verify(tampered))
    }

    @Test
    fun `an expected end with the right final hash but another end tick still diverges`() {
        // The hash of the tick before the end recorded as the final one: only the end tick tells them apart.
        val before = end - 1
        val tampered = withExpected { it.copy(endTick = before, finalHash = hashOf.getValue(before)) }

        assertEquals(
            Verdict.Diverged(tick = before, expected = hashOf.getValue(before), actual = hashOf.getValue(before)),
            verify(tampered),
        )
    }

    @Test
    fun `another engine version is a warning wrapped around the verdict`() {
        val older = golden.copy(engineVersion = "0.0.9")

        assertEquals(Verdict.EngineVersionDiffers("0.0.9", "0.1.0", Verdict.Ok), verify(older))
        assertEquals(
            Verdict.EngineVersionDiffers("0.0.9", "0.1.0", Verdict.FingerprintMismatch("content")),
            verify(older.copy(fingerprints = fingerprints.copy(contentSha256 = "0".repeat(64)))),
        )
    }
}
