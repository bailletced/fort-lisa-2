package fortlisa.apps.server

import fortlisa.apps.server.arena.ArenaGenerator
import fortlisa.apps.server.render.wsee.WseeModelPack
import fortlisa.apps.server.runner.SessionPlan
import fortlisa.apps.server.siege.HeldWeaponPack
import fortlisa.battle.application.reader.ContentCatalog
import net.minestom.server.Auth
import net.minestom.server.MinecraftServer
import org.koin.dsl.koinApplication
import org.slf4j.LoggerFactory
import java.nio.file.Path

/**
 * `make server` or `./gradlew :apps:server:run`: the local offline server on port 25565 (docs/tooling.md §Serveur).
 * Gradle sets the system properties: `fortlisa.version` (engine version recorded in traces and replays, from
 * gradle.properties), `requireModels`, and, from the Gradle properties of the same name when given, `fortlisa.data`
 * (data root, default `data`, docs/data-formats.md §Règles communes) and `fortlisa.scenario` (loaded at startup,
 * default `mixed-20v20`). The models come from `assets/models`, the directory the content loader checks.
 */
fun main() {
    val minecraftServer = MinecraftServer.init(Auth.Offline())
    // ADR 0015 §Conséquences: the models are converted once, at startup; the client needs the resource pack.
    WseeModelPack.load(MODELS_DIR, WSEE_DIR)
    HeldWeaponPack.write(HELD_DIR, WSEE_DIR.resolve("resourcepack"))
    LoggerFactory.getLogger("fortlisa.apps.server").info(
        "WSEE resource pack in <repository>/{}: see docs/tooling.md §Serveur to load it in the client",
        WSEE_DIR.resolve("resourcepack"),
    )
    // Composition root (ADR 0022): objects come from Koin here, by constructor injection everywhere else.
    val dataRoot = Path.of(System.getProperty("fortlisa.data", "data"))
    val engineVersion = System.getProperty("fortlisa.version", "dev")
    val localServer = localServerModule(MinecraftServer.process(), dataRoot, MODELS_DIR, engineVersion)
    val koin = koinApplication {
        allowOverride(false)
        modules(serverModule(), localServer)
    }.koin
    val server = koin.get<FortLisaServer>()
    val startup = koin.get<ContentCatalog>().resolve(System.getProperty("fortlisa.scenario", "mixed-20v20"))
    ArenaGenerator.check(startup.definition.arena)
    server.matchRunner.replaceSession(SessionPlan(startup, startup.definition.scenario.seed))
    minecraftServer.start("0.0.0.0", PORT)
}

/** The directory ModelValidator (battle:infra-content) checks the models in. */
private val MODELS_DIR: Path = Path.of("assets", "models")

/** The weapons in the hands of the players. */
private val HELD_DIR: Path = Path.of("assets", "held")
private val WSEE_DIR: Path = Path.of("run", "wsee")
private const val PORT = 25565
