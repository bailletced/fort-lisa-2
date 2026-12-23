package fortlisa.battle.infra.trace

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray

/** A tuple of the trace (data-formats.md §Trace): a JSON array of strings, numbers, nulls and JSON elements. */
internal fun tuple(vararg items: Any?): JsonArray = buildJsonArray {
    for (item in items) {
        add(
            when (item) {
                null -> JsonNull
                is JsonElement -> item
                is String -> JsonPrimitive(item)
                is Number -> JsonPrimitive(item)
                else -> throw IllegalArgumentException("not a JSON value: $item")
            },
        )
    }
}
