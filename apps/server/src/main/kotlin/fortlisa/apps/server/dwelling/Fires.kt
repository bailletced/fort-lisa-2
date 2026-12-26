package fortlisa.apps.server.dwelling

import fortlisa.battle.domain.api.BlazeView
import fortlisa.battle.domain.api.Gift
import fortlisa.battle.domain.api.SiegeView
import net.minestom.server.coordinate.Vec
import net.minestom.server.instance.Instance
import net.minestom.server.network.packet.server.play.ParticlePacket
import net.minestom.server.particle.Particle

/** The fires that run along the ground (engine.md §6.6): a wall of flames, in the colours of the last gift. */
internal class Fires(private val instance: Instance) {
    fun show(siegeView: SiegeView) {
        for (blaze in siegeView.blazes) {
            val gift = siegeView.heroes.firstOrNull { it.unitId == blaze.ownerId }?.gifts?.lastOrNull()
            draw(blaze, flameOf(gift))
        }
    }

    private fun draw(blaze: BlazeView, flame: Particle) {
        val columns = (blaze.width / STEP).toInt()
        for (column in 0..columns) {
            val aside = column * STEP - blaze.width / 2
            // Its front is a horn: the middle runs ahead, and is the highest.
            val middle = 1 - (2 * aside / blaze.width).let { it * it }
            val x = blaze.x - blaze.dirZ * aside + blaze.dirX * middle
            val z = blaze.z + blaze.dirX * aside + blaze.dirZ * middle
            val height = LOW + (HIGH - LOW) * middle
            val at = Vec(x, blaze.y + height / 2, z)
            burst(flame, at, Vec(THIN, height * SPREAD, THIN), FLAMES)
        }
        burst(Particle.LAVA, Vec(blaze.x, blaze.y + LOW, blaze.z), Vec(THIN), 1)
        burst(Particle.LARGE_SMOKE, Vec(blaze.x, blaze.y + HIGH, blaze.z), Vec(blaze.width * SPREAD, THIN, THIN), 2)
    }

    private fun flameOf(gift: Gift?): Particle = when (gift) {
        Gift.JUSTICE -> Particle.ELECTRIC_SPARK
        Gift.PATIENCE -> Particle.SOUL_FIRE_FLAME
        Gift.COURAGE, null -> Particle.FLAME
    }

    private fun burst(particle: Particle, at: Vec, spread: Vec, count: Int) =
        instance.sendGroupedPacket(ParticlePacket(particle, at, spread, SPEED, count))

    private companion object {
        const val FLAMES = 7
        const val SPEED = 0.02f

        /** Of what it covers: Minecraft scatters along a bell curve. */
        const val SPREAD = 0.25

        // Blocks.
        const val STEP = 0.4
        const val LOW = 0.6
        const val HIGH = 2.2
        const val THIN = 0.12
    }
}
