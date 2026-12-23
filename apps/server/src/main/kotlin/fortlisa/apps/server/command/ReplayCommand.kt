package fortlisa.apps.server.command

import fortlisa.apps.server.runner.MatchRunner
import fortlisa.apps.server.runner.SessionPlan
import fortlisa.battle.application.reader.ContentCatalog
import fortlisa.battle.application.reader.ContentException
import fortlisa.battle.application.reader.ReplayReader
import net.minestom.server.command.builder.Command
import net.minestom.server.command.builder.arguments.ArgumentType

/**
 * `/replay play <file>`: a new session from the replay, whose commands are submitted at their tick and whose expected
 * hashes are compared, `DIVERGED tick=…` going to the chat (architecture.md §Serveur). Without a [replayReader]
 * (its JSON adapter is not wired yet) the command only says so.
 */
class ReplayCommand(contentCatalog: ContentCatalog, replayReader: ReplayReader?, matchRunner: MatchRunner) :
    Command("replay") {
    init {
        val file = ArgumentType.Word("file")
        addSyntax({ sender, context ->
            val location = context.get(file)
            if (replayReader == null) return@addSyntax sender.sendMessage("ERROR $location: $NO_REPLAY_READER")
            val plan = try {
                val replay = replayReader.read(location)
                SessionPlan(contentCatalog.resolve(replay.scenarioId), replay.seed, replay)
            } catch (error: ContentException) {
                return@addSyntax sender.sendMessage(errorLine(error))
            }
            try {
                matchRunner.replaceSession(plan)
            } catch (error: IllegalArgumentException) {
                return@addSyntax sender.sendMessage("ERROR $location: ${error.message}")
            }
            sender.sendMessage("replaying $location (${plan.scenarioId}, seed ${plan.seed})")
        }, ArgumentType.Literal("play"), file)
    }

    private companion object {
        const val NO_REPLAY_READER = "replays cannot be read yet (no ReplayReader is wired into the server)"
    }
}
