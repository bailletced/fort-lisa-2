package fortlisa.battle.infra.trace

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** One JSON object of a file, read strictly: every problem is a ContentException naming the file and the key path. */
internal class JsonFields private constructor(
    private val file: String,
    private val path: String,
    private val members: Map<String, JsonElement>,
) {
    val keys: Set<String> get() = members.keys

    fun fail(key: String, message: String): Nothing = failIn(file, keyPath(key), message)

    /** The raw element of a required key. */
    fun required(key: String): JsonElement = members[key] ?: fail(key, "required key missing")

    fun child(key: String, allowed: Set<String>): JsonFields = of(file, keyPath(key), required(key), allowed)

    /** An object whose keys are data, such as `expected.hashes`. */
    fun childWithAnyKeys(key: String): JsonFields = of(file, keyPath(key), required(key), allowed = null)

    /** Null when the key is absent or null. */
    fun childOrNull(key: String, allowed: Set<String>): JsonFields? =
        members[key]?.takeUnless { it is JsonNull }?.let { of(file, keyPath(key), it, allowed) }

    /** Objects whose keys are not checked yet: see [allowOnly]. */
    fun children(key: String): List<JsonFields> {
        val array = required(key) as? JsonArray ?: fail(key, "expected a list")
        return array.mapIndexed { index, element -> of(file, "${keyPath(key)}[$index]", element, allowed = null) }
    }

    fun string(key: String): String = primitive(key).takeIf { it.isString }?.content ?: fail(key, "expected a string")

    fun long(key: String): Long =
        primitive(key).takeUnless { it.isString }?.content?.toLongOrNull() ?: fail(key, "expected an integer")

    fun int(key: String): Int =
        long(key).takeIf { it in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt() ?: fail(key, "integer out of range")

    private fun primitive(key: String): JsonPrimitive =
        required(key).takeUnless { it is JsonNull } as? JsonPrimitive ?: fail(key, "expected a value")

    private fun keyPath(key: String) = if (path.isEmpty()) key else "$path.$key"

    companion object {
        /** The root object of [file], with only the [allowed] keys. */
        fun root(file: String, element: JsonElement, allowed: Set<String>): JsonFields = of(file, "", element, allowed)

        /** [allowed] = null accepts any key: [childWithAnyKeys] and [children] pass it. */
        private fun of(file: String, path: String, element: JsonElement, allowed: Set<String>?): JsonFields {
            val members = element as? JsonObject ?: failIn(file, path.ifEmpty { null }, "expected an object")
            val unknown = allowed?.let { keys -> members.keys.firstOrNull { it !in keys } }
            if (unknown != null) failIn(file, if (path.isEmpty()) unknown else "$path.$unknown", "unknown key")
            return JsonFields(file, path, members)
        }
    }
}

internal fun <E : Enum<E>> JsonFields.enum(key: String, entries: List<E>): E {
    val text = string(key)
    return entries.firstOrNull { it.name.lowercase() == text } ?: fail(key, "unknown value '$text'")
}

/** For an object whose keys depend on one of them. */
internal fun JsonFields.allowOnly(allowed: Set<String>) {
    keys.firstOrNull { it !in allowed }?.let { fail(it, "unknown key") }
}

internal fun JsonFields.double(key: String): Double =
    (required(key) as? JsonPrimitive)?.takeUnless { it.isString }?.content?.toDoubleOrNull()?.takeIf { it.isFinite() }
        ?: fail(key, "expected a number")

internal fun JsonFields.isNull(key: String): Boolean = required(key) is JsonNull

internal fun JsonFields.sha256(key: String): String =
    string(key).takeIf { SHA256.matches(it) } ?: fail(key, "expected 64 lowercase hexadecimal digits")

/** A state hash in text form (engine.md §3.4): 16 lowercase hexadecimal digits, unsigned. */
internal fun JsonFields.hash(key: String): Long =
    string(key).takeIf { HASH.matches(it) }?.let { java.lang.Long.parseUnsignedLong(it, HEX) }
        ?: fail(key, "expected 16 lowercase hexadecimal digits")

private const val HEX = 16
private val SHA256 = Regex("[0-9a-f]{64}")
private val HASH = Regex("[0-9a-f]{16}")
