package fortlisa.apps.server

import fortlisa.battle.application.reader.ContentException
import fortlisa.battle.application.usecase.Verdict
import fortlisa.battle.domain.api.MatchResult

/** The lines the server writes to the chat, in the CLI's formats where one exists (docs/tooling.md §CLI). */
internal object ChatLines {
    const val NO_SCENARIO = "ERROR no scenario loaded: /scenario load <id>"

    /** `ERROR <file>: <message>`: the loader's message already starts with the file and the key. */
    fun error(error: ContentException): String = "ERROR ${error.message}"

    /** A null winner is a draw. */
    fun result(result: MatchResult, stateHash: Long): String {
        val winner = result.winner?.name?.lowercase() ?: "draw"
        val reason = result.reason.name.lowercase()
        return "RESULT winner=$winner reason=$reason tick=${result.endTick} hash=${hex(stateHash)}"
    }

    /** The verdict of `/replay play`, decided after the fingerprints (VerdictAccumulator). */
    fun verdict(verdict: Verdict, tick: Int, stateHash: Long): String = when (verdict) {
        is Verdict.Diverged ->
            "DIVERGED tick=${verdict.tick} expected=${hex(verdict.expected)} actual=${hex(verdict.actual)}"

        else -> "REPLAY OK tick=$tick hash=${hex(stateHash)}"
    }

    /** engine.md §3.4, text form: 16 lowercase hexadecimal digits, unsigned, zero-padded. */
    fun hex(hash: Long): String = "%016x".format(hash)
}
