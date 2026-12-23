package fortlisa.battle.application.usecase

import fortlisa.battle.application.replay.Expected
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.TickOutput

/**
 * The verdict of VerifyReplay after the fingerprints, built tick by tick (contracts.md C5). [observe] returns it as
 * soon as it is decided, null before; it is not called afterwards. Deciding at the first differing hash gives the
 * verdict VerifyReplay would give at the end: earlier expected ticks were all reached and equal, later ones come after.
 */
class VerdictAccumulator(private val expected: Expected) {
    private val expectedTicks = expected.hashes.keys.sorted()
    private var endTickHash: Long? = null

    fun observe(output: TickOutput): Verdict? {
        if (output.tick == expected.endTick) endTickHash = output.stateHash
        val expectedHash = expected.hashes[output.tick]
        return when {
            expectedHash != null && expectedHash != output.stateHash ->
                Verdict.Diverged(output.tick, expectedHash, output.stateHash)

            output.phase == MatchPhase.ENDED -> endVerdict(output)

            else -> null
        }
    }

    /**
     * Every expected tick up to the end matched, or [observe] would have decided at the first difference: the first
     * expected tick after the end was never reached (actual 0); otherwise the end tick and final hash decide.
     */
    private fun endVerdict(end: TickOutput): Verdict {
        val firstUnreached = expectedTicks.firstOrNull { it > end.tick }
        return when {
            firstUnreached != null -> Verdict.Diverged(firstUnreached, expected.hashes.getValue(firstUnreached), 0L)

            end.tick != expected.endTick || end.stateHash != expected.finalHash ->
                Verdict.Diverged(expected.endTick, expected.finalHash, endTickHash ?: 0L)

            else -> Verdict.Ok
        }
    }
}
