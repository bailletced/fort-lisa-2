package fortlisa.apps.server.render.wsee

import net.minestom.server.coordinate.Point
import net.minestom.server.coordinate.Pos
import net.minestom.server.entity.Metadata
import net.minestom.server.entity.MetadataDef
import net.minestom.server.instance.Instance
import net.worldseed.multipart.animations.AnimationHandler.AnimationDirection
import net.worldseed.multipart.animations.AnimationHandlerImpl
import kotlin.math.sqrt

/** The transform of one bone's display. Immutable, and shared by every unit in the same pose. */
internal class BonePose(val translation: Point, val scale: Point, val rotation: FloatArray) {
    private val movement: Map<Int, Metadata.Entry<*>> by lazy(LazyThreadSafetyMode.NONE) {
        java.util.Map.copyOf(
            mapOf(
                MetadataDef.Display.INTERPOLATION_DELAY.index() to Metadata.VarInt(0),
                MetadataDef.Display.TRANSLATION.index() to Metadata.Vector3(translation),
                MetadataDef.Display.ROTATION_RIGHT.index() to Metadata.Quaternion(rotation),
            ),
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
        (translation == other.translation && scale == other.scale && rotation.contentEquals(other.rotation))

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
}

/** A model shown bone by bone: the pose of each one, in the order of the model. */
internal class BonesPose(val bones: List<BonePose>) : Pose {
    override fun looksLike(other: Pose): Boolean =
        this === other || (other is BonesPose && bones.indices.all { bones[it].looksLike(other.bones[it]) })

    override fun towards(target: Pose, share: Double): Pose {
        check(target is BonesPose) { "no way from bones to $target" }
        return BonesPose(bones.indices.map { bones[it].towards(target.bones[it], share) })
    }
}

/** What a unit shows at each tick of the clip [name], from 0 to [lengthTicks]. */
internal class ClipPoses(val name: String, private val poses: List<Pose>) {
    val lengthTicks = poses.size - 1

    /** A loop that ends in its first pose shows it once per turn, not twice in a row. */
    private val period =
        if (lengthTicks > 0 && poses.first().looksLike(poses.last())) lengthTicks else poses.size

    fun at(tick: Int): Pose = poses[tick]

    fun looped(tick: Int): Pose = poses[tick % period]
}

/**
 * The clips of the model [modelId], by name. WSEE plays each clip once, on a model that stands at [position] without a
 * viewer and goes at once, and the pose of every tick is kept: a pose depends on the clip and the tick only, and
 * computing it for each unit is too slow for a large battle (ADR 0015).
 */
internal fun sampleClips(modelId: String, instance: Instance, position: Pos): Map<String, ClipPoses> {
    val model = BlockbenchModel(modelId)
    model.init(instance, position)
    val animations = AnimationHandlerImpl(model)
    animations.destroy() // its scheduled task: the clips are played here
    val clips = animations.animationPriorities().keys.associateWith { name ->
        val clip = checkNotNull(animations.getAnimation(name)) { "no clip $name in $modelId" }
        clip.setDirection(AnimationDirection.FORWARD)
        clip.play(false)
        val poses = List(clip.animationTime() + 1) { model.computePose().also { clip.tick() } }
        clip.stop()
        ClipPoses(name, poses)
    }
    model.destroy()
    return clips
}
