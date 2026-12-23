package fortlisa.apps.server.render.wsee

import net.minestom.server.entity.EquipmentSlot
import net.minestom.server.item.ItemStack
import net.minestom.server.network.packet.server.play.EntityEquipmentPacket
import net.worldseed.multipart.GenericModel
import net.worldseed.multipart.GenericModelImpl
import net.worldseed.multipart.model_bones.BoneEntity
import net.worldseed.multipart.model_bones.display_entity.RootBoneEntity

/** One WSEE multipart model: a display entity per bone, read from the data [WseeModelPack] produced. */
internal class BlockbenchModel(private val modelId: String) : GenericModelImpl() {
    override fun getId(): String = modelId

    override fun generateRoot(): BoneEntity = EmptyEquipmentRootBone(this)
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
