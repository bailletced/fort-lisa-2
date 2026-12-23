package fortlisa.battle.application.usecase

import fortlisa.battle.application.replay.RecordedCommand
import fortlisa.battle.application.replay.Replay
import fortlisa.battle.application.session.MatchSession
import fortlisa.battle.application.session.START_BATTLE
import fortlisa.battle.domain.api.Command
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.StartBattle
import fortlisa.battle.domain.api.TickOutput

/**
 * Plays a replay on a fresh session: a command recorded at tick t is submitted just before the step() producing
 * tick t (engine.md §2).
 */
internal class ReplayPlayback(replay: Replay, private val session: MatchSession) {
    private val commands: List<RecordedCommand> = replay.commands.sortedBy { it.tick }
    private var next = 0

    val ended: Boolean get() = session.match.phase == MatchPhase.ENDED

    /** Submits the commands of the next tick, then steps the session. */
    fun step(): TickOutput {
        val tick = session.match.tick + 1
        while (next < commands.size && commands[next].tick <= tick) {
            session.submit(commandOf(commands[next]))
            next += 1
        }
        return session.step()
    }

    private fun commandOf(recorded: RecordedCommand): Command = when (recorded.type) {
        START_BATTLE -> StartBattle(recorded.playerId)
        else -> throw IllegalArgumentException("unknown command type '${recorded.type}' at tick ${recorded.tick}")
    }
}
