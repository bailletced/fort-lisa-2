package fortlisa.battle.infra.trace

import fortlisa.battle.application.port.TeamStats
import fortlisa.battle.application.port.TraceHeader
import fortlisa.battle.application.port.TraceSink
import fortlisa.battle.domain.api.MatchResult
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.api.TickOutput
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import java.io.BufferedWriter
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.GZIPOutputStream

/**
 * Writes a trace as JSON Lines (data-formats.md §Trace), gzipped when the file name ends with `.gz`.
 * The file is created (with its parent directories) by the constructor; close() is idempotent.
 */
class JsonlTraceSink(path: Path) : TraceSink {
    private val writer: BufferedWriter
    private var closed = false

    init {
        path.toAbsolutePath().parent?.let(Files::createDirectories)
        val stream = Files.newOutputStream(path)
        val bytes = if (path.fileName.toString().endsWith(GZ)) GZIPOutputStream(stream) else stream
        writer = bytes.bufferedWriter(Charsets.UTF_8)
    }

    override fun header(header: TraceHeader) = write(TraceLines.header(header))

    override fun tick(output: TickOutput) {
        write(TraceLines.tick(output))
        output.debug?.let { write(TraceLines.debug(output.tick, it)) }
    }

    override fun end(result: MatchResult, stats: Map<Team, TeamStats>) = write(TraceLines.end(result, stats))

    override fun close() {
        if (closed) return
        closed = true
        writer.close()
    }

    private fun write(line: JsonElement) {
        writer.write(Json.encodeToString(JsonElement.serializer(), line))
        writer.write("\n")
    }

    private companion object {
        const val GZ = ".gz"
    }
}
