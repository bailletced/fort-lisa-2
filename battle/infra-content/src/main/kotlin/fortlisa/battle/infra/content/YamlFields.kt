package fortlisa.battle.infra.content

import com.charleskorn.kaml.YamlList
import com.charleskorn.kaml.YamlMap
import com.charleskorn.kaml.YamlNode
import com.charleskorn.kaml.YamlNull
import com.charleskorn.kaml.YamlScalar
import fortlisa.battle.application.reader.ContentException

/**
 * One YAML mapping of a content file, read strictly (data-formats.md §Règles communes): every problem is a
 * [ContentException] naming the file and the key path (`abilities[0].windupTicks`).
 * A key written with a null value (`hp:` or `hp: null`) counts as absent.
 */
internal class YamlFields(val file: String, private val path: String, map: YamlMap) {
    private val nodes: Map<String, YamlNode> = map.entries.entries.associate { (key, node) -> key.content to node }

    /** In file order. */
    val keys: Set<String> get() = nodes.keys

    fun keyPath(key: String): String = if (path.isEmpty()) key else "$path.$key"

    fun fail(keyPath: String?, message: String): Nothing = failIn(file, keyPath, message)

    /** The first key, in file order, outside [allowed] is an error. */
    fun allowOnly(allowed: Collection<String>) {
        val unknown = nodes.keys.firstOrNull { it !in allowed } ?: return
        fail(keyPath(unknown), "unknown key")
    }

    /** Written in the file, even with a null value. */
    fun contains(key: String): Boolean = key in nodes

    fun required(key: String): YamlValue = optional(key) ?: fail(keyPath(key), "required key missing")

    fun optional(key: String): YamlValue? = when (val node = nodes[key]) {
        null, is YamlNull -> null
        else -> YamlValue(file, keyPath(key), node)
    }

    /** An optional mapping from a closed set to numbers, in the declaration order of [entries] (not the file order). */
    fun <E : Enum<E>> enumDoubles(key: String, entries: List<E>, what: String, bound: Bound): Map<E, Double> {
        val fields = optional(key)?.fields() ?: return emptyMap()
        val byEntry = fields.nodes.keys.associate { name ->
            val entry = enumOf(entries, name) ?: fields.fail(fields.keyPath(name), unknownEnum(entries, what, name))
            entry to fields.required(name).double(bound)
        }
        return entries.filter { it in byEntry }.associateWith { byEntry.getValue(it) }
    }
}

/** A non-null value of a content file, at [keyPath]. */
internal class YamlValue(private val file: String, val keyPath: String, private val node: YamlNode) {
    fun fail(message: String): Nothing = failIn(file, keyPath, message)

    fun fields(): YamlFields = (node as? YamlMap)
        ?.let { YamlFields(file, keyPath, it) }
        ?: failIn(file, keyPath, "expected a mapping")

    /** The items of a list, each with its key path (`armies.red[2]`). */
    fun items(): List<YamlValue> = (node as? YamlList)
        ?.items
        ?.mapIndexed { index, item -> YamlValue(file, "$keyPath[$index]", item) }
        ?: failIn(file, keyPath, "expected a list")

    fun string(pattern: Regex? = null, patternText: String = pattern.toString()): String {
        val text = scalar()
        if (pattern != null && !pattern.matches(text)) failIn(file, keyPath, "'$text' does not match $patternText")
        return text
    }

    fun int(bound: Bound = Bound.ANY): Int {
        val text = scalar()
        val value = text.takeIf { INTEGER.matches(it) }?.toIntOrNull()
            ?: failIn(file, keyPath, "expected an integer, got '$text'")
        return value.also { checkBound(it.toDouble(), bound) }
    }

    fun long(): Long {
        val text = scalar()
        return text.takeIf { INTEGER.matches(it) }?.toLongOrNull()
            ?: failIn(file, keyPath, "expected an integer, got '$text'")
    }

    fun double(bound: Bound = Bound.ANY): Double {
        val text = scalar()
        val value = text.takeIf { DECIMAL.matches(it) }?.toDoubleOrNull()?.takeIf { it.isFinite() }
            ?: failIn(file, keyPath, "expected a number, got '$text'")
        return value.also { checkBound(it, bound) }
    }

    /** A value of a closed set (data-formats.md: enum texts are the lowercase names). */
    fun boolean(): Boolean =
        scalar().toBooleanStrictOrNull() ?: failIn(file, keyPath, "expected true or false")

    fun <E : Enum<E>> enumValue(entries: List<E>, what: String): E {
        val text = scalar()
        return enumOf(entries, text) ?: failIn(file, keyPath, unknownEnum(entries, what, text))
    }

    private fun checkBound(value: Double, bound: Bound) {
        if (!bound.test(value)) failIn(file, keyPath, "must be ${bound.text}, got ${Bound.format(value)}")
    }

    private fun scalar(): String = (node as? YamlScalar)?.content ?: failIn(file, keyPath, "expected a scalar")

    private companion object {
        // Plain YAML numbers only: Kotlin's parsers would also accept "NaN", "1d" or "0x1p3".
        val INTEGER = Regex("[-+]?[0-9]+")
        val DECIMAL = Regex("[-+]?[0-9]+(\\.[0-9]+)?([eE][-+]?[0-9]+)?")
    }
}

/** The single way content problems are raised: the message starts with the file and the key path. */
internal fun failIn(file: String, keyPath: String?, message: String, cause: Throwable? = null): Nothing {
    val error = ContentException(file, keyPath, listOfNotNull(file, keyPath, message).joinToString(": "))
    throw error.apply { if (cause != null) initCause(cause) }
}

private fun <E : Enum<E>> enumOf(entries: List<E>, text: String): E? = entries.firstOrNull {
    it.name.lowercase() == text
}

private fun <E : Enum<E>> unknownEnum(entries: List<E>, what: String, text: String): String =
    "unknown $what '$text' (expected one of ${entries.joinToString { it.name.lowercase() }})"
