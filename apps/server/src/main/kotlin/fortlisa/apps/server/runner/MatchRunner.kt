package fortlisa.apps.server.runner

import fortlisa.apps.server.render.RenderDriver
import fortlisa.battle.application.session.MatchSession
import fortlisa.battle.domain.api.Command
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.def.UnitDef
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicReference

/**
 * The server's tick loop (architecture.md §Serveur). [tick] runs in the task scheduled every tick on the instance,
 * and only there is the session touched. Player commands, on other threads, only leave requests: a [Command] in the
 * queue, a session replacement, a trace request; [tick] reads them at the next tick.
 */
class MatchRunner(
    private val renderDriver: RenderDriver,
    private val engineVersion: String,
    private val listener: MatchRunnerListener,
) {
    private val commands = ConcurrentLinkedQueue<Command>()
    private val pendingSession = AtomicReference<PendingSession?>()
    private val traceRequests = ConcurrentLinkedQueue<TraceRequest>()

    /** The plan of the latest request, read by `/battle reset` (any thread). */
    @Volatile
    var currentPlan: SessionPlan? = null
        private set

    // Owned by the tick task.
    private var session: MatchSession? = null
    private var definition: MatchDefinition? = null
    private var unitTypes: Map<String, UnitDef> = emptyMap()
    private var replayScript: ReplayScript? = null

    /** Any thread: applied to the session at the next tick, in submission order. */
    fun submit(command: Command) {
        commands.add(command)
    }

    /** Any thread: the next tick replaces the session with a new one made from [plan] (load, reset or replay). */
    fun replaceSession(plan: SessionPlan) {
        // Built here so that an unusable replay fails in the caller, which reports it to the player.
        val replayScript = plan.replay?.let(::ReplayScript)
        currentPlan = plan
        pendingSession.set(PendingSession(plan, replayScript))
    }

    /** Any thread: the next tick records the session's trace into [traceFile] (closed at once if the battle ended). */
    fun startTrace(traceFile: TraceFile) {
        traceRequests.add(TraceRequest.Start(traceFile))
    }

    /** Any thread: the next tick closes the active trace, if any. */
    fun stopTrace() {
        traceRequests.add(TraceRequest.Stop)
    }

    /** architecture.md §Serveur, the 4 steps of a tick, in this order. */
    fun tick() {
        pendingSession.getAndSet(null)?.let(::startSession)
        val session = session ?: return commands.clear() // no scenario loaded yet: nothing to command
        while (true) session.submit(commands.poll() ?: break)
        applyTraceRequests(session)
        if (session.match.phase == MatchPhase.ENDED) return
        replayScript?.commandsFor(session.match.tick + 1)?.forEach(session::submit)
        val output = session.step()
        val definition = checkNotNull(definition)
        renderDriver.apply(output, unitTypes)
        listener.ticked(output, definition)
        replayScript?.check(output)?.forEach(listener::announce)
        if (output.phase == MatchPhase.ENDED) listener.announce(resultLine(output))
    }

    private fun startSession(pending: PendingSession) {
        val plan = pending.plan
        session?.stopTrace()
        renderDriver.reset()
        session = MatchSession(plan.scenario, plan.seed, engineVersion)
        replayScript = pending.replayScript
        val definition = plan.scenario.definition
        this.definition = definition
        unitTypes = definition.unitTypes.associateBy { it.id }
        listener.sessionStarted(definition)
        val replaying = if (plan.replay != null) " (replay)" else ""
        listener.announce("SCENARIO ${plan.scenarioId} seed=${plan.seed}$replaying")
    }

    private fun applyTraceRequests(session: MatchSession) {
        while (true) {
            when (val request = traceRequests.poll() ?: break) {
                TraceRequest.Stop -> session.stopTrace()
                is TraceRequest.Start -> startTrace(session, request.traceFile)
            }
        }
    }

    private fun startTrace(session: MatchSession, traceFile: TraceFile) {
        if (session.match.phase == MatchPhase.ENDED) {
            // MatchSession.startTrace has no effect after ENDED: the file opened for it would stay open.
            traceFile.traceSink.close()
            listener.announce("TRACE not recorded: the battle has ended")
            return
        }
        session.startTrace(traceFile.traceSink)
        listener.announce("TRACE ${traceFile.location}")
    }

    /** The CLI's RESULT line (docs/tooling.md §CLI): a null winner is a draw. */
    private fun resultLine(output: TickOutput): String {
        val result = checkNotNull(checkNotNull(session).match.result)
        val winner = result.winner?.name?.lowercase() ?: "draw"
        val reason = result.reason.name.lowercase()
        return "RESULT winner=$winner reason=$reason tick=${output.tick} hash=${hex(output.stateHash)}"
    }

    private class PendingSession(val plan: SessionPlan, val replayScript: ReplayScript?)

    private sealed interface TraceRequest {
        class Start(val traceFile: TraceFile) : TraceRequest

        data object Stop : TraceRequest
    }
}
