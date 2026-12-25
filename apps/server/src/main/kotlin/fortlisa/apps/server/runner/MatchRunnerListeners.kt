package fortlisa.apps.server.runner

import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.def.UnitDef

/** Several listeners as one, called in order: the arena first, since the others stand on it. */
class MatchRunnerListeners(private val listeners: List<MatchRunnerListener>) : MatchRunnerListener {
    override fun sessionStarted(plan: SessionPlan) = listeners.forEach { it.sessionStarted(plan) }

    override fun ticked(output: TickOutput, unitTypes: Map<String, UnitDef>) =
        listeners.forEach { it.ticked(output, unitTypes) }

    override fun announce(chatLine: String) = listeners.forEach { it.announce(chatLine) }
}
