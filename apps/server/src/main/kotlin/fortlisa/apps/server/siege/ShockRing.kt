package fortlisa.apps.server.siege

import net.minestom.server.coordinate.Point
import net.minestom.server.coordinate.Vec
import net.minestom.server.instance.Instance
import net.minestom.server.network.packet.server.play.ParticlePacket
import net.minestom.server.particle.Particle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The shockwave of a hero as they see it themselves: a ring that runs away from them, just under their eyes. */
internal class ShockRing(private val center: Point) {
    private var ticks = 0

    /** One tick further; false once it is spent. */
    fun grow(instance: Instance): Boolean {
        ticks++
        val radius = FIRST_RADIUS + ticks * SPEED
        val count = (radius * PUFFS_PER_BLOCK).toInt()
        for (i in 0 until count) {
            val angle = 2 * PI * i / count
            val at = Vec(center.x() + cos(angle) * radius, center.y() + HEIGHT, center.z() + sin(angle) * radius)
            instance.sendGroupedPacket(ParticlePacket(Particle.SMALL_GUST, at, Vec.ZERO, 0f, 1))
        }
        return ticks < DURATION
    }

    private companion object {
        /** Ticks to run to the reach of the skill, 5 blocks. */
        const val DURATION = 4

        // Blocks.
        const val FIRST_RADIUS = 1.0
        const val SPEED = 1.0
        const val HEIGHT = 1.2
        const val PUFFS_PER_BLOCK = 4
    }
}
