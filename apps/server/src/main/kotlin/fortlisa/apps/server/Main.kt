package fortlisa.apps.server

import fortlisa.apps.server.runner.SessionPlan
import fortlisa.battle.infra.content.YamlContentCatalog
import net.minestom.server.Auth
import net.minestom.server.MinecraftServer
import java.nio.file.Path

/**
 * `./gradlew :apps:server:run`: the local offline server (docs/tooling.md §Tâches Gradle). System properties:
 * `fortlisa.data` (data root, default `data`, docs/data-formats.md §Règles communes), `fortlisa.port` (default 25565),
 * `fortlisa.version` (engine version recorded in traces and replays, set by Gradle from gradle.properties),
 * `fortlisa.scenario` (scenario loaded at startup, default `mixed-20v20`, so that a player lands in front of an arena),
 * `requireModels` (read by the content loader).
 */
fun main() {
    val minecraftServer = MinecraftServer.init(Auth.Offline())
    // The JSONL TraceSink and JSON ReplayReader of battle:infra-trace are not wired yet: /trace and /replay say so.
    val contentCatalog = YamlContentCatalog(Path.of(System.getProperty("fortlisa.data", "data")))
    val server = FortLisaServer(
        process = MinecraftServer.process(),
        contentCatalog = contentCatalog,
        engineVersion = System.getProperty("fortlisa.version", "dev"),
    )
    val startup = contentCatalog.resolve(System.getProperty("fortlisa.scenario", "mixed-20v20"))
    server.matchRunner.replaceSession(SessionPlan(startup, startup.definition.scenario.seed))
    minecraftServer.start("0.0.0.0", System.getProperty("fortlisa.port", "25565").toInt())
}
