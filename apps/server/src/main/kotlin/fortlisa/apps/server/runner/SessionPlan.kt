package fortlisa.apps.server.runner

import fortlisa.battle.application.reader.ResolvedScenario
import fortlisa.battle.application.replay.Replay

/**
 * Everything a new MatchSession is made from: `/battle reset` builds a fresh session from the same plan. A plan
 * with a [replay] also submits the replay's commands at their tick and compares its expected hashes.
 */
data class SessionPlan(val resolvedScenario: ResolvedScenario, val seed: Long, val replay: Replay? = null) {
    val scenarioId: String get() = resolvedScenario.definition.scenario.id

    /** architecture.md §Serveur, `/battle reset`: the same definition and seed, as a plain session. */
    fun reset(): SessionPlan = copy(replay = null)

    /** The same scenario with other draws: a siege played again does not offer the same gifts. */
    fun again(): SessionPlan = copy(seed = seed + 1, replay = null)
}
