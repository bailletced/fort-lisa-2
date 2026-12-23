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
 * The file (and its parent directories) is created by the header line, so a battle that fails before it starts
 * leaves no file behind; close() is idempotent.
 */
class JsonlTraceSink(private val path: Path) : TraceSink {
    private var writer: BufferedWriter? = null
    private var closed = false

    override fun header(header: TraceHeader) = write(TraceLines.header(header))

    override fun tick(output: TickOutput) {
        write(TraceLines.tick(output))
        output.debug?.let { write(TraceLines.debug(output.tick, it)) }
    }

    override fun end(result: MatchResult, stats: Map<Team, TeamStats>) = write(TraceLines.end(result, stats))

    override fun close() {
        if (closed) return
        closed = true
        writer?.close()
    }

    private fun write(line: JsonElement) {
        check(!closed) { "trace $path is closed" }
        val out = writer ?: open().also { writer = it }
        out.write(Json.encodeToString(JsonElement.serializer(), line))
        out.write("\n")
    }

    private fun open(): BufferedWriter {
        path.toAbsolutePath().parent?.let(Files::createDirectories)
        val stream = Files.newOutputStream(path)
        val bytes = if (path.fileName.toString().endsWith(GZ)) GZIPOutputStream(stream, BUFFER_BYTES) else stream
        return bytes.bufferedWriter(Charsets.UTF_8)
    }

    private companion object {
        const val GZ = ".gz"
        const val BUFFER_BYTES = 1 shl 16
    }
}
