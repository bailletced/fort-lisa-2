package fortlisa.apps.server

import fortlisa.apps.server.runner.JsonlTraceFiles
import fortlisa.apps.server.runner.SessionPlan
import fortlisa.battle.infra.content.YamlContentCatalog
import fortlisa.battle.infra.trace.JsonReplayReader
import net.minestom.server.Auth
import net.minestom.server.MinecraftServer
import java.nio.file.Path
import java.time.Clock

/**
 * `./gradlew :apps:server:run`: the local offline server (docs/tooling.md §Tâches Gradle). System properties:
 * `fortlisa.data` (data root, default `data`, docs/data-formats.md §Règles communes), `fortlisa.port` (default 25565),
 * `fortlisa.version` (engine version recorded in traces and replays, set by Gradle from gradle.properties),
 * `fortlisa.scenario` (scenario loaded at startup, default `mixed-20v20`, so that a player lands in front of an arena),
 * `requireModels` (read by the content loader).
 */
fun main() {
    val minecraftServer = MinecraftServer.init(Auth.Offline())
    val contentCatalog = YamlContentCatalog(Path.of(System.getProperty("fortlisa.data", "data")))
    val server = FortLisaServer(
        process = MinecraftServer.process(),
        contentCatalog = contentCatalog,
        engineVersion = System.getProperty("fortlisa.version", "dev"),
        replayReader = JsonReplayReader(),
        traceFiles = JsonlTraceFiles(Path.of("run", "traces"), Clock.systemDefaultZone()),
    )
    val startup = contentCatalog.resolve(System.getProperty("fortlisa.scenario", "mixed-20v20"))
    server.matchRunner.replaceSession(SessionPlan(startup, startup.definition.scenario.seed))
    minecraftServer.start("0.0.0.0", System.getProperty("fortlisa.port", "25565").toInt())
}
