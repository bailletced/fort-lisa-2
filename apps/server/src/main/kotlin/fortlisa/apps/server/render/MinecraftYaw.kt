package fortlisa.apps.server.render

import kotlin.math.IEEErem

private const val MINECRAFT_YAW_OFFSET = 90.0
private const val FULL_TURN = 360.0

/** The Minecraft yaw, in degrees, of an engine [yaw] in radians (engine.md §1): mcYaw = toDegrees(yaw) − 90. */
internal fun mcYaw(yaw: Double): Float = (Math.toDegrees(yaw) - MINECRAFT_YAW_OFFSET).toFloat()

/** The engine yaw, in (−π, π], of a Minecraft [yaw] in degrees: the inverse of [mcYaw]. */
internal fun engineYaw(yaw: Float): Double {
    val degrees = (yaw + MINECRAFT_YAW_OFFSET).IEEErem(FULL_TURN) // in [−180, 180]
    return if (degrees == -FULL_TURN / 2) Math.PI else Math.toRadians(degrees)
}
