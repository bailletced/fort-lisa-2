package fortlisa.apps.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.ProgramResult
import com.github.ajalt.clikt.parameters.arguments.argument
import com.github.ajalt.clikt.parameters.arguments.multiple
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.options.required
import com.github.ajalt.clikt.parameters.types.int
import com.github.ajalt.clikt.parameters.types.long
import com.github.ajalt.clikt.parameters.types.restrictTo
import fortlisa.battle.application.port.TraceSink
import fortlisa.battle.application.usecase.BattleReport
import fortlisa.battle.application.usecase.ReplayBattle
import fortlisa.battle.application.usecase.RunBattle
import fortlisa.battle.application.usecase.Verdict
import fortlisa.battle.application.usecase.VerifyReplay
import fortlisa.battle.domain.hash.StateHash
import fortlisa.battle.infra.content.YamlContentCatalog
import fortlisa.battle.infra.trace.JsonReplayReader
import fortlisa.battle.infra.trace.JsonReplayWriter
import fortlisa.battle.infra.trace.JsonlTraceSink
import java.io.PrintStream
import java.nio.file.Path

/** A command reading the content of `--data` (default `data`, docs/data-formats.md §Règles communes). */
internal abstract class ContentCommand(name: String) : CliktCommand(name) {
    private val data by option("--data", help = "Data root").default("data")

    protected val dataRoot: Path get() = Path.of(data)

    protected val catalog: YamlContentCatalog by lazy { YamlContentCatalog(dataRoot) }
}

/** `run --scenario <id> [--seed <n>] [--trace <f.jsonl[.gz]>] [--debug] [--replay-out <f>]`. */
internal class RunCommand(private val out: PrintStream) : ContentCommand("run") {
    private val scenario by option("--scenario").required()
    private val seed by option("--seed").long()
    private val trace by option("--trace")
    private val debug by option("--debug").flag()
    private val replayOut by option("--replay-out")

    override fun run() {
        val report = withTrace(trace) { sink -> RunBattle(catalog, EngineVersion.value)(scenario, seed, sink, debug) }
        replayOut?.let { JsonReplayWriter().write(it, report.replay) }
        out.println(resultLine(report))
    }
}

/** `replay <f.replay.json> [--trace <f>] [--debug]`. */
internal class ReplayCommand(private val out: PrintStream) : ContentCommand("replay") {
    private val file by argument()
    private val trace by option("--trace")
    private val debug by option("--debug").flag()

    override fun run() {
        val replay = JsonReplayReader().read(file)
        val report = withTrace(trace) { sink -> ReplayBattle(catalog, EngineVersion.value)(replay, sink, debug) }
        out.println(resultLine(report))
    }
}

/** `verify <f.replay.json>…`: one verdict line per file; 1 if at least one fails. */
internal class VerifyCommand(private val out: PrintStream) : ContentCommand("verify") {
    private val files by argument().multiple(required = true)

    override fun run() {
        val verifyReplay = VerifyReplay(catalog, EngineVersion.value)
        var failed = false
        for (file in files) {
            val replay = JsonReplayReader().read(file)
            if (replay.expected == null) throw CliArgumentException(file, "the replay has no expected outcome")
            failed = report(file, verifyReplay(replay)) || failed
        }
        if (failed) throw ProgramResult(1)
    }

    /** Prints the verdict lines of [file]; true if the verdict is a failure. */
    private fun report(file: String, verdict: Verdict): Boolean = when (verdict) {
        Verdict.Ok -> false.also { out.println("OK $file") }

        is Verdict.FingerprintMismatch -> true.also { out.println("FINGERPRINT_MISMATCH $file ${verdict.which}") }

        is Verdict.Diverged -> true.also {
            val expected = StateHash.toHex(verdict.expected)
            out.println(
                "DIVERGED $file tick=${verdict.tick} expected=$expected actual=${StateHash.toHex(verdict.actual)}",
            )
        }

        is Verdict.EngineVersionDiffers -> {
            out.println("WARN $file engineVersion=${verdict.expected}→${verdict.actual}")
            report(file, verdict.then)
        }
    }
}

/** `golden <scenario-id>`: RunBattle, then writes `<data>/goldens/<id>.replay.json`. */
internal class GoldenCommand(private val out: PrintStream) : ContentCommand("golden") {
    private val scenario by argument()

    override fun run() {
        val report = RunBattle(catalog, EngineVersion.value)(scenario, seedOverride = null, trace = null, debug = false)
        val file = dataRoot.resolve("goldens").resolve("$scenario.replay.json").toString()
        JsonReplayWriter().write(file, report.replay)
        out.println("GOLDEN $file endTick=${report.result.endTick} hash=${StateHash.toHex(report.finalHash)}")
    }
}

/** `bench --scenario <id> [--ticks 3600] [--warmup 3] [--runs 5]`: the engine alone, without trace. */
internal class BenchCommand(private val out: PrintStream) : ContentCommand("bench") {
    private val scenario by option("--scenario").required()
    private val ticks by option("--ticks").int().restrictTo(min = 1).default(DEFAULT_TICKS)
    private val warmup by option("--warmup").int().restrictTo(min = 0).default(DEFAULT_WARMUP)
    private val runs by option("--runs").int().restrictTo(min = 1).default(DEFAULT_RUNS)

    override fun run() {
        val measure = Bench(catalog.resolve(scenario), EngineVersion.value, ticks).measure(warmup, runs)
        out.println(
            "BENCH scenario=$scenario ticks=${measure.ticksPlayed} ms_per_tick_median=${Bench.format(
                measure.msPerTickMedian,
            )}",
        )
        if (measure.ticksPlayed < MIN_TICKS) throw ProgramResult(1)
    }

    private companion object {
        const val DEFAULT_TICKS = 3600
        const val DEFAULT_WARMUP = 3
        const val DEFAULT_RUNS = 5

        /** ADR 0013: a bench is meaningful from 1 000 ticks played. */
        const val MIN_TICKS = 1000
    }
}

private fun resultLine(report: BattleReport): String {
    val winner = report.result.winner?.name?.lowercase() ?: "draw"
    val reason = report.result.reason.name.lowercase()
    val hash = StateHash.toHex(report.finalHash)
    return "RESULT winner=$winner reason=$reason tick=${report.result.endTick} hash=$hash"
}

/** Opens the trace of [location], if any, around [play]; the sink is closed even if the battle fails. */
private fun <T> withTrace(location: String?, play: (TraceSink?) -> T): T {
    val sink = location?.let { JsonlTraceSink(Path.of(it)) }
    try {
        return play(sink)
    } finally {
        sink?.close()
    }
}
