package fortlisa.apps.server.runner

import fortlisa.apps.server.ChatLines
import fortlisa.apps.server.render.RenderDriver
import fortlisa.battle.application.session.MatchSession
import fortlisa.battle.application.usecase.ReplayPlayback
import fortlisa.battle.application.usecase.VerdictAccumulator
import fortlisa.battle.domain.api.Command
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.def.UnitDef
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicReference

/**
 * The server's tick loop (architecture.md §Serveur). [tick] runs in the task scheduled every tick on the instance,
 * and only there is the session touched. Every other public member may be called from any thread: it only leaves a
 * request (a [Command] in the queue, a session replacement, a trace request) that [tick] applies at the next tick.
 */
class MatchRunner(
    private val renderDriver: RenderDriver,
    private val engineVersion: String,
    private val traceFiles: TraceFiles,
    private val listener: MatchRunnerListener,
) {
    private val commands = ConcurrentLinkedQueue<Command>()
    private val traceRequests = ConcurrentLinkedQueue<TraceRequest>()

    /** The single source of truth for plans: the latest one asked for, and whether the tick task has taken it. */
    private val plans = AtomicReference<Plans?>()

    /** Owned by the tick task. */
    private var active: ActiveSession? = null

    /**
     * The plan of the latest load, reset or replay, applied or not yet. `/battle start`, `/battle reset` and
     * `/trace record on` read it to refuse without a scenario; `/battle reset` resets it.
     */
    val currentPlan: SessionPlan? get() = plans.get()?.latest

    fun submit(command: Command) {
        commands.add(command)
    }

    /** The next tick replaces the session with a new one made from [plan]. */
    fun replaceSession(plan: SessionPlan) {
        plans.set(Plans(latest = plan, pending = true))
    }

    /** The next tick opens a trace file named after the session it will record, and records into it. */
    fun startTrace() {
        traceRequests.add(TraceRequest.START)
    }

    /** The next tick closes the active trace, if any, without an `end` line. */
    fun stopTrace() {
        traceRequests.add(TraceRequest.STOP)
    }

    fun tick() {
        // 1. Replace the session if a load, reset or replay asked for it: stopTrace() on the old one, then reset.
        takePendingPlan()?.let(::startSession)
        val active = active ?: return commands.clear() // no scenario loaded yet: nothing to command
        // 2. Drain the queued commands into the session; the trace requests are applied at the same point.
        while (true) {
            val command = commands.poll() ?: break
            active.session.submit(command)
        }
        applyTraceRequests(active)
        // 3. An ended battle is not stepped.
        if (active.session.match.phase == MatchPhase.ENDED) return
        // 4. Step the session (a replay's playback submits the replay's commands of this tick first), then render.
        val output = active.playback?.step() ?: active.session.step()
        renderDriver.apply(output, active.unitTypes)
        listener.ticked(output, active.unitTypes)
        active.verdictAccumulator?.observe(output)?.let { verdict ->
            active.verdictAccumulator = null // decided: VerdictAccumulator is not called afterwards
            listener.announce(ChatLines.verdict(verdict, output.tick, output.stateHash))
        }
        if (output.phase == MatchPhase.ENDED) {
            listener.announce(ChatLines.result(checkNotNull(active.session.match.result), output.stateHash))
        }
    }

    private fun takePendingPlan(): SessionPlan? {
        val taken = plans.getAndUpdate { it?.copy(pending = false) }
        return taken?.latest?.takeIf { taken.pending }
    }

    private fun startSession(plan: SessionPlan) {
        active?.session?.stopTrace()
        renderDriver.reset()
        val session = MatchSession(plan.scenario, plan.seed, engineVersion)
        val definition = plan.scenario.definition
        active = ActiveSession(
            plan = plan,
            session = session,
            playback = plan.replay?.let { ReplayPlayback(it, session) },
            verdictAccumulator = plan.replay?.expected?.let(::VerdictAccumulator),
            unitTypes = definition.unitTypes.associateBy { it.id },
        )
        listener.sessionStarted(definition)
        val replaying = if (plan.replay != null) " (replay)" else ""
        listener.announce("SCENARIO ${plan.scenarioId} seed=${plan.seed}$replaying")
    }

    private fun applyTraceRequests(active: ActiveSession) {
        while (true) {
            when (traceRequests.poll() ?: break) {
                TraceRequest.STOP -> active.session.stopTrace()
                TraceRequest.START -> startTrace(active)
            }
        }
    }

    private fun startTrace(active: ActiveSession) {
        // MatchSession.startTrace has no effect after ENDED: no file is opened for it.
        if (active.session.match.phase == MatchPhase.ENDED) {
            return listener.announce("TRACE not recorded: the battle has ended")
        }
        val traceFile = traceFiles.open(active.plan.scenarioId)
        active.session.startTrace(traceFile.traceSink)
        listener.announce("TRACE ${traceFile.location}")
    }

    private data class Plans(val latest: SessionPlan, val pending: Boolean)

    private class ActiveSession(
        val plan: SessionPlan,
        val session: MatchSession,
        val playback: ReplayPlayback?,
        var verdictAccumulator: VerdictAccumulator?,
        val unitTypes: Map<String, UnitDef>,
    )

    private enum class TraceRequest { START, STOP }
}
