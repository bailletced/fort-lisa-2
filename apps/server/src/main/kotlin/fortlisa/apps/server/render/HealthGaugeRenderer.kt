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
 * The hit points of each unit, whatever shows it: a thin gauge of its team's colour over its head, facing the player.
 * Discreet: only a wounded living unit has one, so an untouched army shows none.
 */
class HealthGaugeRenderer(private val instance: Instance) : UnitRenderer {
    private val unitDefs = mutableMapOf<Int, UnitDef>()
    private val gauges = mutableMapOf<Int, Gauge>()

    override fun spawn(unit: UnitView, def: UnitDef) {
        unitDefs[unit.id] = def
        update(unit)
    }

    override fun update(unit: UnitView) {
        if (unit.hp <= 0.0 || unit.hp >= unit.maxHp) return hide(unit.id)
        val gauge = gauges[unit.id]
        if (gauge == null) {
            gauges[unit.id] = Gauge(unit, unitDefs.getValue(unit.id), instance)
        } else {
            gauge.update(unit)
        }
    }

    /** The gauge follows the published hit points: events change nothing. */
    override fun onEvent(event: BattleEvent) = Unit

    override fun despawn(unitId: Int) {
        unitDefs.remove(unitId)
        hide(unitId)
    }

    override fun clear() {
        unitDefs.clear()
        gauges.values.forEach(Gauge::remove)
        gauges.clear()
    }

    private fun hide(unitId: Int) {
        gauges.remove(unitId)?.remove()
    }

    /** A dark strip and, thicker so that it shows on both sides, the coloured part still full. */
    private class Gauge(unit: UnitView, def: UnitDef, instance: Instance) {
        private val width = 2 * def.radius
        private val height = if (UnitTag.LARGE in def.tags) ABOVE_LARGE else ABOVE
        private var position = unit.gaugePosition()
        private var hp = unit.hp
        private val strip = display(Block.BLACK_CONCRETE)
        private val filling = display(if (unit.team == Team.RED) Block.RED_CONCRETE else Block.BLUE_CONCRETE)

        init {
            strip.resize(width, STRIP_THICKNESS, STRIP_DEPTH)
            fill(unit)
            strip.setInstance(instance, position)
            filling.setInstance(instance, position)
        }

        /** Sends only what changed, as a unit's model does. */
        fun update(unit: UnitView) {
            val newPosition = unit.gaugePosition()
            if (newPosition != position) {
                position = newPosition
                strip.teleport(position)
                filling.teleport(position)
            }
            if (unit.hp != hp) {
                hp = unit.hp
                fill(unit)
            }
        }

        fun remove() {
            strip.remove()
            filling.remove()
        }

        private fun fill(unit: UnitView) =
            filling.resize(width * unit.hp / unit.maxHp, FILLING_THICKNESS, FILLING_DEPTH)

        private fun UnitView.gaugePosition() = Pos(x, y + height, z)

        private fun display(block: Block): Entity {
            val entity = Entity(EntityType.BLOCK_DISPLAY)
            entity.setNoGravity(true)
            entity.setHasPhysics(false)
            entity.editEntityMeta(BlockDisplayMeta::class.java) { meta ->
                meta.setBlockState(block)
                meta.billboardRenderConstraints = BillboardConstraints.CENTER
                meta.posRotInterpolationDuration = MODEL_INTERPOLATION_TICKS
                meta.setBrightness(FULL_LIGHT, FULL_LIGHT)
            }
            return entity
        }

        /** A block spans [0, 1]: it starts at the left end of the gauge and is centred on its height and depth. */
        private fun Entity.resize(length: Double, thickness: Double, depth: Double) =
            editEntityMeta(BlockDisplayMeta::class.java) { meta ->
                meta.scale = Vec(length, thickness, depth)
                meta.translation = Vec(-width / 2, -thickness / 2, -depth / 2)
            }
    }

    private companion object {
        /** Blocks over the feet: just over the tallest model that is not large, the pikeman's (2.1). */
        const val ABOVE = 2.35

        /** The same for the large ones: the dread rider's (3.2). */
        const val ABOVE_LARGE = 3.5
        const val STRIP_THICKNESS = 0.08
        const val FILLING_THICKNESS = 0.05
        const val STRIP_DEPTH = 0.01
        const val FILLING_DEPTH = 0.03
        const val FULL_LIGHT = 15

        /**
         * A client moves the root of a model, an armor stand, over 3 ticks: the gauge stays with it. It trails a wool
         * block, which moves faster.
         */
        const val MODEL_INTERPOLATION_TICKS = 3
    }
}
