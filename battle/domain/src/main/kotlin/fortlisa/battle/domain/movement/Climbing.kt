package fortlisa.battle.domain.movement

import fortlisa.battle.domain.core.MovementIntent
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.core.standingY
import fortlisa.battle.domain.math.EngineMath
import fortlisa.battle.domain.nav.Footing
import fortlisa.battle.domain.nav.UnitPaths

/** engine.md §8, "Hauteur": moves units up and down their ladder, then gives every unit its y. */
internal object Climbing {
    /** By at most [stride]. A unit that no longer follows a way up or down goes back to the ground. */
    fun climb(world: World, unit: UnitState, paths: UnitPaths, stride: Double) {
        val asked = unit.intent.climb.takeIf { unit.intent.mode == MovementIntent.Mode.APPROACH }
        val towards = asked ?: Footing.GROUND
        val isAsked = asked != null || unit.footing == Footing.LADDER
        if (!isAsked || towards == unit.footing || !paths.isValid(unit.x, unit.z, Footing.LADDER)) return
        val wallHeight = world.definition.arena.borderHeight.toDouble()
        val height = if (towards == Footing.TOP) wallHeight else 0.0
        unit.elevation += EngineMath.clamp(height - unit.elevation, -stride, stride)
        unit.footing = if (unit.elevation == height) towards else Footing.LADDER
    }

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
