package fortlisa.apps.server.render.wsee

import net.worldseed.multipart.ModelEngine
import net.worldseed.resourcepack.PackBuilder
import java.io.StringReader
import java.nio.file.Path

/**
 * Converts every `.bbmodel` under [bbmodelDir] with WSEE: the resource pack (item models and textures, one per bone)
 * goes to `<outputDir>/resourcepack`, the bone geometry and animations WSEE reads at runtime to `<outputDir>/models`.
 * WSEE keeps the loaded mappings in static state, so the last call wins for the whole JVM (ADR 0015).
 */
object WseeModelPack {
    fun load(bbmodelDir: Path, outputDir: Path) {
        val modelDataDir = outputDir.resolve("models")
        val packConfig = PackBuilder.generate(bbmodelDir, outputDir.resolve("resourcepack"), modelDataDir)
        ModelEngine.loadMappings(StringReader(packConfig.modelMappings()), modelDataDir)
    }

    /** WSEE names a model after its path relative to the converted directory. */
    internal fun modelId(model: String): String = "$model.bbmodel"
}
