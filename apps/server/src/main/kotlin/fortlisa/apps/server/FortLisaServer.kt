package fortlisa.apps.server

import fortlisa.apps.server.render.wsee.WseeRenderer
import fortlisa.apps.server.runner.MatchRunner
import net.minestom.server.ServerProcess
import net.minestom.server.command.builder.Command
import net.minestom.server.entity.GameMode
import net.minestom.server.entity.Player
import net.minestom.server.event.player.AsyncPlayerConfigurationEvent
import net.minestom.server.event.player.PlayerDisconnectEvent
import net.minestom.server.event.player.PlayerSpawnEvent
import net.minestom.server.instance.InstanceContainer
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * The J1 server on a Minestom process (architecture.md §Serveur): one instance holding the arena, the player commands,
 * and one task scheduled every tick on the instance that registers the arriving and leaving viewers, then runs the
 * [MatchRunner]. Its parts are built by serverModule (ADR 0022); tests build it on the process of their `Env`.
 */
class FortLisaServer(
    process: ServerProcess,
    val instance: InstanceContainer,
    val matchRunner: MatchRunner,
    /** WSEE bones are not auto-viewable: each arriving player is registered with it, each leaving one removed. */
    private val wseeRenderer: WseeRenderer,
    arenaStage: ArenaStage,
    commands: List<Command>,
) {
    /** Join and disconnect listeners leave these for the tick task: WseeRenderer is not thread-safe (ADR 0015). */
    private val viewerRequests = ConcurrentLinkedQueue<ViewerRequest>()

    init {
        scheduleTick()
        for (command in commands) process.command().register(command)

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

    /**
     * Each tick schedules the next one before its work: Minestom reports an exception but drops the task that threw,
     * and a repeated task would then freeze every battle until a restart.
     */
    private fun scheduleTick() {
        instance.scheduler().scheduleNextTick {
            scheduleTick()
            tick()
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
