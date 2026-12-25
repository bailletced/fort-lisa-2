package fortlisa.apps.server.render

import fortlisa.battle.domain.api.BattleEvent
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.api.UnitTag
import fortlisa.battle.domain.api.UnitView
import fortlisa.battle.domain.def.UnitDef
import net.minestom.server.coordinate.Pos
import net.minestom.server.coordinate.Vec
import net.minestom.server.entity.Entity
import net.minestom.server.entity.EntityType
import net.minestom.server.entity.metadata.display.AbstractDisplayMeta.BillboardConstraints
import net.minestom.server.entity.metadata.display.BlockDisplayMeta
import net.minestom.server.instance.Instance
import net.minestom.server.instance.block.Block

/**
 * The hit points of each unit, whatever shows it: a thin gauge of its team's colour over its head, facing the player,
 * of the same size for every unit. Discreet: only a wounded living unit has one, so an untouched army shows none. A
 * blow shortens it when the client sees the blow land ([CLIENT_DELAY_TICKS]).
 */
class HealthGaugeRenderer(private val instance: Instance) : UnitRenderer {
    private val shownUnits = mutableMapOf<Int, ShownUnit>()

    override fun spawn(unit: UnitView, def: UnitDef) {
        shownUnits[unit.id] = ShownUnit(unit, def)
    }

    override fun update(unit: UnitView) {
        val shownUnit = shownUnits.getValue(unit.id)
        val shownHp = shownUnit.hpHistory.shift(unit.hp)
        val gauge = shownUnit.gauge
        when {
            shownHp <= 0.0 || shownHp >= unit.maxHp -> shownUnit.removeGauge()
            gauge == null -> shownUnit.gauge = Gauge(unit, shownHp, shownUnit.height, instance)
            else -> gauge.update(unit, shownHp)
        }
    }

    /** The gauge follows the published hit points: events change nothing. */
    override fun onEvent(event: BattleEvent) = Unit

    override fun despawn(unitId: Int) {
        shownUnits.remove(unitId)?.removeGauge()
    }

    override fun clear() {
        shownUnits.values.forEach(ShownUnit::removeGauge)
        shownUnits.clear()
    }

    /** A unit, with its gauge while it shows one. */
    private class ShownUnit(unit: UnitView, def: UnitDef) {
        val height = if (UnitTag.LARGE in def.tags) ABOVE_LARGE else ABOVE
        val hpHistory = HpHistory(unit.hp)
        var gauge: Gauge? = null

        fun removeGauge() {
            gauge?.remove()
            gauge = null
        }
    }

    /** The hit points of the last [CLIENT_DELAY_TICKS] ticks, at first those of the spawn. */
    private class HpHistory(spawnHp: Double) {
        private val hps = DoubleArray(CLIENT_DELAY_TICKS) { spawnHp }
        private var oldest = 0

        /** Records [hp], one tick after the last, and returns those of [CLIENT_DELAY_TICKS] ticks before. */
        fun shift(hp: Double): Double {
            val shifted = hps[oldest]
            hps[oldest] = hp
            oldest = (oldest + 1) % hps.size
            return shifted
        }
    }

    /** A dark strip and, thicker so that it shows on both sides, the coloured part still full. */
    private class Gauge(unit: UnitView, private var hp: Double, private val height: Double, instance: Instance) {
        private var position = unit.gaugePosition()
        private val strip = display(Block.BLACK_CONCRETE)
        private val filling = display(if (unit.team == Team.RED) Block.RED_CONCRETE else Block.BLUE_CONCRETE)

        init {
            strip.resize(WIDTH, STRIP_THICKNESS, STRIP_DEPTH)
            fill(unit.maxHp)
            strip.setInstance(instance, position)
            filling.setInstance(instance, position)
        }

        /** Sends only what changed, as a unit's model does. */
        fun update(unit: UnitView, newHp: Double) {
            val newPosition = unit.gaugePosition()
            if (newPosition != position) {
                position = newPosition
                strip.teleport(position)
                filling.teleport(position)
            }
            if (newHp != hp) {
                hp = newHp
                fill(unit.maxHp)
            }
        }

        fun remove() {
            strip.remove()
            filling.remove()
        }

        private fun fill(maxHp: Double) = filling.resize(WIDTH * hp / maxHp, FILLING_THICKNESS, FILLING_DEPTH)

        private fun UnitView.gaugePosition() = Pos(x, y + height, z)

        private fun display(block: Block): Entity {
            val entity = Entity(EntityType.BLOCK_DISPLAY)
            entity.setNoGravity(true)
            entity.setHasPhysics(false)
            entity.editEntityMeta(BlockDisplayMeta::class.java) { meta ->
                meta.setBlockState(block)
                meta.billboardRenderConstraints = BillboardConstraints.CENTER
                meta.posRotInterpolationDuration = CLIENT_DELAY_TICKS
                meta.setBrightness(FULL_LIGHT, FULL_LIGHT)
                // The box a client tests against its field of view: without one, it draws every gauge, seen or not.
                meta.width = WIDTH.toFloat()
                meta.height = WIDTH.toFloat()
            }
            return entity
        }

        /** A block spans [0, 1]: it starts at the left end of the gauge and is centred on its height and depth. */
        private fun Entity.resize(length: Double, thickness: Double, depth: Double) =
            editEntityMeta(BlockDisplayMeta::class.java) { meta ->
                meta.scale = Vec(length, thickness, depth)
                meta.translation = Vec(-WIDTH / 2, -thickness / 2, -depth / 2)
            }
    }

    private companion object {
        /** Blocks over the feet: just over the tallest model that is not large, the pikeman's (2.1). */
        const val ABOVE = 2.35

        /** The same for the large ones: the dread rider's (3.2). */
        const val ABOVE_LARGE = 3.5
        const val WIDTH = 0.8
        const val STRIP_THICKNESS = 0.08
        const val FILLING_THICKNESS = 0.05
        const val STRIP_DEPTH = 0.01
        const val FILLING_DEPTH = 0.03
        const val FULL_LIGHT = 15
    }
}
