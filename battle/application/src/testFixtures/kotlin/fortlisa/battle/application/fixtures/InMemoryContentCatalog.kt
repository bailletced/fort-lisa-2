package fortlisa.battle.application.fixtures

import fortlisa.battle.application.reader.ContentCatalog
import fortlisa.battle.application.reader.ContentException
import fortlisa.battle.application.reader.ResolvedScenario

/** Fake of ContentCatalog: resolves the given scenarios by their id, any other id like a missing file. */
class InMemoryContentCatalog(scenarios: List<ResolvedScenario>) : ContentCatalog {
    constructor(vararg scenarios: ResolvedScenario) : this(scenarios.toList())

    private val byId: Map<String, ResolvedScenario> = scenarios.associateBy { it.definition.scenario.id }

    init {
        require(byId.size == scenarios.size) { "two scenarios share an id" }
    }

    override fun scenarioIds(): List<String> = byId.keys.sorted()

    override fun resolve(scenarioId: String): ResolvedScenario =
        byId[scenarioId] ?: throw ContentException("scenarios/$scenarioId.yaml", null, "unknown scenario '$scenarioId'")
}
