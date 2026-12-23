package fortlisa.battle.domain.spatial

import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.def.ArmyEntry

data class Position(val x: Double, val z: Double)

/** Deployment of one army entry (engine.md §4, "Formation"): rank 0 faces the enemy. */
object Formation {
    fun positions(entry: ArmyEntry, team: Team): List<Position> {
        val n = entry.count
        val r = entry.rows
        val s = entry.spacing
        val cols = (n + r - 1) / r // ceil(n / r)
        val facing = if (team == Team.RED) 1.0 else -1.0
        return List(n) { k ->
            val row = k / cols
            val col = k % cols
            Position(
                x = entry.atX + facing * ((r - 1) / 2.0 - row) * s,
                z = entry.atZ + (col - (cols - 1) / 2.0) * s,
            )
        }
    }
}
