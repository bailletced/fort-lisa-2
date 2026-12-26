package fortlisa.battle.infra.content

import fortlisa.battle.domain.def.BehaviorDef
import fortlisa.battle.domain.def.EnemyCondition
import fortlisa.battle.domain.def.PerceptionDef

/** The keys `perception` and `behaviors` of a unit (data-formats.md §Comportements). */
internal object BehaviorYaml {
    private const val ENGAGE = "engage"
    private const val AVOID = "avoid"
    private const val ADVANCE = "advance"
    private const val LEAD = "lead"
    private const val OBEY = "obey"
    private const val HOLD = "hold"
    private val BEHAVIORS = listOf(ENGAGE, AVOID, ADVANCE, LEAD, OBEY, HOLD)

    fun readPerception(unit: YamlFields): PerceptionDef? {
        val perception = unit.optional("perception")?.fields() ?: return null
        perception.allowOnly(listOf("radius", "leash", "alarm"))
        val radius = perception.required("radius").double(Bound.above(0.0))
        val leash = perception.required("leash").double(
            Bound("≥ radius (${Bound.format(radius)})") { it >= radius },
        )
        return PerceptionDef(radius, leash, alarm = perception.optional("alarm")?.double(Bound.atLeast(0.0)) ?: 0.0)
    }

    fun readBehaviors(unit: YamlFields): List<BehaviorDef> {
        val items = unit.optional("behaviors")?.items() ?: return BehaviorDef.DEFAULT
        if (items.isEmpty()) unit.fail(unit.keyPath("behaviors"), "at least one behavior is required")
        val behaviors = items.map { readBehavior(it.fields()) }
        behaviors.forEachIndexed { index, behavior ->
            val reason = refusal(behavior, before = behaviors.take(index))
            if (reason != null) unit.fail(items[index].keyPath, reason)
        }
        return behaviors
    }

    /** Why [behavior] makes no sense after those [before] it; null if it does. */
    private fun refusal(behavior: BehaviorDef, before: List<BehaviorDef>): String? {
        val condition = conditionOf(behavior)
        return when {
            BehaviorDef.Hold in before -> "never reached: hold is always valid"

            condition != null && before.any { conditionOf(it) == condition } ->
                "never reached: the same condition comes first"

            leadsSomewhere(behavior) && before.any(::leadsSomewhere) -> "only one advance, lead or obey is allowed"

            else -> null
        }
    }

    private fun leadsSomewhere(behavior: BehaviorDef): Boolean =
        behavior.placeId != null || behavior == BehaviorDef.Obey

    private fun conditionOf(behavior: BehaviorDef): EnemyCondition? = when (behavior) {
        is BehaviorDef.Engage -> behavior.condition
        is BehaviorDef.Avoid -> behavior.condition
        is BehaviorDef.Advance, is BehaviorDef.Lead, BehaviorDef.Obey, BehaviorDef.Hold -> null
    }

    private fun readBehavior(behavior: YamlFields): BehaviorDef = when (val name = behavior.required("do").string()) {
        ENGAGE -> BehaviorDef.Engage(readCondition(behavior))

        AVOID -> BehaviorDef.Avoid(readCondition(behavior))

        ADVANCE -> BehaviorDef.Advance(readPlaceId(behavior))

        LEAD -> BehaviorDef.Lead(readPlaceId(behavior))

        OBEY -> {
            behavior.allowOnly(listOf("do"))
            BehaviorDef.Obey
        }

        HOLD -> {
            behavior.allowOnly(listOf("do"))
            BehaviorDef.Hold
        }

        else -> behavior.fail(
            behavior.keyPath("do"),
            "unknown behavior '$name' (expected one of ${BEHAVIORS.joinToString()})",
        )
    }

    private fun readPlaceId(behavior: YamlFields): String {
        behavior.allowOnly(listOf("do", "to"))
        return behavior.required("to").string(ArenaYaml.PLACE)
    }

    private fun readCondition(behavior: YamlFields): EnemyCondition {
        behavior.allowOnly(listOf("do", "when"))
        return behavior.required("when").enumValue(EnemyCondition.entries, "condition")
    }
}
