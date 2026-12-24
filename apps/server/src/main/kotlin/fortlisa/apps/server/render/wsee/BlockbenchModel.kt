package fortlisa.apps.server.render.wsee

import net.minestom.server.coordinate.Pos
import net.minestom.server.entity.EquipmentSlot
import net.minestom.server.entity.Player
import net.minestom.server.entity.metadata.display.ItemDisplayMeta
import net.minestom.server.item.ItemStack
import net.minestom.server.network.packet.server.ServerPacket
import net.minestom.server.network.packet.server.play.EntityEquipmentPacket
import net.minestom.server.network.packet.server.play.EntityMetaDataPacket
import net.minestom.server.network.packet.server.play.EntityRotationPacket
import net.minestom.server.utils.PacketSendingUtils
import net.worldseed.multipart.GenericModel
import net.worldseed.multipart.GenericModelImpl
import net.worldseed.multipart.model_bones.BoneEntity
import net.worldseed.multipart.model_bones.ModelBone
import net.worldseed.multipart.model_bones.display_entity.RootBoneEntity

/**
 * One WSEE multipart model: a display entity per bone, read from the data [WseeModelPack] produced. It shows the
 * poses it is given.
 */
internal class BlockbenchModel(private val modelId: String) : GenericModelImpl() {
    /** Read once the model is initialised, which creates the bones. */
    private val bones: List<BoneEntity> by lazy(LazyThreadSafetyMode.NONE) { viewableBones.mapNotNull { it.entity } }

    /** The bones without a parent: each has a root entity, which carries its children. */
    private val rootBones: List<ModelBone> by lazy(LazyThreadSafetyMode.NONE) {
        parts.values.filter { it.parent == null }
    }

    /** The viewers as a list: WSEE's concurrent set is slow to go through for each packet. */
    private var audience: List<Player> = emptyList()

    /** Where [setPosition] last put the model; WSEE's own field, which only it can write, keeps the first place. */
    private var movedTo: Pos? = null

    /** The yaw the viewers see, once [turn] has changed the one the model was spawned with. */
    private var turnedYaw: Float? = null

    /** The pose the viewers see, one entry per bone; null before the first [show], while the model rests. */
    var pose: List<BonePose>? = null
        private set

    override fun getId(): String = modelId

    override fun getPosition(): Pos = movedTo ?: super.getPosition()

    /** Moves the roots, which carry the bones: WSEE would go through every bone to find them. */
    override fun setPosition(position: Pos) {
        movedTo = position
        for (bone in rootBones) bone.teleport(position)
    }

    /**
     * Sends the bones that move to [next]. The packets are written here and not through the metadata of the entities,
     * too slow for thousands of bones (ADR 0015); [addViewer] brings the entities up to date.
     */
    fun show(next: List<BonePose>) {
        val previous = pose
        pose = next
        if (audience.isEmpty()) return
        for (i in next.indices) {
            val shown = previous?.get(i)
            if (shown != null && shown.looksLike(next[i])) continue
            send(EntityMetaDataPacket(bones[i].entityId, next[i].metadataAfter(shown)))
        }
    }

    /** The pose WSEE computes for the clips it is playing on this model. */
    fun computePose(): List<BonePose> {
        draw()
        return bones.map { bone ->
            val meta = bone.entityMeta as ItemDisplayMeta
            BonePose(meta.translation, meta.scale, meta.rightRotation)
        }
    }

    /**
     * Turns every bone to [yaw]. As in [show], the packets are written here: WSEE would also send each bone a head
     * rotation, which a client ignores on a display (checked in Minecraft 26.4.1).
     */
    fun turn(yaw: Float) {
        turnedYaw = yaw
        val boneYaw = Pos.fixYaw(yaw + HALF_TURN)
        for (bone in bones) send(EntityRotationPacket(bone.entityId, boneYaw, 0f, false))
    }

    private fun send(packet: ServerPacket) = PacketSendingUtils.sendGroupedPacket(audience, packet)

    /** A new viewer is sent the bones as their entities hold them: with the current yaw and pose. */
    override fun addViewer(player: Player): Boolean {
        turnedYaw?.let { globalRotation = it.toDouble() }
        pose?.forEachIndexed { i, bonePose ->
            val meta = bones[i].entityMeta as ItemDisplayMeta
            meta.setNotifyAboutChanges(false)
            meta.translation = bonePose.translation
            meta.scale = bonePose.scale.asVec()
            meta.rightRotation = bonePose.rotation
            meta.setNotifyAboutChanges(true)
        }
        return super.addViewer(player).also { audience = viewers.toList() }
    }

    override fun removeViewer(player: Player): Boolean = super.removeViewer(player).also { audience = viewers.toList() }

    override fun generateRoot(): BoneEntity = EmptyEquipmentRootBone(this)

    private companion object {
        /** WSEE models look along −Z, Minecraft yaws turn from +Z. */
        const val HALF_TURN = 180f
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
