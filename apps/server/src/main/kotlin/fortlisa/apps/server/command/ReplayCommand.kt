package fortlisa.apps.server.command

import fortlisa.apps.server.arena.ArenaGenerator
import fortlisa.apps.server.runner.ChatLines
import fortlisa.apps.server.runner.MatchRunner
import fortlisa.apps.server.runner.SessionPlan
import fortlisa.battle.application.reader.ContentCatalog
import fortlisa.battle.application.reader.ContentException
import fortlisa.battle.application.reader.ReplayReader
import fortlisa.battle.application.usecase.fingerprintMismatch
import net.minestom.server.command.builder.Command
import net.minestom.server.command.builder.arguments.ArgumentType

/**
 * `/replay play <file>`: a new session from the replay, whose commands are submitted at their tick and whose expected
 * hashes are compared, `DIVERGED tick=…` going to the chat (architecture.md §Serveur). As `cli verify` does
 * (data-formats.md §Replay), a replay recorded on other content is refused with `FINGERPRINT_MISMATCH <which>`. The
 * reader refuses a replay that ReplayFormat cannot play, with a ContentException.
 */
class ReplayCommand(contentCatalog: ContentCatalog, replayReader: ReplayReader, matchRunner: MatchRunner) :
    Command("replay") {
    init {
        val file = ArgumentType.Word("file")
        addSyntax({ sender, context ->
            val location = context.get(file)
            val (replay, scenario) = try {
                val replay = replayReader.read(location)
                replay to contentCatalog.resolve(replay.scenarioId)
            } catch (error: ContentException) {
                return@addSyntax sender.sendMessage(ChatLines.error(error))
            }
            fingerprintMismatch(replay, scenario)?.let { mismatch ->
                return@addSyntax sender.sendMessage(ChatLines.verdict(mismatch, tick = 0, stateHash = 0L))
            }
            try {
                ArenaGenerator.check(scenario.definition.arena)
            } catch (error: IllegalArgumentException) {
                return@addSyntax sender.sendMessage(ChatLines.error(location, error.message))
            }
            matchRunner.replaceSession(SessionPlan(scenario, replay.seed, replay))
            sender.sendMessage(ChatLines.replaying(location, replay.scenarioId, replay.seed))
        }, ArgumentType.Literal("play"), file)
    }
}
