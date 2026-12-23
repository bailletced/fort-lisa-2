package fortlisa.apps.server.command

import fortlisa.apps.server.runner.MatchRunner
import fortlisa.apps.server.runner.TraceFiles
import net.minestom.server.command.builder.Command
import net.minestom.server.command.builder.arguments.ArgumentType
import java.io.IOException

/**
 * `/trace record <on|off>`: session.startTrace(...) to a new trace file, or closes it (architecture.md §Serveur). The
 * file is opened here, the session touched by the tick task. Without [traceFiles] (the JSONL adapter is not wired
 * yet) the command only says so.
 */
class TraceCommand(traceFiles: TraceFiles?, matchRunner: MatchRunner) : Command("trace") {
    init {
        addSyntax({ sender, _ ->
            val plan = matchRunner.currentPlan ?: return@addSyntax sender.sendMessage(NO_SCENARIO)
            if (traceFiles == null) return@addSyntax sender.sendMessage("ERROR trace: $NO_TRACE_FILES")
            val traceFile = try {
                traceFiles.open(plan.scenarioId)
            } catch (error: IOException) {
                return@addSyntax sender.sendMessage("ERROR trace: ${error.message}")
            }
            matchRunner.startTrace(traceFile)
        }, ArgumentType.Literal("record"), ArgumentType.Literal("on"))
        addSyntax({ sender, _ ->
            matchRunner.stopTrace()
            sender.sendMessage("trace stopped")
        }, ArgumentType.Literal("record"), ArgumentType.Literal("off"))
    }

    private companion object {
        const val NO_TRACE_FILES = "traces cannot be written yet (no TraceSink is wired into the server)"
    }
}
