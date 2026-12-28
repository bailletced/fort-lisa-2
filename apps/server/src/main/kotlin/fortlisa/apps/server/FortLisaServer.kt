package fortlisa.apps.server

import fortlisa.apps.server.runner.MatchRunner
import net.minestom.server.ServerProcess
import net.minestom.server.command.builder.Command
import net.minestom.server.event.player.AsyncPlayerConfigurationEvent
import net.minestom.server.instance.InstanceContainer

/**
 * The J1 server on a Minestom process (architecture.md §Serveur): one instance holding the arena, the player commands,
 * and one task scheduled every tick on the instance that reads the [ServerPlayers], then runs the [MatchRunner]. Its
 * parts are built by serverModule (ADR 0022); tests build it on the process of their `Env`.
 */
class FortLisaServer(
    process: ServerProcess,
    val instance: InstanceContainer,
    val matchRunner: MatchRunner,
    private val serverPlayers: ServerPlayers,
    arenaStage: ArenaStage,
    commands: List<Command>,
) {
    init {
        scheduleTick()
        for (command in commands) process.command().register(command)
        process.eventHandler().addListener(AsyncPlayerConfigurationEvent::class.java) { event ->
            event.spawningInstance = instance
            event.player.respawnPoint = arenaStage.spawnPosition
        }
        serverPlayers.listenTo(process.eventHandler())
    }

    /**
     * Each tick schedules the next one before its work: Minestom reports an exception but drops the task that threw,
     * and a repeated task would then freeze every battle until a restart.
     */
    private fun scheduleTick() {
        instance.scheduler().scheduleNextTick {
            scheduleTick()
            serverPlayers.tick()
            matchRunner.tick()
        }
    }
}
