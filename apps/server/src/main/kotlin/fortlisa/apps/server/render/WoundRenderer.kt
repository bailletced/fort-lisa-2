package fortlisa.apps.server.render

import fortlisa.battle.domain.api.BattleEvent
import fortlisa.battle.domain.api.Damaged
import fortlisa.battle.domain.api.UnitView
import fortlisa.battle.domain.def.UnitDef
import fortlisa.battle.domain.tuning.Tuning
import net.minestom.server.coordinate.Vec
import net.minestom.server.instance.Instance
import net.minestom.server.instance.block.Block
import net.minestom.server.network.packet.server.play.ParticlePacket
import net.minestom.server.particle.Particle

/**
 * The wounds of the units, whatever shows them: red crumbs burst from the chest on Damaged, more for a heavy blow, when
 * the client sees the blow land ([CLIENT_DELAY_TICKS]).
 */
class WoundRenderer(private val instance: Instance) : UnitRenderer {
    private val shownUnits = mutableMapOf<Int, ShownUnit>()

    override fun spawn(unit: UnitView, def: UnitDef) {
        shownUnits[unit.id] = ShownUnit(unit, def.radius)
    }

    override fun update(unit: UnitView) {
        val shownUnit = shownUnits.getValue(unit.id)
        shownUnit.unit = unit
        shownUnit.wounds.forEach { it.ticksLeft-- }
        while (shownUnit.wounds.firstOrNull()?.ticksLeft == 0) {
            instance.sendGroupedPacket(shownUnit.wounds.removeFirst().burst)
        }
    }

    /** The burst stays where the blow landed: the client shows the unit there when the burst comes. */
    override fun onEvent(event: BattleEvent) {
        if (event !is Damaged) return
        val shownUnit = shownUnits.getValue(event.targetId)
        val unit = shownUnit.unit
        val chest = Vec(unit.x, unit.y + Tuning.HIT_HEIGHT, unit.z)
        val spread = shownUnit.radius * SPREAD_PER_RADIUS
        val count = (event.amount / DAMAGE_PER_PARTICLE).toInt().coerceIn(MIN_PARTICLES, MAX_PARTICLES)
        shownUnit.wounds += Wound(ParticlePacket(WOUND, chest, Vec(spread, spread, spread), SPEED, count))
    }

    override fun despawn(unitId: Int) {
        shownUnits.remove(unitId)
    }

    override fun clear() = shownUnits.clear()

    /** A unit as last published, an event coming before the update of its tick, and its wounds not shown yet. */
    private class ShownUnit(var unit: UnitView, val radius: Double) {
        val wounds = ArrayDeque<Wound>()
    }

    /** The update of the tick of the blow already counts one: the burst leaves [CLIENT_DELAY_TICKS] ticks after it. */
    private class Wound(val burst: ParticlePacket) {
        var ticksLeft = CLIENT_DELAY_TICKS + 1
    }

    private companion object {
        val WOUND: Particle = Particle.BLOCK.withBlock(Block.REDSTONE_BLOCK)

        /** The crumbs start out to the surface of the body: at its centre, the model would hide them. */
        const val SPREAD_PER_RADIUS = 0.6
        const val SPEED = 0.1f
        const val DAMAGE_PER_PARTICLE = 3.0
        const val MIN_PARTICLES = 5
        const val MAX_PARTICLES = 25
    }
}
