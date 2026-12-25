package fortlisa.apps.server.render

import org.junit.jupiter.api.Test
import kotlin.math.PI
import kotlin.test.assertEquals

/** engine.md §1: 0 looks towards +X, in (−π, π]; mcYaw = toDegrees(yaw) − 90. */
internal class MinecraftYawTest {
    @Test
    fun `the yaw of a player becomes that of the engine, whatever the turns they made`() {
        val yaws = mapOf(-90f to 0.0, 0f to PI / 2, 90f to PI, -270f to PI, -180f to -PI / 2, 630f to 0.0)
        for ((minecraft, engine) in yaws) assertEquals(engine, engineYaw(minecraft), 1e-9, "$minecraft°")
    }
}
