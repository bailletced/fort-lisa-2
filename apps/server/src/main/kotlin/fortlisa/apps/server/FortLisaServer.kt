package fortlisa.apps.server

import fortlisa.apps.server.command.BattleCommand
import fortlisa.apps.server.command.DebugCommand
import fortlisa.apps.server.command.ReplayCommand
import fortlisa.apps.server.command.ScenarioCommand
import fortlisa.apps.server.command.TraceCommand
import fortlisa.apps.server.debug.NavDebugOverlay
import fortlisa.apps.server.render.FallbackRenderer
import fortlisa.apps.server.render.PlaceholderRenderer
import fortlisa.apps.server.render.RenderDriver
import fortlisa.apps.server.render.wsee.WseeRenderer
import fortlisa.apps.server.runner.MatchRunner
import fortlisa.apps.server.runner.TraceFiles
import fortlisa.battle.application.reader.ContentCatalog
import fortlisa.battle.application.reader.ReplayReader
import fortlisa.battle.domain.def.UnitDef
import net.minestom.server.ServerProcess
import net.minestom.server.entity.GameMode
import net.minestom.server.entity.Player
import net.minestom.server.event.player.AsyncPlayerConfigurationEvent
import net.minestom.server.event.player.PlayerDisconnectEvent
import net.minestom.server.event.player.PlayerSpawnEvent
import net.minestom.server.instance.InstanceContainer
import net.minestom.server.instance.LightingChunk
import net.minestom.server.timer.TaskSchedule
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * The J1 server on a Minestom process (architecture.md §Serveur): one instance holding the arena, the player commands,
 * and one task scheduled every tick on the instance that registers the arriving and leaving viewers, then runs the
 * [MatchRunner]. Units whose model [hasModel] are shown by WSEE, the others by placeholders (FallbackRenderer).
 * Tests build it on the process of their `Env`.
 */
class FortLisaServer(
    process: ServerProcess,
    contentCatalog: ContentCatalog,
    engineVersion: String,
    replayReader: ReplayReader,
    traceFiles: TraceFiles,
    hasModel: (UnitDef) -> Boolean,
) {
    val instance: InstanceContainer = process.instance().createInstanceContainer()
    val matchRunner: MatchRunner

    /** WSEE bones are not auto-viewable: each arriving player is registered with it, each leaving one removed. */
    private val wseeRenderer = WseeRenderer(instance)

    /** Join and disconnect listeners leave these for the tick task: WseeRenderer is not thread-safe (ADR 0015). */
    private val viewerRequests = ConcurrentLinkedQueue<ViewerRequest>()

    init {
        instance.setChunkSupplier(::LightingChunk)
        val navDebugOverlay = NavDebugOverlay(instance)
        val arenaStage = ArenaStage(instance, navDebugOverlay)
        val renderer = FallbackRenderer(wseeRenderer, PlaceholderRenderer(instance), hasModel)
        matchRunner = MatchRunner(RenderDriver(renderer), engineVersion, traceFiles, arenaStage)
        instance.scheduler().buildTask(::tick).repeat(TaskSchedule.nextTick()).schedule()

        process.command().register(ScenarioCommand(contentCatalog, matchRunner))
        process.command().register(BattleCommand(matchRunner))
        process.command().register(ReplayCommand(contentCatalog, replayReader, matchRunner, engineVersion))
        process.command().register(TraceCommand(matchRunner))
        process.command().register(DebugCommand(navDebugOverlay))

        process.eventHandler().addListener(AsyncPlayerConfigurationEvent::class.java) { event ->
            event.spawningInstance = instance
            event.player.respawnPoint = arenaStage.spawnPosition
        }
        process.eventHandler().addListener(PlayerSpawnEvent::class.java) { event ->
            event.player.gameMode = GameMode.CREATIVE
            event.player.isFlying = true
            if (event.isFirstSpawn) viewerRequests.add(ViewerRequest(event.player, joined = true))
        }
        process.eventHandler().addListener(PlayerDisconnectEvent::class.java) { event ->
            viewerRequests.add(ViewerRequest(event.player, joined = false))
        }
    }

    private fun tick() {
        while (true) {
            val request = viewerRequests.poll() ?: break
            if (request.joined) wseeRenderer.addViewer(request.player) else wseeRenderer.removeViewer(request.player)
        }
        matchRunner.tick()
    }

    private class ViewerRequest(val player: Player, val joined: Boolean)
}
