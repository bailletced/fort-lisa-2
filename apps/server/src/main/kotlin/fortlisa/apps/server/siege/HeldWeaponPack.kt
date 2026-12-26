package fortlisa.apps.server.siege

import fortlisa.apps.server.render.wsee.WseeModelPack
import fortlisa.apps.server.render.wsee.writeJson
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.nio.file.Path
import kotlin.io.path.readText

/**
 * Adds the weapons of `assets/held` (data-formats.md §Armes tenues) to the resource pack, next to the models of
 * [WseeModelPack]: their shapes and textures as they are, and one item model per tick of each clip, which is a shape
 * and where to hold it.
 */
object HeldWeaponPack {
    fun write(heldDir: Path, resourcePackDir: Path) {
        val pack = resourcePackDir.resolve("assets").resolve(WseeModelPack.NAMESPACE)
        for ((from, to) in listOf("models" to "models/held", "textures" to "textures/item/held")) {
            heldDir.resolve(from).toFile().copyRecursively(pack.resolve(to).toFile(), overwrite = true)
        }
        val clips = Json.parseToJsonElement(heldDir.resolve("clips.json").readText()).jsonObject
        for (shape in WeaponShape.entries) {
            for (clip in shape.clips) {
                val frames = clips.getValue(shape.id).jsonObject.getValue(clip.id).jsonArray.map { it.jsonObject }
                check(frames.size == clip.ticks) { "${shape.id} ${clip.id}: ${frames.size} frames, not ${clip.ticks}" }
                for (look in BladeLook.entries) writeFrames(pack, HeldWeapon(shape, look), clip, frames)
            }
        }
    }

    /** The name of the item model of one frame, without its namespace. */
    internal fun framePath(weapon: HeldWeapon, clip: HeldClip, tick: Int): String =
        "held/${weapon.shape.id}/${weapon.look.id}/${clip.id}/$tick"

    private fun writeFrames(pack: Path, weapon: HeldWeapon, clip: HeldClip, frames: List<JsonObject>) {
        val body = "${WseeModelPack.NAMESPACE}:held/${weapon.shape.id}/${weapon.look.id}"
        frames.forEachIndexed { tick, frame ->
            val path = framePath(weapon, clip, tick)
            val wake = frame["wake"]?.jsonPrimitive?.content
            val model = buildJsonObject {
                put("parent", if (wake == null) body else "${body}_$wake")
                put("display", frame.getValue("display"))
            }
            pack.resolve("models").writeJson(path, model)
            pack.resolve("items").writeJson(path, definitionOf(path))
        }
    }

    /** As the client 26.4.1 reads it (`ClientItem.Properties`): the item is not lowered and raised at each frame. */
    private fun definitionOf(path: String): JsonObject = buildJsonObject {
        putJsonObject("model") {
            put("type", "minecraft:model")
            put("model", "${WseeModelPack.NAMESPACE}:$path")
        }
        put("hand_animation_on_swap", false)
    }
}
