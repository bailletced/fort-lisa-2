package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.AttackStarted
import fortlisa.battle.domain.api.Damaged
import fortlisa.battle.domain.api.Died
import fortlisa.battle.domain.api.EndReason
import fortlisa.battle.domain.api.KnockedBack
import fortlisa.battle.domain.api.Match
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.MatchResult
import fortlisa.battle.domain.api.ProjectileLaunched
import fortlisa.battle.domain.api.Removed
import fortlisa.battle.domain.api.StateChanged
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.api.UnitStateKind
import org.junit.jupiter.api.Disabled
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Whole fights through Match, with units deployed in reach so that they need not move (engine.md §2, §5–7). */
class CombatScenarioTest {
    @Test
    fun `two footmen in reach trade blows and the lower id lands the killing blow first`() {
        // edge 1.25 − 0.8 = 0.45 ≤ 0.6, below stopDistance 0.54: neither needs to move
        val match = CombatWorlds.match(red("footman", 10.0, 10.0), blue("footman", 11.25, 10.0))
        val outputs = playOut(match)

        // tick 0 approach; engagements at 1, 21, … (cooldown 20); impacts 8 ticks later
        assertEquals(AttackStarted(1, 2, "sword_slash"), outputs[1].events[1])
        assertEquals(listOf(9, 29), damageTicks(outputs, sourceId = 1).take(2))
        // 120 / 12.8 → the 10th blow kills: impact of the engagement at 1 + 9 × 20 = 181; blue's 10th never lands
        assertEquals(189, damageTicks(outputs, sourceId = 1).last())
        assertEquals(9, damageTicks(outputs, sourceId = 2).size)
        assertEquals(MatchResult(Team.RED, 189, EndReason.ELIMINATION), match.result)
        assertTrue(Died(2, 1) in outputs.last().events)
        assertEquals(UnitStateKind.DEAD, outputs.last().units[1].state)
    }

    @Test
    fun `two archers in range shoot each other dead, the last arrow landing after its shooter fell`() {
        // edge 6 − 0.7 = 5.3, below preferredRange 9: neither needs to move; flight ceil(5.3) = 6 ticks
        val match = CombatWorlds.match(red("archer", 10.0, 10.0), blue("archer", 16.0, 10.0))
        val outputs = playOut(match)

        assertEquals(
            listOf(ProjectileLaunched(1, 1, 2), ProjectileLaunched(2, 2, 1)),
            outputs[13].events.filterIsInstance<ProjectileLaunched>(),
        )
        // launched in phase 4 of tick 13, the arrow flies in phase 5 of the same tick: it lands at 13 + 6 − 1
        assertEquals(18, damageTicks(outputs, sourceId = 1).first())
        // 70 / 12.6 → the 6th arrow kills; engagements every 30 ticks, the 6th at 1 + 5 × 30 = 151:
        // engagement 151 + windupTicks 12 + flight 6 − 1 = 168
        assertEquals(MatchResult(null, 168, EndReason.ELIMINATION), match.result)
        assertEquals(listOf(Died(1, 2), Died(2, 1)), outputs.last().events.filterIsInstance<Died>())
    }

    @Test
    fun `a dead unit stays on the field for deathTicks, then is removed`() {
        // footmen 1 and 3 duel in reach; 2 and 4 are far apart, so the match goes on after 3 falls
        val match = CombatWorlds.match(
            red("footman", 10.0, 10.0),
            red("footman", 5.0, 35.0),
            blue("footman", 11.25, 10.0),
            blue("footman", 60.0, 35.0),
        )
        val outputs = playOut(match, maxTicks = 300)

        val died = outputs.first { o -> Died(3, 1) in o.events }.tick
        assertTrue(outputs[died + 29].units.any { it.id == 3 && it.state == UnitStateKind.DEAD })
        assertEquals(listOf(Removed(3)), outputs[died + 30].events.filterIsInstance<Removed>())
        assertTrue(outputs[died + 30].units.none { it.id == 3 })
    }

    @Test
    @Disabled("needs stream B: MovementSystem advances knockback.elapsed, which ends KNOCKED_BACK")
    fun `a footman knocked back by a troll comes back to the fight once the knockback is over`() {
        val outputs = playOut(CombatWorlds.match(red("troll", 10.0, 10.0), blue("footman", 12.0, 10.0)), maxTicks = 200)

        val knocked = outputs.first { o -> o.events.any { it is KnockedBack } }.tick
        // knocked in phase 4 of tick t, the motion advances in phase 6 from tick t: elapsed = 8 at t + 7
        assertTrue(
            StateChanged(2, UnitStateKind.KNOCKED_BACK, UnitStateKind.APPROACH) in outputs[knocked + 8].events,
            "expected the end of the knockback at tick ${knocked + 8}",
        )
    }

    private fun playOut(match: Match, maxTicks: Int = 6000): List<TickOutput> {
        val outputs = ArrayList<TickOutput>()
        while (match.phase != MatchPhase.ENDED && outputs.size < maxTicks) outputs += match.step()
        return outputs
    }

    private fun damageTicks(outputs: List<TickOutput>, sourceId: Int): List<Int> =
        outputs.flatMap { o -> o.events.filter { it is Damaged && it.sourceId == sourceId }.map { o.tick } }
}
