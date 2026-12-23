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
import net.minestom.server.entity.metadata.display.BlockDisplayMeta
import net.minestom.server.instance.Instance
import net.minestom.server.instance.block.Block

/**
 * Renderer without models (architecture.md §Serveur): one `block_display` per unit, `2r × 2r × 1.8` (`2.5` high if
 * `large`), red or blue wool, moved with a 1-tick teleport interpolation. Write-only: Minestom never moves it on its
 * own (no gravity, no physics), so what is shown is exactly what the engine published.
 */
class PlaceholderRenderer(private val instance: Instance) : UnitRenderer {
    private val displays = mutableMapOf<Int, Entity>()

    override fun spawn(unit: UnitView, def: UnitDef) {
        check(unit.id !in displays) { "unit ${unit.id} is already shown" }
        val display = Entity(EntityType.BLOCK_DISPLAY)
        display.setNoGravity(true)
        display.setHasPhysics(false)
        display.editEntityMeta(BlockDisplayMeta::class.java) { meta ->
            val height = if (UnitTag.LARGE in def.tags) LARGE_HEIGHT else HEIGHT
            meta.setBlockState(if (unit.team == Team.RED) Block.RED_WOOL else Block.BLUE_WOOL)
            meta.scale = Vec(2 * def.radius, height, 2 * def.radius)
            // A block spans [0, 1]: shifted by −r it is centred on the unit, and the entity yaw turns it in place.
            meta.translation = Vec(-def.radius, 0.0, -def.radius)
            meta.posRotInterpolationDuration = INTERPOLATION_TICKS
        }
        display.setInstance(instance, unit.position())
        displays[unit.id] = display
    }

    /** Teleports only when the position or the yaw changed: a still unit sends no packet. */
    override fun update(unit: UnitView) {
        val display = displays.getValue(unit.id)
        val shown = display.position
        val yaw = mcYaw(unit.yaw)
        val moved = shown.x() != unit.x || shown.y() != unit.y || shown.z() != unit.z
        if (!moved && shown.yaw() == yaw) return
        display.teleport(Pos(unit.x, unit.y, unit.z, yaw, 0f))
    }

    /** Placeholders have no clips: events change nothing. */
    override fun onEvent(event: BattleEvent) = Unit

    override fun despawn(unitId: Int) {
        displays.remove(unitId)?.remove()
    }

    override fun clear() {
        displays.values.forEach(Entity::remove)
        displays.clear()
    }

    /** engine.md §1: y is the feet. */
    private fun UnitView.position() = Pos(x, y, z, mcYaw(yaw), 0f)

    /** engine.md §1: mcYaw = toDegrees(yaw) − 90. */
    private fun mcYaw(yaw: Double): Float = (Math.toDegrees(yaw) - MINECRAFT_YAW_OFFSET).toFloat()

    private companion object {
        const val HEIGHT = 1.8
        const val LARGE_HEIGHT = 2.5
        const val INTERPOLATION_TICKS = 1
        const val MINECRAFT_YAW_OFFSET = 90.0
    }
}
