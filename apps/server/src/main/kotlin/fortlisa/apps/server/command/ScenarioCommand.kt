package fortlisa.apps.server.command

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
        val scenarioId = ArgumentType.Word("id").setSuggestionCallback { _, _, suggestion ->
            contentCatalog.scenarioIds().forEach { suggestion.addEntry(SuggestionEntry(it)) }
        }
        addSyntax({ sender, context ->
            val resolved = try {
                contentCatalog.resolve(context.get(scenarioId))
            } catch (error: ContentException) {
                sender.sendMessage(errorLine(error))
                return@addSyntax
            }
            matchRunner.replaceSession(SessionPlan(resolved, resolved.definition.scenario.seed))
            sender.sendMessage("loading ${resolved.definition.scenario.id}")
        }, ArgumentType.Literal("load"), scenarioId)
    }
}

/** The CLI's error line, `ERROR <file>: <message>` (docs/tooling.md §CLI); the loader's message names the file. */
internal fun errorLine(error: ContentException): String = "ERROR ${error.message}"
