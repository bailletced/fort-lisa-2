package fortlisa.apps.server.command

import fortlisa.apps.server.chat.ChatLines
import fortlisa.apps.server.runner.MatchRunner
import net.minestom.server.command.builder.Command
import net.minestom.server.command.builder.arguments.ArgumentType

/**
 * `/trace record <on|off>`: session.startTrace(...) to a new trace file, or closes it (architecture.md §Serveur).
 * Both are refused without a scenario; otherwise the tick task does them and answers (ChatLines.trace, NO_TRACE).
 */
class TraceCommand(matchRunner: MatchRunner) : Command("trace") {
    init {
        setDefaultExecutor { sender, _ -> sender.sendMessage(ChatLines.USAGE_TRACE) }
        addSyntax({ sender, _ ->
            matchRunner.currentPlan ?: return@addSyntax sender.sendMessage(ChatLines.NO_SCENARIO)
            matchRunner.startTrace()
        }, ArgumentType.Literal("record"), ArgumentType.Literal("on"))
        addSyntax({ sender, _ ->
            matchRunner.currentPlan ?: return@addSyntax sender.sendMessage(ChatLines.NO_SCENARIO)
            matchRunner.stopTrace()
        }, ArgumentType.Literal("record"), ArgumentType.Literal("off"))
    }
}
