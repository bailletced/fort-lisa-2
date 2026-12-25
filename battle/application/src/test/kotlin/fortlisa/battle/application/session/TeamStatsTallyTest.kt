package fortlisa.battle.application.session

import fortlisa.battle.application.port.TeamStats
import fortlisa.battle.domain.api.BattleEvent
import fortlisa.battle.domain.api.BehaviorKind
import fortlisa.battle.domain.api.DamageType
import fortlisa.battle.domain.api.Damaged
import fortlisa.battle.domain.api.Died
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.Removed
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.api.UnitSpawned
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.api.UnitView
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Drives the internal tally directly with hand-built outputs: a shooter removed while its projectile is still in
 * flight, then landing, is hard to set up through Match, and it is the case the id → team table exists for.
 */
class TeamStatsTallyTest {
    private fun unit(id: Int, team: Team, hp: Double) = UnitView(
        id = id, team = team, type = "footman", x = 0.0, y = 65.0, z = 0.0, yaw = 0.0,
        state = if (hp > 0.0) UnitStateKind.IDLE else UnitStateKind.DEAD, hp = hp, maxHp = 100.0,
        targetId = null, animation = "idle", animationStartTick = 0, behavior = BehaviorKind.ENGAGE,
    )

    private fun output(tick: Int, units: List<UnitView>, events: List<BattleEvent>) =
        TickOutput(tick, MatchPhase.BATTLE, units, emptyList(), events, stateHash = 0L, debug = null)

    @Test
    fun `damage and kills count for the team of the source, even once the source is removed`() {
        val tally = TeamStatsTally()
        val red1 = unit(1, Team.RED, 100.0)
        val blue2 = unit(2, Team.BLUE, 100.0)
        val red3 = unit(3, Team.RED, 100.0)
        val blue4 = unit(4, Team.BLUE, 100.0)
        tally.record(output(0, listOf(red1, blue2, red3, blue4), (1..4).map(::UnitSpawned)))
        tally.record(output(1, listOf(red1, blue2, red3, blue4), listOf(Damaged(1, 2, 10.0, DamageType.HACK, 90.0))))
        // Unit 1 is gone; its projectile still lands, overkill included.
        val last = output(
            2,
            listOf(unit(2, Team.BLUE, 0.0), red3, blue4),
            listOf(
                Removed(1),
                Damaged(1, 2, 95.5, DamageType.PIERCE, -5.5),
                Died(2, killerId = 1),
                Damaged(4, 3, 2.5, DamageType.HACK, 97.5),
                Died(3, killerId = null),
            ),
        )
        tally.record(last)

        assertEquals(
            mapOf(
                Team.RED to TeamStats(survivors = 1, damageDealt = 105.5, kills = 1),
                Team.BLUE to TeamStats(survivors = 1, damageDealt = 2.5, kills = 0),
            ),
            tally.stats(last),
        )
    }

    @Test
    fun `a kill by a blue unit counts for blue`() {
        val tally = TeamStatsTally()
        val units = listOf(unit(1, Team.RED, 0.0), unit(2, Team.BLUE, 50.0))
        tally.record(output(0, units, listOf(UnitSpawned(1), UnitSpawned(2))))
        val last = output(1, units, listOf(Died(1, killerId = 2)))
        tally.record(last)

        assertEquals(TeamStats(survivors = 1, damageDealt = 0.0, kills = 1), tally.stats(last).getValue(Team.BLUE))
        assertEquals(TeamStats(survivors = 0, damageDealt = 0.0, kills = 0), tally.stats(last).getValue(Team.RED))
    }
}
