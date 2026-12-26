package fortlisa.apps.server.dwelling

import fortlisa.battle.domain.api.Afflicted
import fortlisa.battle.domain.api.Affliction
import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.api.UnitView
import net.kyori.adventure.text.format.NamedTextColor
import net.minestom.server.coordinate.Pos
import net.minestom.server.coordinate.Vec
import net.minestom.server.entity.Entity
import net.minestom.server.entity.EntityType
import net.minestom.server.entity.metadata.display.BlockDisplayMeta
import net.minestom.server.instance.Instance
import net.minestom.server.instance.block.Block
import net.minestom.server.network.packet.server.play.ParticlePacket
import net.minestom.server.particle.Particle

/**
 * What a gift leaves on an enemy (engine.md §12), as long as it lasts: gold over a marked one, snow on a slowed, a
 * block of ice around a frozen; and the lightning that leaps to a shocked one, once.
 */
internal class Afflictions(private val instance: Instance) {
    /** The tick each one ends, by unit and affliction. */
    private val endTickByAffliction = mutableMapOf<Pair<Int, Affliction>, Int>()
    private val iceByUnitId = mutableMapOf<Int, Entity>()

    fun show(output: TickOutput) {
        val (shocked, lasting) = output.events.filterIsInstance<Afflicted>()
            .partition { it.affliction == Affliction.SHOCKED }
        // One bolt per enemy: a blow among many would draw one from each to each.
        shocked.distinctBy { it.unitId }.forEach { leap(output, it) }
        for (afflicted in lasting) {
            endTickByAffliction[afflicted.unitId to afflicted.affliction] = output.tick + afflicted.ticks
        }
        if (endTickByAffliction.isEmpty() && iceByUnitId.isEmpty()) return
        val living = output.units.filter { it.hp > 0.0 }.associateBy { it.id }
        endTickByAffliction.entries.removeIf { (key, end) -> end <= output.tick || key.first !in living }
        updateIce(living)
        if (output.tick % PERIOD != 0) return
        for ((unitId, affliction) in endTickByAffliction.keys) {
            val unit = living.getValue(unitId)
            when (affliction) {
                Affliction.MARKED -> burst(GOLD, Vec(unit.x, unit.y + OVER, unit.z), NARROW)

                Affliction.SLOWED, Affliction.FROZEN ->
                    burst(Particle.SNOWFLAKE, Vec(unit.x, unit.y + CHEST, unit.z), WIDE)

                Affliction.SHOCKED -> Unit // over at once
            }
        }
    }

    fun remove() {
        iceByUnitId.values.forEach(Entity::remove)
        iceByUnitId.clear()
    }

    /** From the enemy struck to the one beside it; either may have died of it. */
    private fun leap(output: TickOutput, shocked: Afflicted) {
        val from = output.units.firstOrNull { it.id == shocked.sourceId } ?: return
        val to = output.units.firstOrNull { it.id == shocked.unitId } ?: return
        for (step in 0..BOLT_STEPS) {
            val along = step.toDouble() / BOLT_STEPS
            // A zigzag, straight at both ends.
            val aside = if (step % 2 == 0) 0.0 else BOLT_SWAY
            val at = Vec(
                from.x + (to.x - from.x) * along,
                from.y + (to.y - from.y) * along + CHEST + aside,
                from.z + (to.z - from.z) * along,
            )
            instance.sendGroupedPacket(ParticlePacket(Particle.ELECTRIC_SPARK, at, BOLT_SPREAD, 0f, BOLT_SPARKS))
        }
        burst(Particle.FIREWORK, Vec(to.x, to.y + CHEST, to.z), NARROW)
    }

    private fun updateIce(living: Map<Int, UnitView>) {
        val frozenIds = endTickByAffliction.keys.filter { it.second == Affliction.FROZEN }.map { it.first }
        (iceByUnitId.keys - frozenIds.toSet()).forEach { iceByUnitId.remove(it)?.remove() }
        for (unitId in frozenIds) {
            val at = living.getValue(unitId).let { Pos(it.x, it.y, it.z) }
            val ice = iceByUnitId[unitId]
            if (ice == null) iceByUnitId[unitId] = iceAt(at) else ice.teleport(at)
        }
    }

    private fun iceAt(at: Pos): Entity {
        val ice = Entity(EntityType.BLOCK_DISPLAY)
        ice.editEntityMeta(BlockDisplayMeta::class.java) { meta ->
            meta.setBlockState(Block.ICE)
            meta.scale = ICE_SIZE
            meta.translation = Vec(-ICE_SIZE.x() / 2, 0.0, -ICE_SIZE.z() / 2)
        }
        ice.setNoGravity(true)
        ice.setHasPhysics(false)
        ice.setInstance(instance, at)
        return ice
    }

    private fun burst(particle: Particle, at: Vec, spread: Vec) =
        instance.sendGroupedPacket(ParticlePacket(particle, at, spread, 0f, COUNT))

    private companion object {
        /** Ticks: a cloud that never breaks, for few packets. */
        const val PERIOD = 4
        const val COUNT = 6
        const val GOLD_SCALE = 1.6f
        val GOLD: Particle = Particle.DUST.withProperties(NamedTextColor.GOLD, GOLD_SCALE)
        const val BOLT_STEPS = 8
        const val BOLT_SPARKS = 3

        // Blocks.
        const val OVER = 2.1
        const val CHEST = 0.8
        const val BOLT_SWAY = 0.35
        val BOLT_SPREAD = Vec(0.04, 0.04, 0.04)
        val NARROW = Vec(0.12, 0.12, 0.12)
        val WIDE = Vec(0.4, 0.4, 0.4)
        val ICE_SIZE = Vec(1.3, 1.9, 1.3)
    }
}
