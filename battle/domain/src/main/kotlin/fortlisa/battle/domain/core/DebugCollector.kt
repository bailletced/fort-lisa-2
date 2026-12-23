package fortlisa.battle.domain.core

import fortlisa.battle.domain.api.DecisionTrace
import fortlisa.battle.domain.api.SteeringTrace

interface DebugCollector {
    fun decision(trace: DecisionTrace)

    fun steering(trace: SteeringTrace)
}
