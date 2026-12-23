package fortlisa.battle.domain.api

import fortlisa.battle.domain.fixtures.TestDefinitions
import kotlin.test.Test
import kotlin.test.assertEquals

class DeterminismTest {
    @Test
    fun `two runs of the same mixed match give identical hashes every tick`() {
        assertEquals(hashes(), hashes())
    }

    /** 10 ticks in DEPLOY, StartBattle, then 200 ticks (docs/test-strategy.md). */
    private fun hashes(): List<Long> {
        val match = Match(TestDefinitions.mixed(), seed = 42)
        val hashes = ArrayList<Long>()
        repeat(10) { hashes += match.step().stateHash }
        match.submit(StartBattle(0))
        repeat(200) { if (match.phase != MatchPhase.ENDED) hashes += match.step().stateHash }
        return hashes
    }
}
