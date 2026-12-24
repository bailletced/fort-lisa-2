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
import net.worldseed.multipart.model_bones.display_entity.RootBoneEntity

/**
 * One WSEE multipart model: a display entity per bone, read from the data [WseeModelPack] produced. It shows the
 * [pose] it is given.
 */
internal class BlockbenchModel(private val modelId: String) : GenericModelImpl() {
    /** Read once the model is initialised, which creates the bones. */
    private val bones: List<BoneEntity> by lazy(LazyThreadSafetyMode.NONE) { viewableBones.mapNotNull { it.entity } }

    /**
     * The pose the viewers see, one entry per bone: only the bones that move are sent. Null before the first one, while
     * the model rests. The packets are written here and not through the metadata of the entities, whose bookkeeping for
     * thousands of bones cost more than the poses; [addViewer] brings the entities up to date.
     */
    var pose: List<BonePose>? = null
        set(next) {
            val previous = field
            field = next
            if (next == null || audience.isEmpty()) return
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

    /** The yaw the viewers see, once [turn] has changed the one the model was spawned with. */
    private var turnedYaw: Float? = null

    /**
     * Turns every bone to [yaw]. As for [pose], the packets are written here: WSEE would also send each bone a head
     * rotation, which a client ignores on a display (checked in Minecraft 26.4.1).
     */
    fun turn(yaw: Float) {
        turnedYaw = yaw
        val boneYaw = Pos.fixYaw(yaw + HALF_TURN)
        for (bone in bones) send(EntityRotationPacket(bone.entityId, boneYaw, 0f, false))
    }

    private fun send(packet: ServerPacket) = PacketSendingUtils.sendGroupedPacket(audience, packet)

    /** The viewers as a list: going through WSEE's concurrent set for each packet was a sixth of a tick. */
    private var audience: List<Player> = emptyList()

    /** Where [setPosition] last put the model; WSEE's own field, which only it can write, keeps the first place. */
    private var movedTo: Pos? = null
    private val roots = mutableListOf<BoneEntity>()

    override fun getId(): String = modelId

    override fun getPosition(): Pos = movedTo ?: super.getPosition()

    /** Moves the roots, which carry the bones: WSEE would go through every bone to find them. */
    override fun setPosition(position: Pos) {
        movedTo = position
        val rootPosition = position.withView(0f, 0f)
        for (root in roots) root.refreshPosition(rootPosition, true)
    }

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

    override fun generateRoot(): BoneEntity = EmptyEquipmentRootBone(this).also(roots::add)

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
