package fortlisa.apps.server.runner

import fortlisa.apps.server.chat.ChatLines
import fortlisa.apps.server.render.CLIENT_DELAY_TICKS
import fortlisa.apps.server.render.RenderDriver
import fortlisa.battle.application.session.MatchSession
import fortlisa.battle.application.usecase.ReplayPlayback
import fortlisa.battle.application.usecase.VerdictAccumulator
import fortlisa.battle.domain.api.Command
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.TickOutput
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
    private val commands = ConcurrentLinkedQueue<QueuedCommand>()
    private val traceRequests = ConcurrentLinkedQueue<TraceRequest>()

    /** The single source of truth for plans: the latest one asked for, and whether the tick task has taken it. */
    private val plans = AtomicReference<Plans?>()

    /** Owned by the tick task. */
    private var active: ActiveSession? = null

    /**
     * The plan of the latest load, reset or replay, applied or not yet. `/battle start|reset` and `/trace record`
     * read it to refuse without a scenario; `/battle start` also refuses during a replay; `/battle reset` resets it.
     */
    val currentPlan: SessionPlan? get() = plans.get()?.latest

    /** Applied to the session of [plan] only: a command left before a reset or a load is dropped. */
    fun submit(command: Command, plan: SessionPlan? = currentPlan) {
        commands.add(QueuedCommand(plan, command))
    }

    /** The next tick replaces the session with a new one made from [plan]. */
    fun replaceSession(plan: SessionPlan) {
        plans.set(Plans(latest = plan, pending = true))
    }

    /** The next tick opens a trace file named after the session it will record, and records into it. */
    fun startTrace() {
        traceRequests.add(TraceRequest.START)
    }

    /** The next tick closes the active trace, if any, without an `end` line, and says so in the chat. */
    fun stopTrace() {
        traceRequests.add(TraceRequest.STOP)
    }

    fun tick() {
        // 1. Replace the session if a load, reset or replay asked for it.
        replacePendingSession()
        val active = active ?: return clearRequests() // no scenario loaded yet: nothing to command or record
        // 2. Drain the queued commands of this session into it; the trace requests are applied at the same point.
        while (true) {
            val queued = commands.poll() ?: break
            if (queued.plan === active.plan) active.session.submit(queued.command)
        }
        applyTraceRequests(active)
        // 3. An ended battle is not stepped: its last blows are only shown.
        if (active.session.match.phase == MatchPhase.ENDED) return showLastBlows(active)
        // 4. Step the session (a replay's playback submits the replay's commands of this tick first), then render.
        val output = active.playback?.step() ?: active.session.step()
        active.lastOutput = output
        renderDriver.apply(output, active.unitTypes)
        listener.ticked(output, active.unitTypes)
        active.verdictAccumulator?.observe(output)?.let { verdict ->
            active.verdictAccumulator = null // decided: VerdictAccumulator is not called afterwards
            listener.announce(ChatLines.verdict(verdict, output.tick, output.stateHash))
        }
        if (output.phase == MatchPhase.ENDED) {
            active.traceLocation = null // MatchSession closed the trace with its `end` line
            listener.announce(ChatLines.result(checkNotNull(active.session.match.result), output.stateHash))
        }
    }

    /**
     * A plan is tried once: it is marked taken first, unless a newer one came meanwhile. The listener comes next (it
     * generates the arena): if it throws, the previous session keeps its trace, its display and its place. Only then is
     * the old trace stopped (architecture.md §Serveur: stopTrace(), then RenderDriver.reset()).
     */
    private fun replacePendingSession() {
        val pending = plans.get()?.takeIf { it.pending } ?: return
        plans.compareAndSet(pending, pending.copy(pending = false))
        val plan = pending.latest
        val session = MatchSession(plan.resolvedScenario, plan.seed, engineVersion)
        val next = ActiveSession(
            plan = plan,
            session = session,
            playback = plan.replay?.let { ReplayPlayback(it, session) },
            verdictAccumulator = plan.replay?.expected?.let(::VerdictAccumulator),
            unitTypes = plan.resolvedScenario.definition.unitTypes.associateBy { it.id },
        )
        listener.sessionStarted(plan)
        active?.session?.stopTrace()
        renderDriver.reset()
        active = next
        listener.announce(ChatLines.scenario(plan.scenarioId, plan.seed, replaying = plan.replay != null))
    }

    /**
     * Wounds are shown [CLIENT_DELAY_TICKS] late (architecture.md §Serveur): the last state is rendered that many more
     * ticks, without its events, which have already been played.
     */
    private fun showLastBlows(active: ActiveSession) {
        val lastOutput = active.lastOutput ?: return
        if (active.ticksShownAfterEnd == CLIENT_DELAY_TICKS) return
        active.ticksShownAfterEnd++
        renderDriver.apply(lastOutput.atRest(active.unitTypes), active.unitTypes)
    }

    private fun clearRequests() {
        commands.clear()
        traceRequests.clear()
    }

    private fun applyTraceRequests(active: ActiveSession) {
        while (true) {
            when (traceRequests.poll() ?: break) {
                TraceRequest.STOP -> stopTrace(active)
                TraceRequest.START -> startTrace(active)
            }
        }
    }

    private fun startTrace(active: ActiveSession) {
        // MatchSession.startTrace has no effect after ENDED: no file is opened for it.
        if (active.session.match.phase == MatchPhase.ENDED) return listener.announce(ChatLines.TRACE_AFTER_END)
        val traceFile = traceFiles.open(active.plan.scenarioId)
        active.session.stopTrace()
        active.traceLocation = traceFile.location
        listener.announce(ChatLines.trace(traceFile.location))
        val traceSink = FailSafeTraceSink(traceFile.traceSink) { failure ->
            active.traceLocation = null
            listener.announce(ChatLines.error("trace ${traceFile.location}", failure.message))
        }
        active.session.startTrace(traceSink)
    }

    private fun stopTrace(active: ActiveSession) {
        val location = active.traceLocation ?: return listener.announce(ChatLines.NO_TRACE)
        active.session.stopTrace()
        if (active.traceLocation == null) return // closing it failed, which has been announced
        active.traceLocation = null
        listener.announce(ChatLines.trace(location, stopped = true))
    }

    private data class Plans(val latest: SessionPlan, val pending: Boolean)

    /** A command with the plan it is meant for: compared by identity, a reset makes a new plan. */
    private class QueuedCommand(val plan: SessionPlan?, val command: Command)

    private class ActiveSession(
        val plan: SessionPlan,
        val session: MatchSession,
        val playback: ReplayPlayback?,
        var verdictAccumulator: VerdictAccumulator?,
        val unitTypes: Map<String, UnitDef>,
    ) {
        /** Where the active trace is written; null when no trace records this session. */
        var traceLocation: String? = null
        var lastOutput: TickOutput? = null
        var ticksShownAfterEnd = 0
    }

    /** Left by `/trace record on|off` for the tick task: `TraceRequest` in the glossary. */
    private enum class TraceRequest { START, STOP }
}

/** The last tick, shown again after the end with the living at rest: a client would loop their walk on the spot. */
private fun TickOutput.atRest(unitTypes: Map<String, UnitDef>): TickOutput = copy(
    events = emptyList(),
    units = units.map {
        if (it.hp > 0.0) {
            it.copy(animation = unitTypes.getValue(it.type).animations.idle, animationStartTick = tick)
        } else {
            it
        }
    },
)
