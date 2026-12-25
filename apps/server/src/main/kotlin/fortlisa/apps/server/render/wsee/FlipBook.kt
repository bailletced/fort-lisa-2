package fortlisa.apps.server.render.wsee

import net.minestom.server.component.DataComponents
import net.minestom.server.item.ItemStack
import net.minestom.server.item.Material

/** A whole unit in one pose: the item model [WseeModelPack] baked from the bones of its far model. */
internal class Page(itemModel: String) : Pose {
    val item: ItemStack = ItemStack.of(Material.PAPER).with(DataComponents.ITEM_MODEL, itemModel)

    override fun looksLike(other: Pose): Boolean = this === other

    /** There is nothing between two pages. */
    override fun towards(target: Pose, share: Double): Pose = target
}

/** The pages of [clip] of the far model [modelId]: one pose every [TICKS_PER_PAGE] ticks. */
internal class FlipBook(private val modelId: String, private val clip: ClipPoses) {
    /**
     * By the name of their item model. A loop that ends in its first pose goes back to its first page; any
     * other clip ends in its last pose, even when it lasts an odd number of ticks.
     */
    val poses: Map<String, Pose> =
        ((0..clip.lengthTicks step TICKS_PER_PAGE) + clip.lengthTicks).associate { pageName(it) to clip.at(it) }

    fun asClip(): ClipPoses {
        val pages = poses.keys.associateWith { Page("$PAGE_NAMESPACE:$it") }
        return ClipPoses(clip.name, List(clip.lengthTicks + 1) { tick -> pages.getValue(pageName(tick)) })
    }

    private fun pageName(tick: Int): String {
        val closed = tick == clip.lengthTicks && clip.at(tick).looksLike(clip.at(0))
        val page = if (closed) 0 else tick / TICKS_PER_PAGE
        return "${modelId.removeSuffix(".bbmodel")}/${clip.name}/$page"
    }

    companion object {
        const val PAGE_NAMESPACE = "fortlisa"

        /** Shorter pages would double the item models, and be seen within 32 blocks only (see [ShownUnit.animate]). */
        const val TICKS_PER_PAGE = ShownUnit.FAR_DRAW_PERIOD
    }
}
