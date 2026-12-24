package fortlisa.apps.server.render.wsee

import net.minestom.server.coordinate.Vec
import net.minestom.server.entity.MetadataDef
import org.junit.jupiter.api.Test
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.assertEquals

internal class BonePoseTest {
    private val rest = BonePose(Vec.ZERO, Vec.ONE, turnedBy(0.0))
    private val raised = BonePose(Vec(0.0, 2.0, 0.0), Vec(3.0), turnedBy(90.0))

    @Test
    fun `halfway between two poses, a bone has made half of the move, of the growth and of the turn`() {
        val halfway = rest.towards(raised, 0.5)

        assertEquals(Vec(0.0, 1.0, 0.0), halfway.translation)
        assertEquals(Vec(2.0), halfway.scale)
        assertRotation(turnedBy(45.0), halfway.rotation)
    }

    @Test
    fun `a bone turns the short way, whichever sign the quaternion of its target has`() {
        val opposite = BonePose(raised.translation, raised.scale, FloatArray(4) { -raised.rotation[it] })

        assertRotation(turnedBy(45.0), rest.towards(opposite, 0.5).rotation)
    }

    @Test
    fun `the scale is sent with the first pose and when it changes only`() {
        val scale = MetadataDef.Display.SCALE.index()
        val moved = BonePose(raised.translation, rest.scale, raised.rotation)

        assertEquals(
            listOf(true, false, true),
            listOf(rest.metadataAfter(null), moved.metadataAfter(rest), raised.metadataAfter(rest)).map { scale in it },
        )
    }

    /** The quaternion (x, y, z, w) of a turn around X. */
    private fun turnedBy(degrees: Double): FloatArray {
        val half = Math.toRadians(degrees) / 2
        return floatArrayOf(sin(half).toFloat(), 0f, 0f, cos(half).toFloat())
    }

    private fun assertRotation(expected: FloatArray, actual: FloatArray) {
        for (i in expected.indices) assertEquals(expected[i], actual[i], absoluteTolerance = 1e-6f)
    }
}
