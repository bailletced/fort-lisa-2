package fortlisa.battle.application.reader

import fortlisa.battle.domain.def.MatchDefinition

/** Implemented by battle:infra-content. */
interface ContentCatalog {
    /** Sorted. */
    fun scenarioIds(): List<String>

    /** Throws ContentException. */
    fun resolve(scenarioId: String): ResolvedScenario
}

data class ResolvedScenario(val definition: MatchDefinition, val fingerprints: Fingerprints)

data class Fingerprints(val arenaSha256: String, val scenarioSha256: String, val contentSha256: String)

class ContentException(val file: String, val key: String?, message: String) : RuntimeException(message)
