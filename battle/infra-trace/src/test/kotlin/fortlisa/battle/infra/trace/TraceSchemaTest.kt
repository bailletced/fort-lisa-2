package fortlisa.battle.infra.trace

import com.networknt.schema.InputFormat
import com.networknt.schema.Schema
import com.networknt.schema.SchemaRegistry
import com.networknt.schema.SpecificationVersion
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** C3: traces are valid against trace-v1.schema.json. J0 checks a hand-written trace; stream D adds written ones. */
class TraceSchemaTest {
    private val schema: Schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
        .getSchema(resource("/trace-v1.schema.json"), InputFormat.JSON)

    private fun resource(path: String): String =
        checkNotNull(javaClass.getResourceAsStream(path)) { "missing resource $path" }.use {
            it.readBytes().decodeToString()
        }

    private fun errors(line: String): List<String> = schema.validate(line, InputFormat.JSON).map { it.toString() }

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
    fun `a trace stopped before the end has no end line, and the schema allows it`() {
        val tick = """{"type":"tick","t":5,"phase":"battle","h":"0123456789abcdef","u":[],"p":[],"e":[]}"""

        assertEquals(emptyList(), errors(tick))
    }

    private companion object {
        const val TYPE_KEY = """"type":""""
        const val EMPTY_EVENTS = """"e":[]"""
    }
}
