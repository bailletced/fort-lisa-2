package fortlisa.apps.server

import fortlisa.apps.server.runner.TraceFiles
import fortlisa.battle.application.reader.ContentCatalog
import fortlisa.battle.application.reader.ReplayReader
import fortlisa.battle.domain.def.UnitDef
import fortlisa.battle.infra.content.YamlContentCatalog
import fortlisa.battle.infra.trace.JsonReplayReader
import net.minestom.server.ServerProcess
import net.minestom.server.coordinate.Pos
import net.minestom.server.entity.Player
import net.minestom.server.network.packet.server.play.SystemChatPacket
import net.minestom.testing.Env
import net.minestom.testing.TestConnection
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import java.nio.file.Path
import java.time.Duration

/**
 * A FortLisaServer on the process of an `Env`, with one connected in-process player (ADR 0007) who types the
 * commands and reads the chat, as a client would. The server's own tick task runs on [tick]: tests never step the
 * session themselves.
 */
internal class ServerHarness(
    private val env: Env,
    traceFiles: TraceFiles = RecordingTraceFiles(),
    hasModel: (UnitDef) -> Boolean = { false },
    val contentCatalog: ContentCatalog = YamlContentCatalog(Path.of("data")),
) {
    /** The server of `main` (serverModule), on the process of [env] and with the given ports. */
    val server: FortLisaServer = koinApplication {
        // Mirrors localServerModule, with the values of the test.
        val testPorts = module {
            single<ServerProcess> { env.process() }
            single<ContentCatalog> { contentCatalog }
            single<ReplayReader> { JsonReplayReader() }
            single<TraceFiles> { traceFiles }
            single(ENGINE_VERSION_QUALIFIER) { ENGINE_VERSION }
            single(HAS_MODEL_QUALIFIER) { hasModel }
        }
        allowOverride(false)
        modules(serverModule(), testPorts)
    }.koin.get()
    val connection: TestConnection = env.createConnection()
    val player: Player = connection.connect(server.instance, Pos(0.0, SPAWN_Y, 0.0))
    private var chat = connection.trackIncoming(SystemChatPacket::class.java)
    private val receivedLines = mutableListOf<String>()

    /**
     * The player runs each command, as the server does when the client sends it. Minestom's chat listener keeps the
     * CommandManager of the first process of the JVM in a static field, so a command packet would reach the server of
     * an earlier test: the commands go to this process's CommandManager, with the player as sender.
     */
    fun type(vararg commands: String) {
        for (command in commands) env.process().command().execute(player, command)
    }

    /**
     * Server ticks. The player answers every keep-alive, as a client does: otherwise Minestom kicks it after 15 s of
     * wall-clock time, which a long battle exceeds.
     */
    fun tick(times: Int = 1) {
        repeat(times) {
            player.refreshAnswerKeepAlive(true)
            env.tick()
        }
    }

    /** Ticks until [done]; fails after [timeout] of wall-clock time, showing the chat. */
    fun tickUntil(timeout: Duration = Duration.ofMinutes(TIMEOUT_MINUTES), done: () -> Boolean) {
        val deadline = System.nanoTime() + timeout.toNanos()
        while (!done()) {
            check(System.nanoTime() < deadline) { "timed out after $timeout; chat: ${chatLines()}" }
            tick()
        }
    }

    /** Every chat line the player received, in order. A collector stops tracking once collected: a new one goes on. */
    fun chatLines(): List<String> {
        receivedLines += chat.collect().map(::textOf)
        chat = connection.trackIncoming(SystemChatPacket::class.java)
        return receivedLines.toList()
    }

    /**
     * The text of a chat packet, read from its record form (`content='…', children=…`): reading the Adventure
     * component would need Adventure on the test classpath, which docs/tooling.md §Dépendances autorisées lacks.
     */
    private fun textOf(packet: SystemChatPacket): String =
        checkNotNull(CONTENT.find(packet.toString())) { "no text in $packet" }.groupValues[1]

    companion object {
        const val ENGINE_VERSION = "0.1.0" // the version the goldens were recorded with: no engineVersion warning
        private const val SPAWN_Y = 100.0
        private const val TIMEOUT_MINUTES = 2L
        private val CONTENT = Regex("""content='(.*?)', children=""", RegexOption.DOT_MATCHES_ALL)
    }
}
