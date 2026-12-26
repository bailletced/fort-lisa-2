package fortlisa.apps.server.chat

import fortlisa.battle.application.reader.ContentException
import fortlisa.battle.application.usecase.Verdict
import fortlisa.battle.domain.api.MatchResult
import fortlisa.battle.domain.hash.StateHash

/**
 * Every line the server writes to the chat, from the commands and from the tick task, in the CLI's formats where one
 * exists (docs/tooling.md §CLI, §Serveur « Sortie du chat »).
 */
object ChatLines {
    const val NO_SCENARIO = "ERROR no scenario loaded: /scenario load <id>"
    const val START_DURING_REPLAY = "ERROR a replay is playing: its own commands start the battle"
    const val BATTLE_STARTING = "battle starting"
    const val TRACE_AFTER_END = "TRACE not recorded: the battle has ended"
    const val NO_TRACE = "no trace active"
    const val DEBUG_NAV_ON = "debug nav on"
    const val DEBUG_NAV_OFF = "debug nav off"

    // The answer of a player command typed without the arguments it needs.
    const val USAGE_SCENARIO = "usage: /scenario load <id>"
    const val USAGE_BATTLE = "usage: /battle start|reset"
    const val USAGE_REPLAY = "usage: /replay play <file>"
    const val USAGE_TRACE = "usage: /trace record on|off"
    const val USAGE_DEBUG = "usage: /debug nav"

    /** Sent to each player who enters a siege. */
    val SIEGE_HELP = listOf(
        "Keep the banner standing. You fight, and you command.",
        "Left click strikes, right click (or F) is a shockwave. Keys 2, 3, 4: rally, stand, assault.",
        "Take the bell (key 9) and right click to start.",
    )

    /** The same, when the siege starts with an escort (engine.md §12). */
    val DWELLING_HELP = listOf(
        "Follow the fire to the hearth, then keep it burning. It waits for you, and stops before an enemy.",
        "Left click strikes: keep striking, the last blow of a chain throws. Right click, or F, sends a wave of fire.",
        "F also uses what is within reach, as told above your items. Keys 2, 3, 4: rally, stand, assault.",
        "Those in a pale veil, with a band of blue light for eyes, want the fire alone: stop them first.",
        "Take the bell (key 9) and right click to start.",
    )

    /** `ERROR <file>: <message>`: the loader's message already starts with the file and the key. */
    fun error(error: ContentException): String = "ERROR ${error.message}"

    /** `ERROR <subject>: <message>`, for what the server refuses itself: an unknown arena block, a trace given up. */
    fun error(subject: String, message: String?): String = "ERROR $subject: $message"

    fun loading(scenarioId: String): String = "loading $scenarioId"

    fun resetting(scenarioId: String): String = "resetting $scenarioId"

    fun replaying(location: String, scenarioId: String, seed: Long): String =
        "replaying $location ($scenarioId, seed $seed)"

    fun fingerprintMismatch(which: String): String = "FINGERPRINT_MISMATCH $which"

    /** `cli verify`'s warning: the replay is played anyway. */
    fun engineVersionDiffers(recorded: String, running: String): String = "WARN engineVersion=$recorded→$running"

    fun scenario(scenarioId: String, seed: Long, replaying: Boolean): String =
        "SCENARIO $scenarioId seed=$seed" + if (replaying) " (replay)" else ""

    fun trace(location: String, stopped: Boolean = false): String =
        if (stopped) "TRACE stopped $location" else "TRACE $location"

    /** A null winner is a draw. */
    fun result(result: MatchResult, stateHash: Long): String {
        val winner = result.winner?.name?.lowercase() ?: "draw"
        val reason = result.reason.name.lowercase()
        return "RESULT winner=$winner reason=$reason tick=${result.endTick} hash=${StateHash.toHex(stateHash)}"
    }

    /**
     * The verdict VerdictAccumulator decides during `/replay play`. The fingerprints and the engine version are
     * checked by ReplayCommand before the replay is played, so those verdicts never reach this function.
     */
    fun verdict(verdict: Verdict, tick: Int, stateHash: Long): String = when (verdict) {
        is Verdict.Ok -> "REPLAY OK tick=$tick hash=${StateHash.toHex(stateHash)}"

        is Verdict.Diverged -> "DIVERGED tick=${verdict.tick} expected=${StateHash.toHex(verdict.expected)} " +
            "actual=${StateHash.toHex(verdict.actual)}"

        is Verdict.FingerprintMismatch, is Verdict.EngineVersionDiffers ->
            error("VerdictAccumulator does not build $verdict")
    }
}
