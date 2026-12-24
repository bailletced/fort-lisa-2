package fortlisa.apps.cli

import fortlisa.battle.infra.trace.JsonReplayReader
import fortlisa.battle.infra.trace.JsonReplayWriter
import org.junit.jupiter.api.io.TempDir
import org.koin.dsl.koinApplication
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.GZIPInputStream
import kotlin.io.path.exists
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Outputs of docs/tooling.md §CLI, on the real data/ (the use cases are tested in battle:application; the wiring of
 * cliModule in CliModuleTest).
 */
class CliTest {
    @TempDir
    lateinit var dir: Path

    private class Outcome(val code: Int, val out: List<String>, val err: List<String>)

    private fun cli(vararg args: String): Outcome {
        val out = ByteArrayOutputStream()
        val err = ByteArrayOutputStream()
        val code = PrintStream(out, true, Charsets.UTF_8).use { o ->
            PrintStream(err, true, Charsets.UTF_8).use { e -> cliOf(o, e).execute(args.toList()) }
        }
        fun lines(bytes: ByteArrayOutputStream) = bytes.toString(Charsets.UTF_8).lines().filter { it.isNotBlank() }
        return Outcome(code, lines(out), lines(err))
    }

    /** The Cli of `main`, built by cliModule (ADR 0022). */
    private fun cliOf(out: PrintStream, err: PrintStream): Cli = koinApplication {
        allowOverride(false)
        modules(cliModule(out, err))
    }.koin.get()

    private fun file(name: String) = dir.resolve(name).toString()

    /** engine.md §3.4, « Forme texte ». */
    private fun hex(hash: Long) = hash.toULong().toString(HEX).padStart(HASH_DIGITS, '0')

    /** Runs pikemen-vs-troll and writes its replay: the RESULT line and the replay location. */
    private fun recordedRun(): Pair<String, String> {
        val replay = file("pikemen.replay.json")
        val run = cli("run", "--scenario", SCENARIO, "--replay-out", replay)
        assertEquals(0, run.code)
        return run.out.single() to replay
    }

