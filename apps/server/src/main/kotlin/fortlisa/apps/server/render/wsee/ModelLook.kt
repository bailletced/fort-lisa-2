package fortlisa.apps.server.render.wsee

import net.minestom.server.coordinate.Pos
import net.minestom.server.instance.Instance

/** One way to show a unit: the poses of its clips by name, and the model that shows them. */
internal class ModelLook(val name: String, val clips: Map<String, ClipPoses>, val createModel: (Pos) -> UnitModel)

/**
 * The looks of a type of unit: [full], with a display per bone, and [far], a single display per unit, for one that is
 * not among the nearest (ADR 0026). They are the same one when the model has no far version.
 */
internal class UnitLooks(val full: ModelLook, val far: ModelLook) {
    init {
        check(far.clipLengths() == full.clipLengths()) {
            "${far.name} must have the clips of ${full.name}, ${full.clipLengths()}, not ${far.clipLengths()}"
        }
    }

    fun of(detailed: Boolean): ModelLook = if (detailed) full else far

    private fun ModelLook.clipLengths(): Map<String, Int> = clips.mapValues { it.value.lengthTicks }
}

/** The looks of [model]; its clips are sampled at [position], out of sight. */
internal fun looksOf(model: String, instance: Instance, position: Pos): UnitLooks {
    val modelId = WseeModelPack.convertedModelId(model)
    val full = ModelLook(modelId, sampleClips(modelId, instance, position)) { createBonesModel(modelId, instance, it) }
    val farModelId = WseeModelPack.farModelId(model) ?: return UnitLooks(full, far = full)
    val farClips = sampleClips(farModelId, instance, position)
        .mapValues { (_, clip) -> FlipBook(farModelId, clip).asClip() }
    return UnitLooks(full, far = ModelLook(farModelId, farClips) { PageModel(instance, it) })
}

/**
 * A new model at [position]. A unit that never moves gets no later turn: its facing must not rest on the yaw WSEE gives
 * each display when it spawns it.
 */
private fun createBonesModel(modelId: String, instance: Instance, position: Pos): BlockbenchModel {
    val blockbenchModel = BlockbenchModel(modelId)
    blockbenchModel.init(instance, position)
    blockbenchModel.globalRotation = position.yaw.toDouble()
    return blockbenchModel
}
