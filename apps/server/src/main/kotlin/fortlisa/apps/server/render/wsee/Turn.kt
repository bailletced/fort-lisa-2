package fortlisa.apps.server.render.wsee

import net.minestom.server.coordinate.Vec
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** A rotation, as the images of the three axes. */
internal class Turn private constructor(private val x: Vec, private val y: Vec, private val z: Vec) {
    fun apply(point: Vec): Vec = x.mul(point.x()).add(y.mul(point.y())).add(z.mul(point.z()))

    fun applyInverse(point: Vec): Vec = Vec(x.dot(point), y.dot(point), z.dot(point))

    /** [first], then this one. */
    fun after(first: Turn) = Turn(apply(first.x), apply(first.y), apply(first.z))

    /** In degrees, for the client: it turns the cube of an item model around x, then y, then z. */
    fun toEuler(): Vec {
        val aroundY = Math.toDegrees(asin((-x.z()).coerceIn(-1.0, 1.0)))
        // After a quarter turn around y, x and z turn around one axis: the angle around x says it all.
        if (abs(x.z()) > QUARTER_TURN) return Vec(Math.toDegrees(atan2(-z.y(), y.y())), aroundY, 0.0)
        return Vec(Math.toDegrees(atan2(y.z(), z.z())), aroundY, Math.toDegrees(atan2(x.y(), x.x())))
    }

    companion object {
        /** The sine from which a turn counts as a quarter: the angles x and z are rounding noise there. */
        private const val QUARTER_TURN = 1 - 1e-6

        /** The reverse of [toEuler]. */
        fun ofEuler(xDegrees: Double, yDegrees: Double, zDegrees: Double): Turn {
            val (cosX, sinX) = cosSin(xDegrees)
            val (cosY, sinY) = cosSin(yDegrees)
            val (cosZ, sinZ) = cosSin(zDegrees)
            val aroundX = Turn(Vec(1.0, 0.0, 0.0), Vec(0.0, cosX, sinX), Vec(0.0, -sinX, cosX))
            val aroundY = Turn(Vec(cosY, 0.0, -sinY), Vec(0.0, 1.0, 0.0), Vec(sinY, 0.0, cosY))
            val aroundZ = Turn(Vec(cosZ, sinZ, 0.0), Vec(-sinZ, cosZ, 0.0), Vec(0.0, 0.0, 1.0))
            return aroundZ.after(aroundY).after(aroundX)
        }

        /** [quaternion]: x, y, z, w, of length 1. */
        fun ofQuaternion(quaternion: FloatArray): Turn {
            val (x, y, z, w) = quaternion.map { it.toDouble() }
            return Turn(
                Vec(1 - 2 * (y * y + z * z), 2 * (x * y + z * w), 2 * (x * z - y * w)),
                Vec(2 * (x * y - z * w), 1 - 2 * (x * x + z * z), 2 * (y * z + x * w)),
                Vec(2 * (x * z + y * w), 2 * (y * z - x * w), 1 - 2 * (x * x + y * y)),
            )
        }

        private fun cosSin(degrees: Double): Pair<Double, Double> = Math.toRadians(degrees).let { cos(it) to sin(it) }
    }
}
