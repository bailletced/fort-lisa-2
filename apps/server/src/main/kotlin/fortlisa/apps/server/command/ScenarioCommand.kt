package fortlisa.apps.server.command

import fortlisa.apps.server.chat.ChatLines
import fortlisa.apps.server.runner.MatchRunner
import fortlisa.apps.server.runner.SessionPlan
import fortlisa.battle.application.reader.ContentCatalog
import fortlisa.battle.application.reader.ContentException
import net.minestom.server.command.builder.Command
import net.minestom.server.command.builder.arguments.ArgumentType
import net.minestom.server.command.builder.suggestion.SuggestionEntry

/** `/scenario load <id>`: a new session from ContentCatalog.resolve(id), with the scenario's seed. */
class ScenarioCommand(contentCatalog: ContentCatalog, matchRunner: MatchRunner) : Command("scenario") {
    init {
        setDefaultExecutor { sender, _ -> sender.sendMessage(ChatLines.USAGE_SCENARIO) }
        val scenarioId = ArgumentType.Word("id").setSuggestionCallback { _, _, suggestion ->
            contentCatalog.scenarioIds().forEach { suggestion.addEntry(SuggestionEntry(it)) }
        }
        addSyntax({ sender, context ->
            val resolved = try {
                contentCatalog.resolve(context.get(scenarioId))
            } catch (error: ContentException) {
                return@addSyntax sender.sendMessage(ChatLines.error(error))
            }
            arenaRefusal(resolved.definition.arena)?.let { return@addSyntax sender.sendMessage(it) }
            matchRunner.replaceSession(SessionPlan(resolved, resolved.definition.scenario.seed))
            sender.sendMessage(ChatLines.loading(resolved.definition.scenario.id))
        }, ArgumentType.Literal("load"), scenarioId)
    }
}
