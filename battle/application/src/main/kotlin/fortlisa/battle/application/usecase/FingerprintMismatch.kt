package fortlisa.battle.application.usecase

import fortlisa.battle.application.reader.ResolvedScenario
import fortlisa.battle.application.replay.Replay

/**
 * The first fingerprint of [replay] that differs from the current content of [scenario], in the order arena,
 * scenario, content (contracts.md C5, data-formats.md §Replay "Vérification"); null if all match.
 */
fun fingerprintMismatch(replay: Replay, scenario: ResolvedScenario): Verdict.FingerprintMismatch? {
    val recorded = replay.fingerprints
    val current = scenario.fingerprints
    return when {
        recorded.arenaSha256 != current.arenaSha256 -> Verdict.FingerprintMismatch("arena")
        recorded.scenarioSha256 != current.scenarioSha256 -> Verdict.FingerprintMismatch("scenario")
        recorded.contentSha256 != current.contentSha256 -> Verdict.FingerprintMismatch("content")
        else -> null
    }
}
