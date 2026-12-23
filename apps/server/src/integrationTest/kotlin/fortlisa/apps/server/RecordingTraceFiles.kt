package fortlisa.apps.server

import fortlisa.apps.server.runner.TraceFile
import fortlisa.apps.server.runner.TraceFiles
import fortlisa.battle.application.fixtures.RecordingTraceSink

/** Fake TraceFiles: every opened trace is a RecordingTraceSink, kept in opening order. */
internal class RecordingTraceFiles(private val keepOutputs: Boolean = true) : TraceFiles {
    val sinks = mutableListOf<RecordingTraceSink>()

    override fun open(scenarioId: String): TraceFile {
        val sink = RecordingTraceSink(keepOutputs)
        sinks += sink
        return TraceFile("memory:$scenarioId", sink)
    }
}
