package fortlisa.apps.server.render.wsee

import fortlisa.apps.server.render.CLIENT_DELAY_TICKS
import net.minestom.server.coordinate.Pos
import net.minestom.server.entity.Entity
import net.minestom.server.entity.EntityType
import net.minestom.server.entity.metadata.display.ItemDisplayMeta
import net.minestom.server.instance.Instance

/**
 * A unit as a single display that turns the pages of a flip book: a client pays for each entity at every frame,
 * whatever its size, so a far unit cannot have one per bone (ADR 0026).
 */
internal class PageModel(instance: Instance, private var unitPosition: Pos) :
    Entity(EntityType.ITEM_DISPLAY),
    UnitModel {
    override var pose: Page? = null
        private set

    init {
        setNoGravity(true)
        setHasPhysics(false)
        isAutoViewable = false
        editEntityMeta(ItemDisplayMeta::class.java) { meta ->
            meta.displayContext = ItemDisplayMeta.DisplayContext.FIXED
            meta.posRotInterpolationDuration = CLIENT_DELAY_TICKS
            meta.viewRange = VIEW_RANGE
            meta.boundUnit()
        }
        setInstance(instance, facing(unitPosition))
    }

    override fun show(next: Pose) {
        check(next is Page) { "a flip book shows pages, not $next" }
        if (next === pose) return
        pose = next
        editEntityMeta(ItemDisplayMeta::class.java) { it.itemStack = next.item }
    }

    override fun moveTo(position: Pos) {
        unitPosition = position
        teleport(facing(position))
    }

    /** [moveTo] already carries the yaw: only a unit that turns where it stands has something to send. */
    override fun turn(yaw: Float) {
        if (!looksTheSame(yaw, unitPosition.yaw)) moveTo(unitPosition.withYaw(yaw))
    }

    override fun destroy() = remove()

    private fun facing(position: Pos): Pos = position.withYaw(modelYaw(position.yaw))

    private companion object {
        /** Like the bones of WSEE: seen as far as the client is sent the unit. */
        const val VIEW_RANGE = 1000f
    }
}
