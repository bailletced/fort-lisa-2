package fortlisa.battle.domain.movement

import fortlisa.battle.domain.core.MovementIntent
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.core.standingY
import fortlisa.battle.domain.math.EngineMath
import fortlisa.battle.domain.nav.Footing
import fortlisa.battle.domain.nav.UnitPaths
import fortlisa.battle.domain.tuning.Tuning

/** engine.md §8, "Hauteur": moves units up and down their ladder, then gives every unit its y. */
internal object Climbing {
    /** At the speed that the ladder allows, without leaving it. */
    fun climb(world: World, unit: UnitState, paths: UnitPaths) {
        val towards = endOfTheClimb(unit) ?: return
        if (towards == unit.footing || !paths.isValid(unit.x, unit.z, Footing.LADDER)) return
        val stride = unit.def.speed / Tuning.TICKS_PER_SECOND / paths.grid.costAt(unit.x, unit.z)
        val height = if (towards == Footing.TOP) world.definition.arena.borderHeight.toDouble() else 0.0
        unit.elevation += EngineMath.clamp(height - unit.elevation, -stride, stride)
        unit.footing = if (unit.elevation == height) towards else Footing.LADDER
    }

    /**
     * Null if the unit stays at its height. It uses the ladder its route wants, not another one on the way: it could
     * not go on from there. A unit left on a ladder without a way up or down goes back to the ground.
     */
    private fun endOfTheClimb(unit: UnitState): Footing? {
        val intent = unit.intent
        val asked = intent.climb.takeIf { intent.mode == MovementIntent.Mode.APPROACH }
        return when {
            asked == null -> Footing.GROUND.takeIf { unit.footing == Footing.LADDER }
            isSameCell(unit.x, intent.targetX) && isSameCell(unit.z, intent.targetZ) -> asked
            else -> null
        }
    }

    private fun isSameCell(a: Double, b: Double): Boolean = EngineMath.floor(a) == EngineMath.floor(b)

    /** After every move of the tick. */
    fun settle(world: World) {
        for (i in 0 until world.units.size) {
            val unit = world.units[i]
            if (unit.alive) unit.y = unit.standingY(world.nav.pathsOf(unit.def).grid) + arc(unit)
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
