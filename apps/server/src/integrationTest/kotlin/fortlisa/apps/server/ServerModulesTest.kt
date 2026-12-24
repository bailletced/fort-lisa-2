package fortlisa.apps.server

import fortlisa.apps.server.runner.JsonlTraceFiles
import fortlisa.apps.server.runner.TraceFiles
import fortlisa.battle.application.reader.ContentCatalog
import fortlisa.battle.application.reader.ReplayReader
import fortlisa.battle.domain.def.UnitDef
import fortlisa.battle.infra.content.YamlContentCatalog
import fortlisa.battle.infra.trace.JsonReplayReader
import net.minestom.server.ServerProcess
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import org.junit.jupiter.api.Test
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import java.nio.file.Path
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * ADR 0022: Koin resolves at run time, so a missing or mistyped definition of the modules of `main` must fail here
 * rather than at `make server`. Only the process is replaced, by the one of the `Env`.
 */
@EnvTest
internal class ServerModulesTest {
    @Test
    fun `serverModule and localServerModule resolve the server and the local adapters`(env: Env) {
        val envProcess = module { single<ServerProcess> { env.process() } }
        val koin = koinApplication {
            modules(serverModule(), localServerModule(Path.of("data"), engineVersion = "test"), envProcess)
        }.koin

        val server = koin.get<FortLisaServer>()

        assertSame(koin.get(), server.matchRunner)
        assertIs<YamlContentCatalog>(koin.get<ContentCatalog>())
        assertIs<JsonReplayReader>(koin.get<ReplayReader>())
        assertIs<JsonlTraceFiles>(koin.get<TraceFiles>())
        val hasModel = koin.get<(UnitDef) -> Boolean>(HAS_MODEL_QUALIFIER)
        val unitDefs = koin.get<ContentCatalog>().resolve("mixed-20v20").definition.unitTypes
        assertTrue(unitDefs.all(hasModel), "assets/models holds the model of every unit of mixed-20v20")
    }
}
