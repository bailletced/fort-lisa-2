package fortlisa.battle.application.usecase

import fortlisa.battle.application.replay.Expected
import fortlisa.battle.domain.api.EndReason
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.TickOutput
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * When the verdict is decided, tick by tick: undecided, at the first difference, at ENDED. The verdict rules are
 * VerifyReplayTest's subject, through VerifyReplay, which uses this accumulator. Hand-built outputs, no match.
 */
class VerdictAccumulatorTest {
    private val expected = Expected(
        endTick = 250,
        winner = null,
        reason = EndReason.TIMEOUT,
        finalHash = 0x25,
        hashes = mapOf(100 to 0x10L, 200 to 0x20L),
    )

    @Test
    fun `the verdict is undecided while every expected hash matches and the battle goes on`() {
        val accumulator = VerdictAccumulator(expected)

        assertEquals(
            listOf(null, null, null),
            listOf(tick(99, 0x9), tick(100, 0x10), tick(200, 0x20)).map(accumulator::observe),
        )
    }

    @Test
    fun `a differing hash decides the verdict at once, before the end`() {
        val accumulator = VerdictAccumulator(expected)
        accumulator.observe(tick(100, 0x10))

        assertEquals(
            Verdict.Diverged(tick = 200, expected = 0x20, actual = 0xbad),
            accumulator.observe(tick(200, 0xbad)),
        )
    }

    @Test
    fun `the end decides the verdict, here on an expected tick`() {
        // The battle ends at tick 200, which also has an expected hash: it was reached, not missed.
        val accumulator = VerdictAccumulator(expected.copy(endTick = 200, finalHash = 0x20))
        accumulator.observe(tick(100, 0x10))

        assertEquals(Verdict.Ok, accumulator.observe(tick(200, 0x20, ended = true)))
    }

    private fun tick(tick: Int, hash: Long, ended: Boolean = false) = TickOutput(
        tick = tick,
        phase = if (ended) MatchPhase.ENDED else MatchPhase.BATTLE,
        units = emptyList(),
        projectiles = emptyList(),
        events = emptyList(),
        stateHash = hash,
        debug = null,
    )
}
