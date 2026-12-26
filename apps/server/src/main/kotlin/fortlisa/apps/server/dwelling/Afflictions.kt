package fortlisa.apps.server.dwelling

import fortlisa.battle.domain.api.Afflicted
import fortlisa.battle.domain.api.Affliction
import fortlisa.battle.domain.api.TickOutput
import net.kyori.adventure.text.format.NamedTextColor
import net.minestom.server.coordinate.Vec
import net.minestom.server.instance.Instance
import net.minestom.server.network.packet.server.play.ParticlePacket
import net.minestom.server.particle.Particle

/** What a gift leaves on an enemy (engine.md §12), as long as it lasts: gold over a marked one, frost on a slowed. */
internal class Afflictions(private val instance: Instance) {
    /** The tick each one ends, by unit and affliction. */
    private val ends = mutableMapOf<Pair<Int, Affliction>, Int>()

    fun show(output: TickOutput) {
        output.events.filterIsInstance<Afflicted>().forEach {
            ends[it.unitId to it.affliction] = output.tick + it.ticks
        }
        if (output.tick % PERIOD != 0) return
        val living = output.units.filter { it.hp > 0.0 }.associateBy { it.id }
        ends.entries.removeIf { (key, end) -> end <= output.tick || key.first !in living }
        for ((unitId, affliction) in ends.keys) {
            val unit = living.getValue(unitId)
            val packet = when (affliction) {
                Affliction.MARKED -> ParticlePacket(GOLD, Vec(unit.x, unit.y + OVER, unit.z), NARROW, 0f, COUNT)

                Affliction.SLOWED ->
                    ParticlePacket(Particle.SNOWFLAKE, Vec(unit.x, unit.y + CHEST, unit.z), WIDE, 0f, COUNT)
            }
            instance.sendGroupedPacket(packet)
        }
    }

    private companion object {
        /** Ticks: a cloud that never breaks, for few packets. */
        const val PERIOD = 4
        const val COUNT = 6
        const val GOLD_SCALE = 1.6f
        val GOLD: Particle = Particle.DUST.withProperties(NamedTextColor.GOLD, GOLD_SCALE)

        // Blocks.
        const val OVER = 2.1
        const val CHEST = 0.8
        val NARROW = Vec(0.12, 0.12, 0.12)
        val WIDE = Vec(0.4, 0.4, 0.4)
    }
}
