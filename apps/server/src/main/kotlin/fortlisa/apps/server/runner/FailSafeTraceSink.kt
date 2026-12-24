package fortlisa.apps.server.runner

import fortlisa.battle.application.port.TeamStats
import fortlisa.battle.application.port.TraceHeader
import fortlisa.battle.application.port.TraceSink
import fortlisa.battle.domain.api.MatchResult
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.api.TickOutput
import java.io.IOException

/**
 * Keeps a trace that can no longer be written, on a full disk for example, from costing the battle a tick or its
 * result: at the first failure it closes [traceSink], calls [onFailure] once, and ignores the rest of the trace.
 */
internal class FailSafeTraceSink(private val traceSink: TraceSink, private val onFailure: (IOException) -> Unit) :
    TraceSink {
    private var failed = false

    override fun header(header: TraceHeader) = attempt { traceSink.header(header) }

    override fun tick(output: TickOutput) = attempt { traceSink.tick(output) }

    override fun end(result: MatchResult, stats: Map<Team, TeamStats>) = attempt { traceSink.end(result, stats) }

    override fun close() = attempt { traceSink.close() }

    private fun attempt(write: () -> Unit) {
        if (failed) return
        try {
            write()
        } catch (e: IOException) {
            failed = true
            try {
                traceSink.close()
            } catch (closing: IOException) {
                e.addSuppressed(closing) // what is still buffered cannot be written either
            }
            onFailure(e)
        }
    }
}
