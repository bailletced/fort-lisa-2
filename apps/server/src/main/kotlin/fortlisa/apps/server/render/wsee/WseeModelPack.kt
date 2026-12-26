package fortlisa.apps.server.render.wsee

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import net.minestom.server.MinecraftServer
import net.minestom.server.coordinate.Pos
import net.worldseed.multipart.ModelEngine
import net.worldseed.resourcepack.PackBuilder
import java.io.StringReader
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name

/**
 * Converts every `.bbmodel` under `bbmodelDir` with WSEE: the resource pack (item models and textures, one per bone)
 * goes to `<outputDir>/resourcepack`, with one item model per page of the far models (ADR 0026); the bone geometry and
 * animations WSEE reads at runtime go to `<outputDir>/models`.
 * WSEE writes no `pack.mcmeta`, without which the client ignores the pack: it is written here, at the resource pack
 * format of Minecraft 26.4.1 (104.0, the client's version.json), checked with a real client on 2026-12-24.
 * WSEE keeps the loaded mappings in static state, so the last call wins for the whole JVM (ADR 0015).
 */
object WseeModelPack {
    fun load(bbmodelDir: Path, outputDir: Path) {
        val modelDataDir = outputDir.resolve("models")
        val resourcePackDir = outputDir.resolve("resourcepack")
        val packConfig = PackBuilder.generate(bbmodelDir, resourcePackDir, modelDataDir)
        Files.writeString(resourcePackDir.resolve("pack.mcmeta"), PACK_MCMETA)
        ModelEngine.loadMappings(StringReader(packConfig.modelMappings()), modelDataDir)
        lightGlowingBones(resourcePackDir.resolve("assets/worldseed/models/mobs"))
        bakeFarModels(bbmodelDir, resourcePackDir.resolve("assets"))
    }

    /** The bones that shine by themselves, by their name (data-formats.md): WSEE knows no light of a model. */
    private fun lightGlowingBones(mobsDir: Path) {
        for (file in mobsDir.toFile().walk().filter { it.name.startsWith(GLOWING) && it.extension == "json" }) {
            val bone = Json.parseToJsonElement(file.readText()).jsonObject
            val lit = bone.getValue("elements").jsonArray.map {
                JsonObject(it.jsonObject + ("light_emission" to JsonPrimitive(FULL_LIGHT)))
            }
            file.writeText(JsonObject(bone + ("elements" to JsonArray(lit))).toString())
        }
    }

    /**
     * The pages of the far models (ADR 0026), each an item model of one unit in one pose. WSEE needs an instance to
     * play the clips: one that nobody sees, for the time of the conversion.
     */
    private fun bakeFarModels(bbmodelDir: Path, assetsDir: Path) {
        val instance = MinecraftServer.getInstanceManager().createInstanceContainer()
        val pagesDir = assetsDir.resolve(NAMESPACE)
        for (modelId in bbmodelDir.listDirectoryEntries("*$FAR_SUFFIX").map { it.name }) {
            val blockbenchModel = BlockbenchModel(modelId).also { it.init(instance, Pos.ZERO) }
            val bonesDir = assetsDir.resolve("worldseed/models/mobs/$modelId/normal")
            val baker = PageBaker(bonesDir, blockbenchModel.boneNames)
            blockbenchModel.destroy()
            for (clip in sampleClips(modelId, instance, Pos.ZERO).values) {
                for ((page, pose) in FlipBook(modelId, clip).poses) {
                    pagesDir.resolve("models").writeJson(page, baker.bake(pose))
                    pagesDir.resolve("items").writeJson(page, itemOf(page))
                }
            }
        }
        MinecraftServer.getInstanceManager().unregisterInstance(instance)
    }

    /** The definition that lets an item stack name the model [page] in its `item_model` component. */
    private fun itemOf(page: String): JsonObject = buildJsonObject {
        putJsonObject("model") {
            put("type", "minecraft:model")
            put("model", "${NAMESPACE}:$page")
        }
    }

    /**
     * WSEE's id of [model]: its path relative to the converted directory. Fails, naming the model, when [load] did
     * not convert it, as when its `.bbmodel` is missing while `requireModels=false`.
     */
    internal fun convertedModelId(model: String): String {
        val modelId = "$model.bbmodel"
        check(Files.exists(ModelEngine.getGeoPath(modelId))) { "model $model was not converted: no $modelId loaded" }
        return modelId
    }

    /** The id of the far version of [model] (data-formats.md), or null when it has none. */
    internal fun farModelId(model: String): String? =
        "$model$FAR_SUFFIX".takeIf { Files.exists(ModelEngine.getGeoPath(it)) }

    /** Of what the server adds to the resource pack. */
    internal const val NAMESPACE = "fortlisa"
    private const val GLOWING = "glow_"
    private const val FULL_LIGHT = 15
    private const val FAR_SUFFIX = "_far.bbmodel"

    private const val PACK_MCMETA =
        """{"pack": {"description": "fort-lisa (WSEE models)", "min_format": [104, 0], "max_format": [104, 0]}}"""
}
