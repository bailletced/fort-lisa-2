package fortlisa.apps.server.render.wsee

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.copyTo
import kotlin.io.path.createDirectory
import kotlin.io.path.extension
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name

/**
 * The models every WSEE test renders, converted once per test JVM: the realistic models of stream H
 * (`assets/models`) and the spike model ([SpikeUnits.bbmodelDir]), into one directory. Converting `assets/models`
 * takes about ten seconds, and WSEE keeps the loaded mappings in static state, where the last [WseeModelPack.load]
 * wins for the whole JVM (ADR 0015): one load of both sets lets every test find the models it needs, in any order.
 * So no test calls [WseeModelPack.load] itself; each reads [dir] (or calls [ensureLoaded]) before rendering.
 *
 * Only the converted files are shared: each test still builds its own `Env`, instance and renderer.
 */
internal object ConvertedModels {
    /** The output of [WseeModelPack.load]: `resourcepack/` and `models/`. Converts on first access. */
    val dir: Path by lazy(::convert)

    fun ensureLoaded() {
        dir
    }

    private fun convert(): Path {
        val root = Files.createTempDirectory("fortlisa-wsee-models")
        Runtime.getRuntime().addShutdownHook(Thread { root.toFile().deleteRecursively() })
        val bbmodelDir = root.resolve("bbmodel").createDirectory()
        for (source in listOf(Path.of("assets", "models"), SpikeUnits.bbmodelDir)) {
            for (model in source.listDirectoryEntries().filter { it.extension == "bbmodel" }) {
                model.copyTo(bbmodelDir.resolve(model.name)) // a name in both sets would fail here, not shadow
            }
        }
        val outputDir = root.resolve("converted")
        WseeModelPack.load(bbmodelDir, outputDir)
        return outputDir
    }
}
