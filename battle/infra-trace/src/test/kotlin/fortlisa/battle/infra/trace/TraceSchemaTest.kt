package fortlisa.battle.infra.trace

import com.networknt.schema.InputFormat
import com.networknt.schema.Schema
import com.networknt.schema.SchemaRegistry
import com.networknt.schema.SpecificationVersion
import fortlisa.battle.application.reader.Fingerprints
import fortlisa.battle.application.reader.ResolvedScenario
import fortlisa.battle.application.session.MatchSession
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.StartBattle
import fortlisa.battle.domain.fixtures.TestDefinitions
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.GZIPInputStream
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** C3: traces are valid against trace-v1.schema.json: the hand-written one of J0, the generated ones, written ones. */
class TraceSchemaTest {
    @TempDir
    lateinit var dir: Path

    private val scenario = ResolvedScenario(
        TestDefinitions.mixed(),
        Fingerprints("a".repeat(SHA_DIGITS), "b".repeat(SHA_DIGITS), "c".repeat(SHA_DIGITS)),
    )

    private val schema: Schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
        .getSchema(resource("/trace-v1.schema.json"), InputFormat.JSON)

    private fun resource(path: String): String =
        checkNotNull(javaClass.getResourceAsStream(path)) { "missing resource $path" }.use {
            it.readBytes().decodeToString()
        }

    private fun errors(line: String): List<String> = schema.validate(line, InputFormat.JSON).map { it.toString() }

    private fun assertValid(lines: List<String>) =
        lines.forEachIndexed { index, line -> assertEquals(emptyList(), errors(line), "line ${index + 1}") }

    private fun types(lines: List<String>): List<String> = lines.map {
        it.substringAfter(TYPE_KEY).substringBefore('"')
    }

    @Test
    fun `a written trace is valid, with a debug line after every tick line and the end line last`() {
        val path = dir.resolve("mixed.jsonl")
        val session = MatchSession(
            scenario,
            seed = 1,
            engineVersion = "0.1.0",
            debug = true,
            trace = JsonlTraceSink(path),
        )
        session.submit(StartBattle(0))
        repeat(BATTLE_TICKS) { session.step() }
        session.stopTrace()
        val ended = MatchSession(
            ResolvedScenario(TestDefinitions.duel(maxTicks = 3), scenario.fingerprints),
            seed = 1,
            engineVersion = "0.1.0",
            debug = true,
            trace = JsonlTraceSink(dir.resolve("duel.jsonl")),
        )
        ended.submit(StartBattle(0))
        while (ended.match.phase != MatchPhase.ENDED) ended.step()

        val lines = Files.readAllLines(path)
        val duel = Files.readAllLines(dir.resolve("duel.jsonl"))

        assertEquals(listOf("header") + List(BATTLE_TICKS) { listOf("tick", "debug") }.flatten(), types(lines))
        assertValid(lines)
        assertEquals(listOf("header", "tick", "debug", "tick", "debug", "tick", "debug", "end"), types(duel))
        assertValid(duel)
    }

    @Test
    fun `a trace started mid-match is valid, with firstTick above 0 and no end line once stopped`() {
        val path = dir.resolve("late.jsonl.gz")
        val session = MatchSession(scenario, seed = 1, engineVersion = "0.1.0")
        session.submit(StartBattle(0))
        repeat(BATTLE_TICKS) { session.step() }

        session.startTrace(JsonlTraceSink(path))
        repeat(2) { session.step() }
        session.stopTrace()

        val lines = GZIPInputStream(Files.newInputStream(path)).use { it.readBytes() }.decodeToString().lines()
            .filter { it.isNotBlank() }
        assertEquals(listOf("header", "tick", "tick"), types(lines))
        assertTrue(lines.first().contains(""""firstTick":$BATTLE_TICKS,"""))
        assertValid(lines)
    }

    @Test
    fun `every shared fixture is valid`() {
        val fixtures = Path.of(checkNotNull(javaClass.getResource("/fixtures")).toURI()).listDirectoryEntries("*.jsonl")

        for (fixture in fixtures) {
            Files.readAllLines(fixture).forEachIndexed { index, line ->
                assertEquals(emptyList(), errors(line), "${fixture.name}, line ${index + 1}")
            }
        }
    }

    @Test
    fun `every line of the hand-written minimal trace is valid`() {
        val lines = resource("/fixtures/minimal.jsonl").lines().filter { it.isNotBlank() }

        assertEquals(
            listOf("header", "tick", "tick", "debug", "tick", "end"),
            lines.map { it.substringAfter(TYPE_KEY).substringBefore('"') },
        )
        lines.forEachIndexed { index, line -> assertEquals(emptyList(), errors(line), "line ${index + 1}") }
    }

    @Test
    fun `a header with another tuple schema is refused`() {
        val header = resource("/fixtures/minimal.jsonl").lines().first().replace(
            "\"animationStartTick\"]",
            "\"animStart\"]",
        )

        assertTrue(errors(header).isNotEmpty())
    }

    @Test
    fun `an unknown event, field or phase is refused`() {
        val base = """{"type":"tick","t":0,"phase":"deploy","h":"0123456789abcdef","u":[],"p":[],"e":[]}"""

        assertEquals(emptyList(), errors(base))
        assertTrue(errors(base.replace(EMPTY_EVENTS, """"e":[["Teleported",1]]""")).isNotEmpty())
        assertTrue(errors(base.replace(EMPTY_EVENTS, """"e":[],"extra":1""")).isNotEmpty())
        assertTrue(errors(base.replace("deploy", "paused")).isNotEmpty())
        assertTrue(errors(base.replace("0123456789abcdef", "0123")).isNotEmpty())
    }

    @Test
    fun `a header of a recording started mid-match has firstTick above 0, never below`() {
        val header = resource("/fixtures/minimal.jsonl").lines().first()

        assertEquals(emptyList(), errors(header.replace(""""firstTick":0""", """"firstTick":120""")))
        assertTrue(errors(header.replace(""""firstTick":0""", """"firstTick":-1""")).isNotEmpty())
    }

    private companion object {
        const val TYPE_KEY = """"type":""""
        const val EMPTY_EVENTS = """"e":[]"""
        const val SHA_DIGITS = 64
        const val BATTLE_TICKS = 30
    }
}
