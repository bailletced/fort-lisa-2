package fortlisa.apps.server.command

import fortlisa.apps.server.runner.MatchRunner
import fortlisa.apps.server.runner.TraceFiles
import net.minestom.server.command.builder.Command
import net.minestom.server.command.builder.arguments.ArgumentType

/**
 * `/trace record <on|off>`: session.startTrace(...) to a new trace file, or closes it (architecture.md §Serveur). The
 * session is touched by the tick task only; the runner announces the file in the chat.
 */
class TraceCommand(traceFiles: TraceFiles, matchRunner: MatchRunner) : Command("trace") {
    init {
        addSyntax({ sender, _ ->
            val plan = matchRunner.currentPlan ?: return@addSyntax sender.sendMessage(NO_SCENARIO)
            matchRunner.startTrace(traceFiles.open(plan.scenarioId))
        }, ArgumentType.Literal("record"), ArgumentType.Literal("on"))
        addSyntax({ sender, _ ->
            matchRunner.stopTrace()
            sender.sendMessage("trace stopped")
        }, ArgumentType.Literal("record"), ArgumentType.Literal("off"))
    }
}
