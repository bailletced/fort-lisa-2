package fortlisa.apps.server

import fortlisa.apps.server.arena.ArenaGenerator
import fortlisa.apps.server.arena.Parapets
import fortlisa.apps.server.debug.NavDebugOverlay
import fortlisa.apps.server.runner.MatchRunnerListener
import fortlisa.apps.server.runner.SessionPlan
import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.def.UnitDef
import net.minestom.server.coordinate.Pos
import net.minestom.server.instance.Instance
import org.slf4j.Logger
import org.slf4j.LoggerFactory

/**
 * What the instance shows around the units: the arena of the session (generated when the arena changes), the debug
 * overlay, and the chat lines sent to every player in the instance.
 */
class ArenaStage(private val instance: Instance, private val navDebugOverlay: NavDebugOverlay) : MatchRunnerListener {
    private var arena: ArenaDef? = null
    private var hasParapets = false
    private var definition: MatchDefinition? = null
    private var raisedRuins = emptyList<String>()

    /** Where a player appears: above the arena's red edge, looking across it; somewhere sensible before any arena. */
    @Volatile
    var spawnPosition: Pos = Pos(0.0, DEFAULT_SPAWN_Y, 0.0)
        private set

    /** A different arena replaces the blocks of the previous one (ADR 0009); the same arena is left as it is. */
    override fun sessionStarted(plan: SessionPlan) {
        val definition = plan.resolvedScenario.definition
        val next = definition.arena
        this.definition = definition
        raisedRuins = emptyList()
        // A siege is played on foot.
        val needsParapets = definition.scenario.siege != null
        if (next == arena && needsParapets == hasParapets) return
        arena?.let {
            ArenaGenerator.clear(instance, it)
            Parapets.remove(instance, it)
        }
        ArenaGenerator.generate(instance, next)
        if (needsParapets) Parapets.raise(instance, next)
        arena = next
        hasParapets = needsParapets
        navDebugOverlay.show(next)
        // Players who join from now on appear in front of it; those already here fly where they are.
        spawnPosition = Pos(-SPAWN_BACK, next.floorY + SPAWN_HEIGHT, next.sizeZ / 2.0, FACING_PLUS_X, SPAWN_PITCH)
    }

    override fun ticked(output: TickOutput, unitTypes: Map<String, UnitDef>) {
        output.siege?.dwelling?.raisedRuins?.takeIf { it != raisedRuins }?.let(::raise)
        navDebugOverlay.draw(output, unitTypes)
    }

    /** The arena as the engine has it now (engine.md §12): the next session, finding another one, puts it back. */
    private fun raise(ruinIds: List<String>) {
        raisedRuins = ruinIds
        val built = definition ?: return
        val ruins = built.scenario.siege?.dwelling?.ruins.orEmpty().associateBy { it.id }
        val next = built.arena.copy(terrain = built.arena.terrain + ruinIds.flatMap { ruins.getValue(it).terrain })
        if (next == arena) return // it only brought defenders
        Parapets.remove(instance, arena ?: built.arena)
        ArenaGenerator.generate(instance, next)
        Parapets.raise(instance, next)
        arena = next
        navDebugOverlay.show(next)
    }

    override fun announce(chatLine: String) {
        logger.info(chatLine)
        instance.players.forEach { it.sendMessage(chatLine) }
    }

    private companion object {
        val logger: Logger = LoggerFactory.getLogger(ArenaStage::class.java)
        const val DEFAULT_SPAWN_Y = 100.0
        const val SPAWN_BACK = 6.0
        const val SPAWN_HEIGHT = 14.0
        const val FACING_PLUS_X = -90f // engine.md §1: mcYaw = toDegrees(0) − 90 looks toward +X
        const val SPAWN_PITCH = 35f
    }
}
