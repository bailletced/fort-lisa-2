package fortlisa.apps.server.command

import fortlisa.apps.server.ChatLines
import fortlisa.apps.server.runner.MatchRunner
import net.minestom.server.command.builder.Command
import net.minestom.server.command.builder.arguments.ArgumentType

/**
 * `/trace record <on|off>`: session.startTrace(...) to a new trace file, or closes it (architecture.md §Serveur). The
 * tick task opens the file, named after the session it records, and announces it in the chat.
 */
class TraceCommand(matchRunner: MatchRunner) : Command("trace") {
    init {
        addSyntax({ sender, _ ->
            matchRunner.currentPlan ?: return@addSyntax sender.sendMessage(ChatLines.NO_SCENARIO)
            matchRunner.startTrace()
        }, ArgumentType.Literal("record"), ArgumentType.Literal("on"))
        addSyntax({ sender, _ ->
            matchRunner.stopTrace()
            sender.sendMessage("trace stopped")
        }, ArgumentType.Literal("record"), ArgumentType.Literal("off"))
    }
}
