package fortlisa.apps.server.render

private const val MINECRAFT_YAW_OFFSET = 90.0

/** The Minecraft yaw, in degrees, of an engine [yaw] in radians (engine.md §1): mcYaw = toDegrees(yaw) − 90. */
internal fun mcYaw(yaw: Double): Float = (Math.toDegrees(yaw) - MINECRAFT_YAW_OFFSET).toFloat()
