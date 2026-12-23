package fortlisa.apps.server.runner

import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.def.MatchDefinition

/** What the server shows around the units, called from the tick task only. Write-only, like a renderer. */
interface MatchRunnerListener {
    /** A new session replaced the previous one (after RenderDriver.reset()). */
    fun sessionStarted(definition: MatchDefinition)

    /** After RenderDriver.apply(output). */
    fun ticked(output: TickOutput, definition: MatchDefinition)

    /** A line for the players' chat. */
    fun announce(message: String)
}
