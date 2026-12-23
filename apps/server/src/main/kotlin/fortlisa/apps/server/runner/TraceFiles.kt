package fortlisa.apps.server.runner

import fortlisa.battle.application.port.TraceSink

/** Opens the trace file of `/trace record on`, `run/traces/<scenario>-<timestamp>.jsonl.gz` (architecture.md). */
fun interface TraceFiles {
    fun open(scenarioId: String): TraceFile
}

/** An open trace: where it is written, and the sink that writes it. */
class TraceFile(val location: String, val traceSink: TraceSink)
