package fortlisa.apps.server

import fortlisa.apps.server.arena.ArenaGenerator
import fortlisa.apps.server.debug.NavDebugView
import fortlisa.apps.server.runner.MatchRunnerListener
import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.def.MatchDefinition
import net.minestom.server.coordinate.Pos
import net.minestom.server.instance.Instance
import org.slf4j.Logger
import org.slf4j.LoggerFactory

/** What the instance shows around the units: the arena of the session, the debug particles, the chat lines. */
class InstanceDisplay(private val instance: Instance, val navDebugView: NavDebugView) : MatchRunnerListener {
    private var arena: ArenaDef? = null

    /** Where a player appears: above the arena's red edge, looking across it; somewhere sensible before any arena. */
    @Volatile
    var spawnPosition: Pos = Pos(0.0, DEFAULT_SPAWN_Y, 0.0)
        private set

    /** A different arena replaces the blocks of the previous one (ADR 0009); the same arena is left as it is. */
    override fun sessionStarted(definition: MatchDefinition) {
        val next = definition.arena
        if (next == arena) return
        arena?.let { ArenaGenerator.clear(instance, it) }
        ArenaGenerator.generate(instance, next)
        arena = next
        navDebugView.show(next)
        spawnPosition = Pos(-SPAWN_BACK, next.floorY + SPAWN_HEIGHT, next.sizeZ / 2.0, FACING_PLUS_X, SPAWN_PITCH)
        instance.players.forEach { it.teleport(spawnPosition) }
    }

    override fun ticked(output: TickOutput, definition: MatchDefinition) {
        navDebugView.draw(output, definition)
    }

    override fun announce(message: String) {
        logger.info(message)
        instance.players.forEach { it.sendMessage(message) }
    }

    private companion object {
        val logger: Logger = LoggerFactory.getLogger(InstanceDisplay::class.java)
        const val DEFAULT_SPAWN_Y = 100.0
        const val SPAWN_BACK = 6.0
        const val SPAWN_HEIGHT = 14.0
        const val FACING_PLUS_X = -90f // engine.md §1: mcYaw = toDegrees(0) − 90 looks toward +X
        const val SPAWN_PITCH = 35f
    }
}
