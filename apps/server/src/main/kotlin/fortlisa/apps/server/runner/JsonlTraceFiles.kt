package fortlisa.apps.server.runner

import fortlisa.battle.infra.trace.JsonlTraceSink
import java.nio.file.Path
import java.time.Clock
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * The trace files of `/trace record on`: `<directory>/<scenario>-<timestamp>.jsonl.gz` (architecture.md §Serveur:
 * `run/traces/`), written by JsonlTraceSink, which creates the file with the header line. The timestamp has
 * milliseconds: two traces of one scenario started in the same second get two files.
 */
class JsonlTraceFiles(private val directory: Path, private val clock: Clock) : TraceFiles {
    override fun open(scenarioId: String): TraceFile {
        val timestamp = LocalDateTime.now(clock).format(TIMESTAMP)
        val path = directory.resolve("$scenarioId-$timestamp.jsonl.gz")
        return TraceFile(path.toString(), JsonlTraceSink(path))
    }

    private companion object {
        val TIMESTAMP: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS")
    }
}