    @Test
    fun `run prints one RESULT line, writes the gzipped trace and the replay`() {
        val trace = file("traces/pikemen.jsonl.gz")
        val replay = file("pikemen.replay.json")

        val run = cli("run", "--scenario", SCENARIO, "--seed", "4", "--trace", trace, "--debug", "--replay-out", replay)

        assertEquals(0, run.code)
        assertTrue(RESULT.matches(run.out.single()), run.out.single())
        val lines = GZIPInputStream(Files.newInputStream(Path.of(trace))).use { it.readBytes() }
            .decodeToString()
            .lines()
        assertTrue(lines.first().startsWith("""{"type":"header""""))
        assertTrue(lines[2].startsWith("""{"type":"debug""""))
        assertEquals(4L, JsonReplayReader().read(replay).seed)
    }

    @Test
    fun `replay plays a recorded battle to the same RESULT line`() {
        val (result, replay) = recordedRun()

        val replayed = cli("replay", replay, "--trace", file("again.jsonl"))

        assertEquals(0, replayed.code)
        assertEquals(listOf(result), replayed.out)
        assertTrue(Path.of(file("again.jsonl")).exists())
    }

    @Test
    fun `verify prints one verdict per file and returns 1 if one fails`() {
        val (_, replay) = recordedRun()
        val recorded = JsonReplayReader().read(replay)
        val expected = assertNotNull(recorded.expected)
        val diverged = file("diverged.replay.json")
        JsonReplayWriter().write(diverged, recorded.copy(expected = expected.copy(finalHash = 0x1fL)))
        val otherContent = file("content.replay.json")
        JsonReplayWriter().write(
            otherContent,
            recorded.copy(fingerprints = recorded.fingerprints.copy(contentSha256 = "0".repeat(64))),
        )

        val verify = cli("verify", replay, diverged, otherContent)

        assertEquals(1, verify.code)
        assertEquals(
            listOf(
                "OK $replay",
                "DIVERGED $diverged tick=${expected.endTick} expected=000000000000001f " +
                    "actual=${hex(expected.finalHash)}",
                "FINGERPRINT_MISMATCH $otherContent content",
            ),
            verify.out,
        )
    }

    @Test
    fun `verify warns about another engine version, then gives the verdict`() {
        val (_, replay) = recordedRun()
        val older = file("older.replay.json")
        JsonReplayWriter().write(older, JsonReplayReader().read(replay).copy(engineVersion = "0.0.1"))

        val verify = cli("verify", older)

        assertEquals(0, verify.code)
        assertEquals(listOf("WARN $older engineVersion=0.0.1→${EngineVersion.value}", "OK $older"), verify.out)
    }

    @Test
    fun `golden writes the replay of a scenario under the goldens of the data root`() {
        val data = dir.resolve("data")
        for (folder in listOf("units", "arenas", "scenarios")) {
            Path.of("data", folder).toFile().copyRecursively(data.resolve(folder).toFile())
        }

        val golden = cli("golden", SCENARIO, "--data", data.toString())

        val written = data.resolve("goldens/$SCENARIO.replay.json")
        val expected = assertNotNull(JsonReplayReader().read(written.toString()).expected)
        assertEquals(0, golden.code)
        assertEquals(
            listOf("GOLDEN $written endTick=${expected.endTick} hash=${hex(expected.finalHash)}"),
            golden.out,
        )
    }

    @Test
    fun `bench prints its line and returns 1 below 1000 ticks played`() {
        val bench = cli("bench", "--scenario", SCENARIO, "--ticks", "20", "--warmup", "0", "--runs", "2")

        assertEquals(1, bench.code)
        val line = bench.out.single()
        assertTrue(Regex("""BENCH scenario=$SCENARIO ticks=20 ms_per_tick_median=\d+\.\d{4}""").matches(line), line)
    }

    @Test
    fun `an unknown scenario is an error of its file`() {
        val run = cli("run", "--scenario", "nope")

        assertEquals(2, run.code)
        assertEquals(listOf("ERROR scenarios/nope.yaml: unknown scenario 'nope'"), run.err)
    }

    @Test
    fun `a missing option is an error of that option`() {
        val run = cli("run")

        assertEquals(2, run.code)
        assertEquals(listOf("ERROR --scenario: missing option --scenario"), run.err)
    }

    @Test
    fun `a command line without a command is an error`() {
        val none = cli()

        assertEquals(2, none.code)
        assertEquals(listOf("ERROR command: missing command"), none.err)
    }

    @Test
    fun `verifying a replay without expected outcome is an error of that file`() {
        val (_, replay) = recordedRun()
        val open = file("open.replay.json")
        JsonReplayWriter().write(open, JsonReplayReader().read(replay).copy(expected = null))

        val verify = cli("verify", open)

        assertEquals(2, verify.code)
        assertEquals(listOf("ERROR $open: the replay has no expected outcome"), verify.err)
    }

    @Test
    fun `a replay that is not JSON is an error of that file`() {
        val broken = file("broken.replay.json").also { Files.writeString(Path.of(it), "{") }

        val replay = cli("replay", broken)

        assertEquals(2, replay.code)
        // kotlinx-serialization explains the parse error over several lines: the ERROR line comes first.
        assertTrue(replay.err.first().startsWith("ERROR $broken: invalid JSON"), replay.err.first())
    }

    @Test
    fun `a trace that cannot be written is an error of its path`() {
        val notADirectory = file("plain-file").also { Files.writeString(Path.of(it), "") }

        val run = cli("run", "--scenario", SCENARIO, "--trace", "$notADirectory/trace.jsonl")

        assertEquals(2, run.code)
        assertTrue(run.err.single().startsWith("ERROR $notADirectory: "), run.err.single())
    }

    private companion object {
        const val SCENARIO = "pikemen-vs-troll"
        const val HEX = 16
        const val HASH_DIGITS = 16
        val RESULT = Regex("""RESULT winner=(red|blue|draw) reason=(elimination|timeout) tick=\d+ hash=[0-9a-f]{16}""")
    }
}
