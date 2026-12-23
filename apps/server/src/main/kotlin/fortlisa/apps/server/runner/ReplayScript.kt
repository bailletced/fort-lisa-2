package fortlisa.apps.server.runner

import fortlisa.battle.application.replay.Expected
import fortlisa.battle.application.replay.RecordedCommand
import fortlisa.battle.application.replay.Replay
import fortlisa.battle.application.replay.ReplayFormat
import fortlisa.battle.domain.api.Command
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.StartBattle
import fortlisa.battle.domain.api.TickOutput

/**
 * `/replay play` (architecture.md §Serveur): the replay's commands, submitted at their tick (engine.md §2: a command
 * recorded at tick t is submitted just before the step() that produces tick t), and its expected hashes, compared as
 * VerifyReplay does (contracts.md C5). Only the first divergence is reported, as `DIVERGED tick=… expected=… actual=…`.
 * The commands must be playable as ReplayFormat defines it; otherwise IllegalArgumentException.
 */
class ReplayScript(replay: Replay) {
    private val commands: List<RecordedCommand> = replay.commands
    private var nextCommand = 0
    private val expected = replay.expected
    private val reachedHashes = mutableMapOf<Int, Long>()
    private var diverged = false

    init {
        // A replay that cannot be played fails when it is loaded, not mid-battle.
        ReplayFormat.problemOf(commands)?.let { throw IllegalArgumentException("${it.key}: ${it.message}") }
    }

    /** The commands to submit before the step() that produces [tick]. */
    fun commandsFor(tick: Int): List<Command> {
        val due = mutableListOf<Command>()
        while (nextCommand < commands.size && commands[nextCommand].tick <= tick) {
            due += StartBattle(commands[nextCommand].playerId) // the only type ReplayFormat accepts
            nextCommand += 1
        }
        return due
    }

    /** The chat lines this tick produces: the first divergence, and at the end the verdict. */
    fun check(output: TickOutput): List<String> {
        val expected = expected
        if (expected == null || diverged) return emptyList()
        if (output.tick in expected.hashes || output.tick == expected.endTick) {
            reachedHashes[output.tick] = output.stateHash
        }
        val expectedHash = expected.hashes[output.tick]
        val ended = output.phase == MatchPhase.ENDED
        return when {
            expectedHash != null && expectedHash != output.stateHash -> diverge(output.tick, expectedHash)

            // Still fighting at the expected end tick: the end can no longer match, no need to wait for it.
            output.tick == expected.endTick && !ended -> diverge(expected.endTick, expected.finalHash)

            ended -> endVerdict(expected, output)

            else -> emptyList()
        }
    }

    private fun endVerdict(expected: Expected, output: TickOutput): List<String> {
        val unreached = expected.hashes.keys.sorted().firstOrNull { it !in reachedHashes }
        return when {
            unreached != null -> diverge(unreached, expected.hashes.getValue(unreached))

            output.tick != expected.endTick || output.stateHash != expected.finalHash ->
                diverge(expected.endTick, expected.finalHash)

            else -> listOf("REPLAY OK tick=${output.tick} hash=${hex(output.stateHash)}")
        }
    }

    /** `actual` is the hash obtained at that tick, or 0 if the battle never reached it (VerifyReplay, C5). */
    private fun diverge(tick: Int, expectedHash: Long): List<String> {
        diverged = true
        val actual = reachedHashes[tick] ?: 0L
        return listOf("DIVERGED tick=$tick expected=${hex(expectedHash)} actual=${hex(actual)}")
    }
}

/** engine.md §3.4, text form: 16 lowercase hexadecimal digits, unsigned, zero-padded. */
internal fun hex(hash: Long): String = "%016x".format(hash)
