package fortlisa.apps.server.render.wsee

import net.minestom.server.entity.EquipmentSlot
import net.minestom.server.item.ItemStack
import net.minestom.server.network.packet.server.play.EntityEquipmentPacket
import net.worldseed.multipart.GenericModel
import net.worldseed.multipart.GenericModelImpl
import net.worldseed.multipart.model_bones.BoneEntity
import net.worldseed.multipart.model_bones.display_entity.RootBoneEntity

/**
 * One WSEE multipart model: a display entity per bone, read from the data [WseeModelPack] produced. Drawing the bones
 * every tick was over half the cost of a battle of 800 units, so a model without a viewer within [NEAR_BLOCKS] is drawn
 * every other tick: a client glides each bone over 2 ticks anyway. [drawOffset] spreads the models over even and odd
 * ticks.
 */
internal class BlockbenchModel(private val modelId: String, private val drawOffset: Int = 0) : GenericModelImpl() {
    private var draws = 0

    override fun getId(): String = modelId

    override fun draw() {
        val first = draws == 0 // a new model takes its pose at once
        val due = (draws++ + drawOffset) % FAR_DRAW_PERIOD == 0
        if (first || due || isSeenClosely()) super.draw()
    }

    private fun isSeenClosely(): Boolean =
        viewers.any { it.position.distanceSquared(position) < NEAR_BLOCKS * NEAR_BLOCKS }

    override fun generateRoot(): BoneEntity = EmptyEquipmentRootBone(this)

    private companion object {
        const val NEAR_BLOCKS = 32.0
        const val FAR_DRAW_PERIOD = 2 // the bone interpolation of WSEE 13.0.4, in ticks: longer would jerk
    }
}

/**
 * WSEE 13.0.4 sends the root armor stand's equipment packet to every new viewer without a null check. Since
 * Minestom 2026.12 that packet is null for an entity without equipment, and the player connection throws
 * (ADR 0015). Sending one empty slot restores what Minestom 2026.07.22-26.2 sent: every slot empty.
 */
private class EmptyEquipmentRootBone(model: GenericModel) : RootBoneEntity(model) {
    override fun getEquipmentsPacket(): EntityEquipmentPacket =
        EntityEquipmentPacket(entityId, mapOf(EquipmentSlot.HELMET to ItemStack.AIR))
}
