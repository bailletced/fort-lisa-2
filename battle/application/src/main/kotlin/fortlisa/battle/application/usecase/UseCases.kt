package fortlisa.battle.application.usecase

import fortlisa.battle.application.port.TraceSink
import fortlisa.battle.application.reader.ContentCatalog
import fortlisa.battle.application.reader.Fingerprints
import fortlisa.battle.application.replay.Expected
import fortlisa.battle.application.replay.Replay
import fortlisa.battle.application.session.MatchSession
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.MatchResult
import fortlisa.battle.domain.api.StartBattle

/** Submits StartBattle(0) before the first step() (recorded at tick 0), then plays until ENDED. */
class RunBattle(private val catalog: ContentCatalog, private val engineVersion: String) {
    operator fun invoke(scenarioId: String, seedOverride: Long?, trace: TraceSink?, debug: Boolean): BattleReport {
        val scenario = catalog.resolve(scenarioId)
        val seed = seedOverride ?: scenario.definition.scenario.seed
        val session = MatchSession(scenario, seed, engineVersion, debug, trace)
        session.submit(StartBattle(playerId = 0))
        while (session.match.phase != MatchPhase.ENDED) session.step()
        return session.report()
    }
}

/** Plays the recorded commands of a replay on the current content, with its seed; fingerprints are not checked. */
class ReplayBattle(private val catalog: ContentCatalog, private val engineVersion: String) {
    operator fun invoke(replay: Replay, trace: TraceSink?, debug: Boolean): BattleReport {
        val session = MatchSession(catalog.resolve(replay.scenarioId), replay.seed, engineVersion, debug, trace)
        val playback = ReplayPlayback(replay, session)
        while (!playback.ended) playback.step()
        return session.report()
    }
}

/**
 * `expected == null` ⇒ IllegalArgumentException.
 * Fingerprints first, in the order arena, scenario, content (the first that differs is reported).
 * Then replays until ENDED: the first tick of `expected.hashes` not reached or different ⇒
 * Diverged(tick, expected, actual = 0 if not reached); otherwise, if endTick or finalHash differs ⇒
 * Diverged(expected.endTick, expected.finalHash, hash obtained at that tick, or 0 if it was not reached).
 * A different engineVersion wraps the verdict in EngineVersionDiffers (docs/data-formats.md §Replay).
 */
class VerifyReplay(private val catalog: ContentCatalog, private val engineVersion: String) {
    operator fun invoke(replay: Replay): Verdict {
        val expected = requireNotNull(replay.expected) { "replay of ${replay.scenarioId} has no expected outcome" }
        val verdict = verdict(replay, expected)
        if (replay.engineVersion == engineVersion) return verdict
        return Verdict.EngineVersionDiffers(expected = replay.engineVersion, actual = engineVersion, then = verdict)
    }

    /** The verdict of the KDoc above, before the engineVersion warning, in its order. */
    private fun verdict(replay: Replay, expected: Expected): Verdict {
        val scenario = catalog.resolve(replay.scenarioId)
        val mismatch = fingerprintMismatch(replay.fingerprints, scenario.fingerprints)
        if (mismatch != null) return mismatch

        val observedTicks = expected.hashes.keys + expected.endTick
        val observed = LinkedHashMap<Int, Long>()
        val session = MatchSession(scenario, replay.seed, engineVersion)
        val playback = ReplayPlayback(replay, session)
        while (!playback.ended) {
            val output = playback.step()
            if (output.tick in observedTicks) observed[output.tick] = output.stateHash
        }
        val firstMissed = expected.hashes.entries.sortedBy { it.key }.firstOrNull { (tick, hash) ->
            observed[tick] !=
                hash
        }
        val endTick = checkNotNull(session.match.result).endTick
        return when {
            firstMissed != null -> Verdict.Diverged(firstMissed.key, firstMissed.value, observed[firstMissed.key] ?: 0L)

            endTick != expected.endTick || observed[expected.endTick] != expected.finalHash ->
                Verdict.Diverged(expected.endTick, expected.finalHash, observed[expected.endTick] ?: 0L)

            else -> Verdict.Ok
        }
    }

    /** Arena, scenario, content: the first fingerprint that differs. */
    private fun fingerprintMismatch(recorded: Fingerprints, current: Fingerprints): Verdict? = when {
        recorded.arenaSha256 != current.arenaSha256 -> Verdict.FingerprintMismatch("arena")
        recorded.scenarioSha256 != current.scenarioSha256 -> Verdict.FingerprintMismatch("scenario")
        recorded.contentSha256 != current.contentSha256 -> Verdict.FingerprintMismatch("content")
        else -> null
    }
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

private fun MatchSession.report() =
    BattleReport(result = checkNotNull(match.result), finalHash = match.stateHash, replay = toReplay())
