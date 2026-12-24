package fortlisa.apps.server

import fortlisa.apps.server.runner.JsonlTraceFiles
import fortlisa.apps.server.runner.TraceFiles
import fortlisa.battle.application.reader.ContentCatalog
import fortlisa.battle.application.reader.ReplayReader
import fortlisa.battle.domain.def.UnitDef
import fortlisa.battle.infra.content.YamlContentCatalog
import fortlisa.battle.infra.trace.JsonReplayReader
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import org.junit.jupiter.api.Test
import org.koin.dsl.koinApplication
import java.nio.file.Path
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * ADR 0022: Koin resolves at run time, so a missing or mistyped definition of the modules of `main` must fail here
 * rather than at `make server`. The process of the `Env` stands for the one of `MinecraftServer.init`.
 */
@EnvTest
internal class ServerModulesTest {
    @Test
    fun `serverModule and localServerModule resolve the server and the local adapters`(env: Env) {
        val localServer = localServerModule(env.process(), Path.of("data"), engineVersion = "test")
        val koin = koinApplication { modules(serverModule(), localServer) }.koin

        val server = koin.get<FortLisaServer>()

        assertSame(koin.get(), server.matchRunner)
        assertIs<YamlContentCatalog>(koin.get<ContentCatalog>())
        assertIs<JsonReplayReader>(koin.get<ReplayReader>())
        assertIs<JsonlTraceFiles>(koin.get<TraceFiles>())
        assertEquals("test", koin.get<String>(ENGINE_VERSION_QUALIFIER))
        // assets/models holds troll.bbmodel, and no model of that made-up name.
        val hasModel = koin.get<(UnitDef) -> Boolean>(HAS_MODEL_QUALIFIER)
        val unitTypes = koin.get<ContentCatalog>().resolve("pikemen-vs-troll").definition.unitTypes
        val troll = unitTypes.single { it.id == "troll" }
        assertTrue(hasModel(troll))
        assertFalse(hasModel(troll.copy(model = "no-such-model")))
    }
}
