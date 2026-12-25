package fortlisa.apps.server.render.wsee

import fortlisa.apps.server.render.CLIENT_DELAY_TICKS
import net.minestom.server.coordinate.Pos
import net.minestom.server.entity.EntityType
import net.minestom.server.entity.Player
import net.minestom.server.entity.metadata.display.ItemDisplayMeta
import net.minestom.server.instance.Instance
import net.minestom.server.network.packet.server.ServerPacket
import net.minestom.server.network.packet.server.play.EntityMetaDataPacket
import net.minestom.server.network.packet.server.play.EntityRotationPacket
import net.minestom.server.network.packet.server.play.SetPassengersPacket
import net.minestom.server.utils.PacketSendingUtils
import net.worldseed.multipart.GenericModel
import net.worldseed.multipart.GenericModelImpl
import net.worldseed.multipart.animations.AnimationHandler.AnimationDirection
import net.worldseed.multipart.model_bones.BoneEntity

/**
 * One WSEE multipart model: a display entity per bone, read from the data [WseeModelPack] produced. It shows the
 * poses it is given.
 */
internal class BlockbenchModel(private val modelId: String) :
    GenericModelImpl(),
    UnitModel {
    /** Read once the model is initialised, which creates the bones. */
    private val bones: List<BoneEntity> by lazy(LazyThreadSafetyMode.NONE) { viewableBones.mapNotNull { it.entity } }

    /** The viewers as a list: WSEE's concurrent set is slow to go through for each packet. */
    private var audience: List<Player> = emptyList()

    /** The yaw the viewers see, once [turn] has changed the one the model was spawned with. */
    private var turnedYaw: Float? = null

    override var pose: BonesPose? = null
        private set

    /** The names of the bones, in the order of the poses. */
    val boneNames: List<String> get() = bones.map { it.name }

    override fun getId(): String = modelId

    override fun init(instance: Instance?, position: Pos) {
        super.init(instance, position)
        for (bone in bones) (bone.entityMeta as ItemDisplayMeta).boundUnit()
    }

    override fun moveTo(position: Pos) {
        this.position = position
    }

    override fun clipCompleted(name: String) = triggerAnimationEnd(name, AnimationDirection.FORWARD)

    /**
     * Sends the bones that move to [next]. The packets are written here and not through the metadata of the entities,
     * too slow for thousands of bones (ADR 0015); [addViewer] brings the entities up to date.
     */
    override fun show(next: Pose) {
        check(next is BonesPose) { "$modelId is shown bone by bone, not by $next" }
        val previous = pose
        pose = next
        if (audience.isEmpty()) return
        for (i in next.bones.indices) {
            val shown = previous?.bones?.get(i)
            if (shown != null && shown.looksLike(next.bones[i])) continue
            send(EntityMetaDataPacket(bones[i].entityId, next.bones[i].metadataAfter(shown)))
        }
    }

    /** The pose WSEE computes for the clips it is playing on this model. */
    fun computePose(): BonesPose {
        draw()
        return BonesPose(
            bones.map { bone ->
                val meta = bone.entityMeta as ItemDisplayMeta
                BonePose(meta.translation, meta.scale, meta.rightRotation)
            },
        )
    }

    /**
     * Turns every bone to [yaw]. As in [show], the packets are written here: WSEE would also send each bone a head
     * rotation, which a client ignores on a display (checked in Minecraft 26.4.1).
     */
    override fun turn(yaw: Float) {
        if (looksTheSame(yaw, turnedYaw ?: globalRotation.toFloat())) return
        turnedYaw = yaw
        val boneYaw = modelYaw(yaw)
        for (bone in bones) send(EntityRotationPacket(bone.entityId, boneYaw, 0f, false))
    }

    private fun send(packet: ServerPacket) = PacketSendingUtils.sendGroupedPacket(audience, packet)

    /** A new viewer is sent the bones as their entities hold them: with the current yaw and pose. */
    override fun addViewer(player: Player): Boolean {
        turnedYaw?.let { globalRotation = it.toDouble() }
        pose?.bones?.forEachIndexed { i, bonePose ->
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

    override fun generateRoot(): BoneEntity = DisplayRootBone(this) { bones }
}

/**
 * The entity without a picture that carries the [bones] of [model]. WSEE's own is an armor stand: at every tick, a
 * client searches the entities around each armor stand for some to push, here the thousands of bones of the units
 * nearby, and spent nearly half its time there in 500 vs 500 (ADR 0015). A display searches nothing.
 */
private class DisplayRootBone(model: GenericModel, private val bones: () -> List<BoneEntity>) :
    BoneEntity(EntityType.ITEM_DISPLAY, model, "root") {
    init {
        val meta = entityMeta as ItemDisplayMeta
        meta.posRotInterpolationDuration = CLIENT_DELAY_TICKS
        meta.boundUnit()
    }

    override fun updateNewViewer(player: Player) {
        super.updateNewViewer(player)
        player.sendPacket(SetPassengersPacket(entityId, bones().map { it.entityId }))
    }
}
