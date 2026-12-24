package fortlisa.apps.server.command

import fortlisa.apps.server.chat.ChatLines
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
 * (data-formats.md §Replay « Vérification »), a replay recorded on other content is refused with
 * `FINGERPRINT_MISMATCH <which>`, and one recorded by another engine version is only warned about, then played. The
 * reader refuses a replay that ReplayFormat cannot play, with a ContentException.
 */
class ReplayCommand(
    contentCatalog: ContentCatalog,
    replayReader: ReplayReader,
    matchRunner: MatchRunner,
    engineVersion: String,
) : Command("replay") {
    init {
        setDefaultExecutor { sender, _ -> sender.sendMessage(ChatLines.USAGE_REPLAY) }
        val file = ArgumentType.Word("file")
        addSyntax({ sender, context ->
            val location = context.get(file)
            val (replay, scenario) = try {
                val replay = replayReader.read(location)
                replay to contentCatalog.resolve(replay.scenarioId)
            } catch (error: ContentException) {
                return@addSyntax sender.sendMessage(ChatLines.error(error))
            }
            arenaRefusal(scenario.definition.arena)?.let { return@addSyntax sender.sendMessage(it) }
            fingerprintMismatch(replay, scenario)?.let {
                return@addSyntax sender.sendMessage(ChatLines.fingerprintMismatch(it.which))
            }
            if (replay.engineVersion != engineVersion) {
                sender.sendMessage(ChatLines.engineVersionDiffers(replay.engineVersion, engineVersion))
            }
            matchRunner.replaceSession(SessionPlan(scenario, replay.seed, replay))
            sender.sendMessage(ChatLines.replaying(location, replay.scenarioId, replay.seed))
        }, ArgumentType.Literal("play"), file)
    }
}
