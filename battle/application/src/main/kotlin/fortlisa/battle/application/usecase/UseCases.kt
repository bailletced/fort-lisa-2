package fortlisa.battle.application.usecase

import fortlisa.battle.application.port.TraceSink
import fortlisa.battle.application.reader.ContentCatalog
import fortlisa.battle.application.replay.Replay
import fortlisa.battle.domain.api.MatchResult

// contracts.md C5: signatures only, bodies belong to stream D.

/** Submits StartBattle(0) before the first step() (recorded at tick 0), then plays until ENDED. */
class RunBattle(catalog: ContentCatalog, engineVersion: String) {
    operator fun invoke(scenarioId: String, seedOverride: Long?, trace: TraceSink?, debug: Boolean): BattleReport =
        TODO(
            "stream D",
        )
}

class ReplayBattle(catalog: ContentCatalog, engineVersion: String) {
    operator fun invoke(replay: Replay, trace: TraceSink?, debug: Boolean): BattleReport = TODO("stream D")
}

/**
 * `expected == null` ⇒ IllegalArgumentException.
 * Fingerprints first, in the order arena, scenario, content (the first that differs is reported).
 * Then replays until ENDED: the first tick of `expected.hashes` not reached or different ⇒
 * Diverged(tick, expected, actual = 0 if not reached); otherwise, if endTick or finalHash differs ⇒
 * Diverged(expected.endTick, expected.finalHash, hash obtained at that tick, or 0 if it was not reached).
 */
class VerifyReplay(catalog: ContentCatalog, engineVersion: String) {
    operator fun invoke(replay: Replay): Verdict = TODO("stream D")
}

data class BattleReport(val result: MatchResult, val finalHash: Long, val replay: Replay)

sealed interface Verdict {
    data object Ok : Verdict

    /** which = "arena" | "scenario" | "content". */
    data class FingerprintMismatch(val which: String) : Verdict

    data class Diverged(val tick: Int, val expected: Long, val actual: Long) : Verdict

    /** A warning that wraps the actual verdict. */
    data class EngineVersionDiffers(val expected: String, val actual: String, val then: Verdict) : Verdict
}
