package fortlisa.battle.domain.api

import fortlisa.battle.domain.core.DebugCollector

/** Collects the traces of one tick; Match turns them into the tick's DebugInfo, then clears them. */
internal class RecordingDebugCollector : DebugCollector {
    private val decisions = ArrayList<DecisionTrace>()
    private val steering = ArrayList<SteeringTrace>()

    override fun decision(trace: DecisionTrace) {
        decisions += trace
    }

    override fun steering(trace: SteeringTrace) {
        steering += trace
    }

    fun drain(): DebugInfo = DebugInfo(decisions.toList(), steering.toList()).also {
        decisions.clear()
        steering.clear()
    }
}
