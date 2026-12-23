package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.BattleEvent
import fortlisa.battle.domain.api.EndReason
import fortlisa.battle.domain.api.Match
import fortlisa.battle.domain.api.MatchEnded
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.MatchResult
import fortlisa.battle.domain.api.StartBattle
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.core.WorldFactory
import fortlisa.battle.domain.fixtures.TestDefinitions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EndSystemTest {
    @Test
    fun `a duel with maxTicks 5 times out at battleStartTick plus 4 without a winner`() {
        val match = Match(TestDefinitions.duel(maxTicks = 5), seed = 1)
        repeat(3) { match.step() } // ticks 0..2 in DEPLOY do not count
        match.submit(StartBattle(0))
        var last = match.step() // tick 3: battle starts
        while (match.phase != MatchPhase.ENDED) last = match.step()

        assertEquals(MatchResult(winner = null, endTick = 3 + 4, reason = EndReason.TIMEOUT), match.result)
        assertEquals(MatchEnded(null, EndReason.TIMEOUT), last.events.last())
    }

    @Test
    fun `a team without a living unit loses by elimination`() {
        val world = battleWorld()
        world.units.filter { it.team == Team.BLUE }.forEach { it.hp = 0.0 }

        EndSystem().run(world)

        assertEquals(MatchPhase.ENDED, world.phase)
        assertEquals(MatchResult(Team.RED, world.tick, EndReason.ELIMINATION), world.result)
        assertEquals<List<BattleEvent>>(listOf(MatchEnded(Team.RED, EndReason.ELIMINATION)), world.events)
    }

    @Test
    fun `blue wins when red has no living unit`() {
        val world = battleWorld()
        world.units.filter { it.team == Team.RED }.forEach { it.hp = -3.0 }

        EndSystem().run(world)

        assertEquals(Team.BLUE, world.result?.winner)
    }

    @Test
    fun `two empty teams end in a draw by elimination, even on the timeout tick`() {
        val world = battleWorld(maxTicks = 1)
        world.units.forEach { it.hp = 0.0 }

        EndSystem().run(world)

        assertEquals(MatchResult(null, world.tick, EndReason.ELIMINATION), world.result)
    }

    @Test
    fun `nothing happens while both teams live and time remains`() {
        val world = battleWorld(maxTicks = 3)

        EndSystem().run(world)

        assertEquals(MatchPhase.BATTLE, world.phase)
        assertNull(world.result)
        assertTrue(world.events.isEmpty())
    }

    private fun battleWorld(maxTicks: Int = 100): World = WorldFactory.create(
        TestDefinitions.duel(maxTicks),
        seed = 1,
        debug = false,
    ).apply {
        tick = 10
        battleStartTick = 10
        phase = MatchPhase.BATTLE
    }
}
