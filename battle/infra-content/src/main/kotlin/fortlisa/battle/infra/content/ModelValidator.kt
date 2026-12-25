package fortlisa.battle.infra.content

import fortlisa.battle.domain.def.ChargeParams
import fortlisa.battle.domain.def.UnitDef
import fortlisa.battle.domain.tuning.Tuning
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import java.nio.file.Path
import kotlin.io.path.isRegularFile
import kotlin.io.path.readText
import kotlin.math.abs

/**
 * Checks a unit against its Blockbench model `<modelsRoot>/<model>.bbmodel` (data-formats.md §Validation des
 * modèles): every referenced clip and `hit` exist, and the clips of an ability and of the death last what the YAML
 * says: a timing changed without its model would show a blow before or after its damage.
 * A missing model is only a warning, unless [requireModels] (system property `requireModels`, passed by Gradle).
 */
class ModelValidator(
    private val modelsRoot: Path = Path.of("assets", "models"),
    private val requireModels: Boolean = System.getProperty(REQUIRE_MODELS_PROPERTY) == "true",
    private val warn: (String) -> Unit = { System.err.println(it) },
) {
    /** [unitFile] is the unit's file, named in errors about clips. */
    fun validate(unitFile: String, unit: UnitDef) {
        val modelPath = modelsRoot.resolve("${unit.model}.bbmodel")
        if (!modelPath.isRegularFile()) {
            val message = "${unit.model}.bbmodel not found in $modelsRoot"
            if (requireModels) failIn(unitFile, "model", message)
            warn("WARN $unitFile: model: $message (requireModels=false: check skipped)")
            return
        }
        val clipLengths = readClipLengths(modelPath)
        fun clip(keyPath: String, name: String): Double =
            clipLengths[name] ?: failIn(unitFile, keyPath, "clip '$name' missing from $modelPath")

        fun clipLasting(ticks: Int, ticksKey: String, clipKey: String, name: String) {
            val clipTicks = clip(clipKey, name) * Tuning.TICKS_PER_SECOND
            if (abs(clipTicks - ticks) >= HALF_TICK) {
                failIn(unitFile, ticksKey, "$ticks ticks, but clip '$name' lasts $clipTicks ticks")
            }
        }

        clip("animations.idle", unit.animations.idle)
        clip("animations.move", unit.animations.move)
        clipLasting(unit.deathTicks, ticksKey = "deathTicks", clipKey = "animations.death", unit.animations.death)
        clip("animations.flee", unit.animations.flee)
        unit.animations.climb?.let { clip("animations.climb", it) }
        unit.animations.swim?.let { clip("animations.swim", it) }
        clip("model", HIT_CLIP)
        unit.abilities.forEachIndexed { index, ability ->
            val params = ability.params
            val keyPath = "abilities[$index]"
            if (params is ChargeParams) { // engine.md §5.6: the windup, the run and the recover each have a clip
                clip("$keyPath.charge.run", params.runAnimation)
                clipLasting(ability.recoverTicks, "$keyPath.recoverTicks", "$keyPath.charge.stop", params.stopAnimation)
                clipLasting(ability.windupTicks, "$keyPath.windupTicks", "$keyPath.animation", ability.animation)
            } else {
                val attackTicks = ability.windupTicks + ability.recoverTicks
                clipLasting(attackTicks, "$keyPath.windupTicks", "$keyPath.animation", ability.animation)
            }
        }
    }

    /** Clip name → length in seconds, from `animations[].name` and `animations[].length`. */
    private fun readClipLengths(modelPath: Path): Map<String, Double> {
        val file = modelPath.toString()
        val root: JsonElement = try {
            Json.parseToJsonElement(modelPath.readText())
        } catch (e: SerializationException) {
            failIn(file, null, "invalid JSON", e)
        }
        val animations = (root as? JsonObject)?.get("animations") ?: return emptyMap()
        if (animations !is JsonArray) failIn(file, "animations", "expected an array")
        return animations.mapIndexed { index, animation ->
            val keyPath = "animations[$index]"
            val fields = animation as? JsonObject ?: failIn(file, keyPath, "expected an object")
            val name = (fields["name"] as? JsonPrimitive)?.takeIf { it.isString }?.content
                ?: failIn(file, "$keyPath.name", "expected a string")
            val length = (fields["length"] as? JsonPrimitive)?.takeUnless { it.isString }?.doubleOrNull
                ?: failIn(file, "$keyPath.length", "expected a number of seconds")
            name to length
        }.toMap()
    }

    private companion object {
        const val REQUIRE_MODELS_PROPERTY = "requireModels"

        /** Played by the renderer on `Damaged` (contracts.md C4), so every model needs it. */
        const val HIT_CLIP = "hit"
        const val HALF_TICK = 0.5
    }
}
