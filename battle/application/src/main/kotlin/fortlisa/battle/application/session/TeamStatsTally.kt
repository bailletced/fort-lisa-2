package fortlisa.battle.application.session

import fortlisa.battle.application.port.TeamStats
import fortlisa.battle.domain.api.Damaged
import fortlisa.battle.domain.api.Died
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.api.UnitSpawned

/**
 * Accumulates the TeamStats of contracts.md C5 from the events of every tick. The id → team table is filled
 * when a unit spawns and never emptied, so the damage of a projectile whose shooter was removed still counts.
 */
internal class TeamStatsTally {
    private val teamOf = LinkedHashMap<Int, Team>()
    private val damageDealt = DoubleArray(Team.entries.size)
    private val kills = IntArray(Team.entries.size)

    fun record(output: TickOutput) {
        for (event in output.events) {
            when (event) {
                is UnitSpawned -> output.units.firstOrNull { it.id == event.unitId }?.let { teamOf[it.id] = it.team }
                is Damaged -> teamOf[event.sourceId]?.let { damageDealt[it.ordinal] += event.amount }
                is Died -> event.killerId?.let(teamOf::get)?.let { kills[it.ordinal] += 1 }
                else -> Unit
            }
        }
    }

    /** Survivors are the living units of [last], the output of the final tick. */
    fun stats(last: TickOutput): Map<Team, TeamStats> {
        val survivors = IntArray(Team.entries.size)
        for (unit in last.units) if (unit.hp > 0.0) survivors[unit.team.ordinal] += 1
        return Team.entries.associateWith { team ->
            TeamStats(survivors[team.ordinal], damageDealt[team.ordinal], kills[team.ordinal])
        }
    }
}
