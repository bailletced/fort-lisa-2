package fortlisa.apps.server.render

import fortlisa.battle.domain.api.ProjectileView
import fortlisa.battle.domain.api.UnitView
import fortlisa.battle.domain.tuning.Tuning
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Where a projectile points, in Minecraft angles (degrees): [yaw] as engine.md §1 converts it, [pitch] > 0 downwards.
 * A guided projectile flies straight at the point of its target the engine aims at (engine.md §6.2), so that
 * direction is its velocity.
 */
internal data class ProjectileHeading(val yaw: Float, val pitch: Float) {
    companion object {
        /** Towards the chest of [target] (`HIT_HEIGHT` above its feet); null without a target or on that point. */
        fun of(projectile: ProjectileView, target: UnitView?): ProjectileHeading? = target?.let {
            val dx = target.x - projectile.x
            val dy = target.y + Tuning.HIT_HEIGHT - projectile.y
            val dz = target.z - projectile.z
            val horizontal = hypot(dx, dz)
            if (horizontal == 0.0 && dy == 0.0) return null
            val yaw = Math.toDegrees(atan2(dz, dx)) - MINECRAFT_YAW_OFFSET // engine.md §1: mcYaw = toDegrees(yaw) − 90
            val pitch = -Math.toDegrees(atan2(dy, horizontal))
            ProjectileHeading(yaw.toFloat(), pitch.toFloat())
        }

        private const val MINECRAFT_YAW_OFFSET = 90.0
    }
}
