package fortlisa.apps.server

import fortlisa.apps.server.command.BattleCommand
import fortlisa.apps.server.command.DebugCommand
import fortlisa.apps.server.command.ReplayCommand
import fortlisa.apps.server.command.ScenarioCommand
import fortlisa.apps.server.command.TraceCommand
import fortlisa.apps.server.debug.NavDebugView
import fortlisa.apps.server.render.PlaceholderRenderer
import fortlisa.apps.server.render.RenderDriver
import fortlisa.apps.server.render.UnitRenderer
import fortlisa.apps.server.runner.MatchRunner
import fortlisa.apps.server.runner.TraceFiles
import fortlisa.battle.application.reader.ContentCatalog
import fortlisa.battle.application.reader.ReplayReader
import net.minestom.server.ServerProcess
import net.minestom.server.entity.GameMode
import net.minestom.server.event.player.AsyncPlayerConfigurationEvent
import net.minestom.server.event.player.PlayerSpawnEvent
import net.minestom.server.instance.InstanceContainer
import net.minestom.server.instance.LightingChunk
import net.minestom.server.timer.TaskSchedule

/**
 * The J1 server on a Minestom process (architecture.md §Serveur): one instance holding the arena, the [MatchRunner]
 * scheduled every tick on it, and the player commands. Tests build it on the process of their `Env`.
 */
class FortLisaServer(
    process: ServerProcess,
    contentCatalog: ContentCatalog,
    engineVersion: String,
    replayReader: ReplayReader? = null,
    traceFiles: TraceFiles? = null,
    rendererFactory: (InstanceContainer) -> UnitRenderer = ::PlaceholderRenderer,
) {
    val instance: InstanceContainer = process.instance().createInstanceContainer()
    val matchRunner: MatchRunner
    private val instanceDisplay = InstanceDisplay(instance, NavDebugView(instance))

    init {
        instance.setChunkSupplier(::LightingChunk)
        matchRunner = MatchRunner(RenderDriver(rendererFactory(instance)), engineVersion, instanceDisplay)
        instance.scheduler().buildTask(matchRunner::tick).repeat(TaskSchedule.nextTick()).schedule()

        process.command().register(ScenarioCommand(contentCatalog, matchRunner))
        process.command().register(BattleCommand(matchRunner))
        process.command().register(ReplayCommand(contentCatalog, replayReader, matchRunner))
        process.command().register(TraceCommand(traceFiles, matchRunner))
        process.command().register(DebugCommand(instanceDisplay.navDebugView))

        process.eventHandler().addListener(AsyncPlayerConfigurationEvent::class.java) { event ->
            event.spawningInstance = instance
            event.player.respawnPoint = instanceDisplay.spawnPosition
        }
        process.eventHandler().addListener(PlayerSpawnEvent::class.java) { event ->
            event.player.gameMode = GameMode.CREATIVE
            event.player.isFlying = true
        }
    }
}
