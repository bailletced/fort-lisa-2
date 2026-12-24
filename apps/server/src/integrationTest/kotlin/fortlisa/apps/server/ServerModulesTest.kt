package fortlisa.apps.server

import fortlisa.apps.server.runner.JsonlTraceFiles
import fortlisa.apps.server.runner.TraceFiles
import fortlisa.battle.application.reader.ContentCatalog
import fortlisa.battle.application.reader.ReplayReader
import fortlisa.battle.domain.def.UnitDef
import fortlisa.battle.infra.trace.JsonReplayReader
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.koin.dsl.koinApplication
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * ADR 0022: Koin resolves at run time, so a missing or mistyped definition of the modules of `main` must fail here
 * rather than at `make server`. The process of the `Env` stands for the one of `MinecraftServer.init`.
 */
@EnvTest
internal class ServerModulesTest {
    @Test
    fun `serverModule and localServerModule resolve the server and the local adapters`(env: Env, @TempDir dir: Path) {
        // A data root whose only scenario exists nowhere else: a catalog that ignored dataRoot would not find it.
        val dataRoot = dir.resolve("data")
        for (folder in listOf("units", "arenas")) {
            Path.of("data", folder).toFile().copyRecursively(dataRoot.resolve(folder).toFile())
        }
        val scenario = Path.of("data/scenarios/pikemen-vs-troll.yaml").readText()
            .replace("id: pikemen-vs-troll", "id: $SCENARIO")
        dataRoot.resolve("scenarios").createDirectories().resolve("$SCENARIO.yaml").writeText(scenario)
        val modelsDir = Path.of("assets", "models")
        val localServer = localServerModule(env.process(), dataRoot, modelsDir, engineVersion = "test")
        val koin = koinApplication {
            allowOverride(false)
            modules(serverModule(), localServer)
        }.koin

        koin.get<FortLisaServer>()

        assertIs<JsonReplayReader>(koin.get<ReplayReader>())
        assertIs<JsonlTraceFiles>(koin.get<TraceFiles>())
        assertEquals("test", koin.get<String>(ENGINE_VERSION_QUALIFIER))
        val unitTypes = koin.get<ContentCatalog>().resolve(SCENARIO).definition.unitTypes
        // assets/models holds troll.bbmodel, and no model of that made-up name.
        val hasModel = koin.get<(UnitDef) -> Boolean>(HAS_MODEL_QUALIFIER)
        val troll = unitTypes.single { it.id == "troll" }
        assertTrue(hasModel(troll))
        assertFalse(hasModel(troll.copy(model = "no-such-model")))
    }

    private companion object {
        const val SCENARIO = "wiring-only"
    }
}
