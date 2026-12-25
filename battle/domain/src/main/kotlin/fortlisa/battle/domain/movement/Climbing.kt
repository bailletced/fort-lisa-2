package fortlisa.battle.domain.movement

import fortlisa.battle.domain.core.MovementIntent
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.core.settleOn
import fortlisa.battle.domain.math.EngineMath
import fortlisa.battle.domain.nav.Footing
import fortlisa.battle.domain.nav.NavGrid
import fortlisa.battle.domain.nav.UnitPaths
import fortlisa.battle.domain.tuning.Tuning

/** engine.md §8, "Hauteur": moves units up and down their ladder, then gives every unit its y. */
internal object Climbing {
    /** At the speed that the ladder allows, without leaving it. */
    fun climb(unit: UnitState, paths: UnitPaths) {
        val towards = endOfTheClimb(unit) ?: return
        if (towards == unit.footing || !unit.fitsOnItsLadder(paths)) return
        val stride = unit.def.speed / Tuning.TICKS_PER_SECOND / paths.grid.costAt(unit.x, unit.z)
        unit.elevation += EngineMath.clamp(towards.height - unit.elevation, -stride, stride)
        unit.footing = if (unit.elevation == towards.height) towards else paths.grid.footingAt(unit.x, unit.z)
        if (unit.footing.isLadder) unit.yaw = paths.grid.yawToTheWall(unit)
    }

    /** Up or down, it faces the first wall beside its ladder: -X, +X, -Z, then +Z. */
    private fun NavGrid.yawToTheWall(unit: UnitState): Double = when {
        footingAt(unit.x - 1.0, unit.z).isTop -> EngineMath.PI
        footingAt(unit.x + 1.0, unit.z).isTop -> 0.0
        footingAt(unit.x, unit.z - 1.0).isTop -> -EngineMath.PI / 2
        else -> EngineMath.PI / 2
    }

    /**
     * Null if the unit stays at its height. It uses the ladder its route wants, not another one on the way: it could
     * not go on from there. A unit left on a ladder without a way up or down goes back to the ground.
     */
    private fun endOfTheClimb(unit: UnitState): Footing? {
        val intent = unit.intent
        val asked = intent.climb.takeIf { intent.mode == MovementIntent.Mode.APPROACH }
        return when {
            asked == null -> Footing.GROUND.takeIf { unit.footing.isLadder }
            isSameCell(unit.x, intent.targetX) && isSameCell(unit.z, intent.targetZ) -> asked
            else -> null
        }
    }

    private fun UnitState.fitsOnItsLadder(paths: UnitPaths): Boolean {
        val offered = paths.grid.footingAt(x, z)
        return offered.isLadder && paths.isValid(x, z, offered)
    }

    private fun isSameCell(a: Double, b: Double): Boolean = EngineMath.floor(a) == EngineMath.floor(b)

    /** After every move of the tick. */
    fun settle(world: World) {
        for (i in 0 until world.units.size) {
            val unit = world.units[i]
            if (!unit.alive) continue
            val grid = world.nav.pathsOf(unit.def).grid
            unit.settleOn(grid)
            unit.y += arc(unit)
        }
    }

    /** 4·t·(1 − t) peaks at 1 for t = 1/2: the unit reaches `height` halfway through its knockback. */
    private fun arc(unit: UnitState): Double {
        val knockback = unit.knockback ?: return 0.0
        val t = knockback.elapsed.toDouble() / knockback.totalTicks
        return ARC_FACTOR * knockback.height * t * (1.0 - t)
    }

    private const val ARC_FACTOR = 4.0
}
