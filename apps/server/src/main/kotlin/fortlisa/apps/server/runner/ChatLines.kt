package fortlisa.apps.server.runner

import fortlisa.battle.application.reader.ContentException
import fortlisa.battle.application.usecase.Verdict
import fortlisa.battle.domain.api.MatchResult

/**
 * Every line the server writes to the chat, from the commands and from the tick task, in the CLI's formats where one
 * exists (docs/tooling.md §CLI: `ERROR`, `RESULT`, `DIVERGED`, `FINGERPRINT_MISMATCH`).
 */
object ChatLines {
    const val NO_SCENARIO = "ERROR no scenario loaded: /scenario load <id>"
    const val START_DURING_REPLAY = "ERROR a replay is playing: its own commands start the battle"
    const val BATTLE_STARTING = "battle starting"
    const val TRACE_AFTER_END = "TRACE not recorded: the battle has ended"
    const val NO_TRACE = "no trace active"

    /** `ERROR <file>: <message>`: the loader's message already starts with the file and the key. */
    fun error(error: ContentException): String = "ERROR ${error.message}"

    /** An argument the server refuses, such as an arena block Minecraft does not know. */
    fun error(subject: String, message: String?): String = "ERROR $subject: $message"

    fun loading(scenarioId: String): String = "loading $scenarioId"

    fun resetting(scenarioId: String): String = "resetting $scenarioId"

    fun replaying(location: String, scenarioId: String, seed: Long): String =
        "replaying $location ($scenarioId, seed $seed)"

    fun debugNav(enabled: Boolean): String = "debug nav " + if (enabled) "on" else "off"

    fun scenario(plan: SessionPlan): String =
        "SCENARIO ${plan.scenarioId} seed=${plan.seed}" + if (plan.replay != null) " (replay)" else ""

    fun traceStarted(location: String): String = "TRACE $location"

    fun traceStopped(location: String): String = "TRACE stopped $location"

    /** A null winner is a draw. */
    fun result(result: MatchResult, stateHash: Long): String {
        val winner = result.winner?.name?.lowercase() ?: "draw"
        val reason = result.reason.name.lowercase()
        return "RESULT winner=$winner reason=$reason tick=${result.endTick} hash=${hex(stateHash)}"
    }

    /**
     * The verdict of `/replay play`, as `cli verify` prints it: the fingerprint check comes first (ReplayCommand), then
     * VerdictAccumulator decides tick by tick. The engine-version warning is not checked by the server.
     */
    fun verdict(verdict: Verdict, tick: Int, stateHash: Long): String = when (verdict) {
        is Verdict.Ok -> "REPLAY OK tick=$tick hash=${hex(stateHash)}"

        is Verdict.Diverged ->
            "DIVERGED tick=${verdict.tick} expected=${hex(verdict.expected)} actual=${hex(verdict.actual)}"

        is Verdict.FingerprintMismatch -> "FINGERPRINT_MISMATCH ${verdict.which}"

        is Verdict.EngineVersionDiffers ->
            "WARN engineVersion=${verdict.expected}→${verdict.actual} " +
                verdict(verdict.then, tick, stateHash)
    }
}

/** engine.md §3.4, text form of a state hash: 16 lowercase hexadecimal digits, unsigned, zero-padded. */
fun hex(hash: Long): String = "%016x".format(hash)
