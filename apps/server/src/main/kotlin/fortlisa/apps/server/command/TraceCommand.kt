package fortlisa.apps.server.command

import fortlisa.apps.server.runner.ChatLines
import fortlisa.apps.server.runner.MatchRunner
import net.minestom.server.command.builder.Command
import net.minestom.server.command.builder.arguments.ArgumentType

/**
 * `/trace record <on|off>`: session.startTrace(...) to a new trace file, or closes it (architecture.md §Serveur). The
 * tick task does both, and answers in the chat: `TRACE <file>`, `TRACE stopped <file>` or `no trace active`.
 */
class TraceCommand(matchRunner: MatchRunner) : Command("trace") {
    init {
        addSyntax({ sender, _ ->
            matchRunner.currentPlan ?: return@addSyntax sender.sendMessage(ChatLines.NO_SCENARIO)
            matchRunner.startTrace()
        }, ArgumentType.Literal("record"), ArgumentType.Literal("on"))
        addSyntax({ _, _ -> matchRunner.stopTrace() }, ArgumentType.Literal("record"), ArgumentType.Literal("off"))
    }
}
