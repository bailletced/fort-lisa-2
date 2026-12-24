package fortlisa.battle.infra.content

import fortlisa.battle.domain.def.BehaviorDef
import fortlisa.battle.domain.def.EnemyCondition
import fortlisa.battle.domain.def.PerceptionDef

/** The keys `perception` and `behaviors` of a unit (data-formats.md §Comportements). */
internal object BehaviorYaml {
    private const val ENGAGE = "engage"
    private const val AVOID = "avoid"
    private const val ADVANCE = "advance"
    private const val HOLD = "hold"
    private val BEHAVIORS = listOf(ENGAGE, AVOID, ADVANCE, HOLD)

    fun readPerception(unit: YamlFields): PerceptionDef? {
        val perception = unit.optional("perception")?.fields() ?: return null
        perception.allowOnly(listOf("radius", "leash"))
        val radius = perception.required("radius").double(Bound.above(0.0))
        val leash = perception.required("leash").double(
            Bound("≥ radius (${Bound.format(radius)})") { it >= radius },
        )
        return PerceptionDef(radius, leash)
    }

    fun readBehaviors(unit: YamlFields): List<BehaviorDef> {
        val items = unit.optional("behaviors")?.items() ?: return DEFAULT
        if (items.isEmpty()) unit.fail(unit.keyPath("behaviors"), "at least one behavior is required")
        val behaviors = items.map { readBehavior(it.fields()) }
        // One destination per unit. A behavior after `hold`, which is always valid, would never be chosen.
        val secondAdvance = behaviors.withIndex().filter { it.value is BehaviorDef.Advance }.drop(1).firstOrNull()
        if (secondAdvance != null) unit.fail(items[secondAdvance.index].keyPath, "only one advance is allowed")
        val hold = behaviors.indexOf(BehaviorDef.Hold)
        if (hold in 0 until behaviors.lastIndex) {
            unit.fail(items[hold + 1].keyPath, "never reached: hold is always valid")
        }
        return behaviors
    }

    private fun readBehavior(behavior: YamlFields): BehaviorDef {
        val name = behavior.required("do").string()
        val keys = when (name) {
            ENGAGE, AVOID -> listOf("do", "when")

            ADVANCE -> listOf("do", "to")

            HOLD -> listOf("do")

            else -> behavior.fail(
                behavior.keyPath("do"),
                "unknown behavior '$name' (expected one of ${BEHAVIORS.joinToString()})",
            )
        }
        behavior.allowOnly(keys)
        return when (name) {
            ENGAGE -> BehaviorDef.Engage(readCondition(behavior))
            AVOID -> BehaviorDef.Avoid(readCondition(behavior))
            ADVANCE -> BehaviorDef.Advance(behavior.required("to").string(ArenaYaml.PLACE))
            else -> BehaviorDef.Hold
        }
    }

    private fun readCondition(behavior: YamlFields): EnemyCondition =
        behavior.required("when").enumValue(EnemyCondition.entries, "condition")

    private val DEFAULT = listOf(BehaviorDef.Engage(EnemyCondition.ENEMY_PERCEIVED))
}
