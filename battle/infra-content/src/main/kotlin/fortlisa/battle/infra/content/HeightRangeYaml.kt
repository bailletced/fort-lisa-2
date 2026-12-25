package fortlisa.battle.infra.content

import fortlisa.battle.domain.def.HeightRange

/** The key `heightRange` of an ability (data-formats.md §Unité). */
internal object HeightRangeYaml {
    /** Null if the ability says nothing of it. */
    fun read(ability: YamlFields): HeightRange? {
        val range = ability.optional("heightRange")?.fields() ?: return null
        range.allowOnly(listOf("up", "down"))
        return HeightRange(
            up = range.required("up").double(Bound.atLeast(0.0)),
            down = range.required("down").double(Bound.atLeast(0.0)),
        )
    }
}
