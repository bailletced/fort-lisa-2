package fortlisa.battle.application.usecase

import fortlisa.battle.application.replay.RecordedCommand
import fortlisa.battle.application.replay.Replay
import fortlisa.battle.application.replay.ReplayFormat
import fortlisa.battle.application.session.MatchSession
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.StartBattle
import fortlisa.battle.domain.api.TickOutput

/**
 * Plays a replay on a fresh session: a command recorded at tick t is submitted just before the step() producing
 * tick t (engine.md §2). The commands must be playable as ReplayFormat defines it (sorted, known types, a reachable
 * StartBattle); otherwise IllegalArgumentException (contracts.md C5). ReplayBattle, VerifyReplay and the server use it.
 */
class ReplayPlayback(replay: Replay, private val session: MatchSession) {
    private val commands: List<RecordedCommand> = replay.commands
    private var next = 0

    init {
        ReplayFormat.problemOf(commands)?.let { throw IllegalArgumentException("${it.key}: ${it.message}") }
    }

    val ended: Boolean get() = session.match.phase == MatchPhase.ENDED

    /** Submits the commands of the next tick, then steps the session. */
    fun step(): TickOutput {
        val tick = session.match.tick + 1
        while (next < commands.size && commands[next].tick == tick) {
            session.submit(StartBattle(commands[next].playerId)) // the only type ReplayFormat accepts
            next += 1
        }
        return session.step()
    }
}
