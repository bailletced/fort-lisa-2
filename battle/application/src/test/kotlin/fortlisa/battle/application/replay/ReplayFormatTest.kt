package fortlisa.battle.application.replay

import fortlisa.battle.application.replay.ReplayFormat.Problem
import fortlisa.battle.domain.api.StartBattle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ReplayFormatTest {
    private fun start(tick: Int, playerId: Int = 0) = RecordedCommand(tick, StartBattle(playerId))

    @Test
    fun `sorted StartBattle commands whose first comes in time are playable, a repeated one included`() {
        assertNull(ReplayFormat.problemOf(listOf(start(0))))
        assertNull(
            ReplayFormat.problemOf(listOf(start(ReplayFormat.LAST_START_TICK), start(ReplayFormat.LAST_START_TICK))),
        )
        assertNull(ReplayFormat.problemOf(listOf(start(3), start(3, playerId = 1), start(9))))
    }

    @Test
    fun `commands out of tick order are refused`() {
        assertEquals(Problem("commands", "not sorted by tick"), ReplayFormat.problemOf(listOf(start(5), start(2))))
    }

    @Test
    fun `a battle that would never start, or start too late, is refused`() {
        assertEquals(
            Problem("commands", "no StartBattle: the battle would never start"),
            ReplayFormat.problemOf(emptyList()),
        )
        assertEquals(
            Problem("commands", "StartBattle at tick 72001, outside 0..72000"),
            ReplayFormat.problemOf(listOf(start(ReplayFormat.LAST_START_TICK + 1))),
        )
        assertEquals("commands", ReplayFormat.problemOf(listOf(start(-1)))?.key)
    }
}
