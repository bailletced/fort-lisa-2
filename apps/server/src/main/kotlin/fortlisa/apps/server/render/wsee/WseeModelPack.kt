package fortlisa.apps.server.render.wsee

import net.worldseed.multipart.ModelEngine
import net.worldseed.resourcepack.PackBuilder
import java.io.StringReader
import java.nio.file.Files
import java.nio.file.Path

/**
 * Converts every `.bbmodel` under `bbmodelDir` with WSEE: the resource pack (item models and textures, one per bone)
 * goes to `<outputDir>/resourcepack`, the bone geometry and animations WSEE reads at runtime to `<outputDir>/models`.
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

    private const val PACK_MCMETA =
        """{"pack": {"description": "fort-lisa (WSEE models)", "min_format": [104, 0], "max_format": [104, 0]}}"""
}
