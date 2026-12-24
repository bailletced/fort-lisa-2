package fortlisa.apps.server.runner

import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.def.UnitDef

/** What the server shows around the units, called from the tick task only. Write-only, like a renderer. */
interface MatchRunnerListener {
    /** A new session replaced the previous one (after RenderDriver.reset()). */
    fun sessionStarted(definition: MatchDefinition)

    /** After RenderDriver.apply(output); [unitTypes] maps a unit's `type` to its definition. */
    fun ticked(output: TickOutput, unitTypes: Map<String, UnitDef>)

    /** A line for the players' chat, from ChatLines. */
    fun announce(chatLine: String)
}
