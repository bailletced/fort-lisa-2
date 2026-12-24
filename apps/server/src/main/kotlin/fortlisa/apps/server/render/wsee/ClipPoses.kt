package fortlisa.apps.server.render.wsee

import net.minestom.server.coordinate.Point
import net.minestom.server.entity.Metadata
import net.minestom.server.entity.MetadataDef
import net.minestom.server.entity.metadata.display.ItemDisplayMeta
import net.worldseed.multipart.GenericModelImpl
import net.worldseed.multipart.ModelLoader
import net.worldseed.multipart.animations.AnimationHandler.AnimationDirection
import net.worldseed.multipart.animations.AnimationHandlerImpl
import net.worldseed.multipart.model_bones.ModelBoneImpl
import net.worldseed.multipart.model_bones.ModelBoneViewable
import kotlin.math.sqrt

/** The transform of one bone's display. Immutable, and shared by every unit in the same pose. */
internal class BonePose(val translation: Point, val scale: Point, val rotation: FloatArray) {
    private val movement: Map<Int, Metadata.Entry<*>> by lazy(LazyThreadSafetyMode.NONE) {
        java.util.Map.of(
            MetadataDef.Display.INTERPOLATION_DELAY.index(), Metadata.VarInt(0),
            MetadataDef.Display.TRANSLATION.index(), Metadata.Vector3(translation),
            MetadataDef.Display.ROTATION_RIGHT.index(), Metadata.Quaternion(rotation),
        )
    }

    private val movementAndScale: Map<Int, Metadata.Entry<*>> by lazy(LazyThreadSafetyMode.NONE) {
        java.util.Map.copyOf(movement + (MetadataDef.Display.SCALE.index() to Metadata.Vector3(scale)))
    }

    /**
     * What a client that shows [previous] needs to glide to this pose: the body of a metadata packet. Built once for
     * all the units, and immutable for Java too: EntityMetaDataPacket copies any other map.
     */
    fun metadataAfter(previous: BonePose?): Map<Int, Metadata.Entry<*>> =
        if (previous != null && previous.scale == scale) movement else movementAndScale

    fun looksLike(other: BonePose): Boolean = this === other ||
        translation == other.translation && scale == other.scale && rotation.contentEquals(other.rotation)

    /** The pose at [share] (0 to 1) of the way to [target]. */
    fun towards(target: BonePose, share: Double) = BonePose(
        translation.add(target.translation.sub(translation).mul(share)),
        scale.add(target.scale.sub(scale).mul(share)),
        turnTowards(target.rotation, share.toFloat()),
    )

    /** Linear between the two quaternions then normalised: a blend is too short to tell it from a slerp. */
    private fun turnTowards(target: FloatArray, share: Float): FloatArray {
        val dot = rotation.indices.sumOf { (rotation[it] * target[it]).toDouble() }
        val side = if (dot < 0) -1f else 1f // q and −q are one rotation: the nearer one turns the short way
        val mixed = FloatArray(rotation.size) { rotation[it] * (1 - share) + target[it] * side * share }
        val length = sqrt(mixed.sumOf { (it * it).toDouble() }).toFloat()
        return FloatArray(mixed.size) { mixed[it] / length }
    }

    private inline fun FloatArray.sumOf(value: (Float) -> Double): Double {
        var sum = 0.0
        for (element in this) sum += value(element)
        return sum
    }
}

/** The pose of every bone, in the order of the model, at each tick of the clip [name], from 0 to [lengthTicks]. */
internal class ClipPoses(val name: String, private val frames: List<List<BonePose>>) {
    val lengthTicks = frames.size - 1

    /** A loop that ends in its first pose shows it once per turn, not twice in a row. */
    private val period =
        if (lengthTicks > 0 && looksLike(frames.first(), frames.last())) lengthTicks else frames.size

    fun at(tick: Int): List<BonePose> = frames[tick]

    fun looped(tick: Int): List<BonePose> = frames[tick % period]

    private fun looksLike(pose: List<BonePose>, other: List<BonePose>) =
        pose.indices.all { pose[it].looksLike(other[it]) }
}

/**
 * The clips of the model [modelId], by name. WSEE plays each clip once, on a model no one sees, and the pose of every
 * tick is kept: a pose depends on the clip and the tick only, and computing it again for each unit was over half the
 * cost of a battle of 1000 units.
 */
internal fun sampleClips(modelId: String): Map<String, ClipPoses> {
    val model = UnseenModel(modelId)
    val animations = AnimationHandlerImpl(model)
    animations.destroy() // its scheduled task: the clips are played here
    return animations.animationPriorities().keys.associateWith { name ->
        val clip = checkNotNull(animations.getAnimation(name)) { "no clip $name in $modelId" }
        clip.setDirection(AnimationDirection.FORWARD)
        clip.play(false)
        val frames = List(clip.animationTime() + 1) { model.pose().also { clip.tick() } }
        clip.stop()
        ClipPoses(name, frames)
    }
}

/** A model with its bones, in no instance. */
private class UnseenModel(private val modelId: String) : GenericModelImpl() {
    private val bones: List<ModelBoneImpl>

    init {
        loadBones(ModelLoader.loadModel(modelId), 1f)
        // The bones of GenericModelImpl.viewableBones, which only `init` fills, and in its order.
        bones = parts.values.filterIsInstance<ModelBoneViewable>().map { it as ModelBoneImpl }
            .filter { it.entity != null }
    }

    override fun getId(): String = modelId

    fun pose(): List<BonePose> {
        draw()
        return bones.map { bone ->
            val meta = bone.entity.entityMeta as ItemDisplayMeta
            BonePose(meta.translation, meta.scale, meta.rightRotation)
        }
    }
}
