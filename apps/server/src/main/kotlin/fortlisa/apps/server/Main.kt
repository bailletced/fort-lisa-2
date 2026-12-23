package fortlisa.apps.server

import fortlisa.apps.server.render.wsee.WseeModelPack
import fortlisa.apps.server.runner.JsonlTraceFiles
import fortlisa.apps.server.runner.SessionPlan
import fortlisa.battle.infra.content.YamlContentCatalog
import fortlisa.battle.infra.trace.JsonReplayReader
import net.minestom.server.Auth
import net.minestom.server.MinecraftServer
import org.slf4j.LoggerFactory
import java.nio.file.Path
import java.time.Clock
import kotlin.io.path.isRegularFile

/**
 * `./gradlew :apps:server:run` (`make server`): the local offline server (docs/tooling.md §Tâches Gradle). System
 * properties: `fortlisa.data` (data root, default `data`, docs/data-formats.md §Règles communes), `fortlisa.models`
 * (`.bbmodel` directory, default `assets/models`), `fortlisa.port` (default 25565), `fortlisa.version` (engine version
 * recorded in traces and replays, set by Gradle from gradle.properties), `fortlisa.scenario` (loaded at startup,
 * default `mixed-20v20`, so that a player lands in front of an arena), `requireModels` (read by the content loader).
 */
fun main() {
    val minecraftServer = MinecraftServer.init(Auth.Offline())
    val modelsDir = Path.of(System.getProperty("fortlisa.models", "assets/models"))
    // ADR 0015 §Conséquences: the models are converted once, at startup; the client needs the resource pack.
    WseeModelPack.load(modelsDir, WSEE_DIR)
    LoggerFactory.getLogger("fortlisa.apps.server").info(
        "WSEE resource pack in {}: see docs/tooling.md §Serveur to load it in the client",
        WSEE_DIR.resolve("resourcepack").toAbsolutePath(),
    )
    val contentCatalog = YamlContentCatalog(Path.of(System.getProperty("fortlisa.data", "data")))
    val server = FortLisaServer(
        process = MinecraftServer.process(),
        contentCatalog = contentCatalog,
        engineVersion = System.getProperty("fortlisa.version", "dev"),
        replayReader = JsonReplayReader(),
        traceFiles = JsonlTraceFiles(Path.of("run", "traces"), Clock.systemDefaultZone()),
        hasModel = { unitDef -> modelsDir.resolve("${unitDef.model}.bbmodel").isRegularFile() },
    )
    val startup = contentCatalog.resolve(System.getProperty("fortlisa.scenario", "mixed-20v20"))
    server.matchRunner.replaceSession(SessionPlan(startup, startup.definition.scenario.seed))
    minecraftServer.start("0.0.0.0", System.getProperty("fortlisa.port", "25565").toInt())
}

private val WSEE_DIR: Path = Path.of("run", "wsee")
