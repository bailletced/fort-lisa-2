package fortlisa.battle.infra.content

import fortlisa.battle.application.replay.ReplayFormat
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.def.ArmyEntry
import fortlisa.battle.domain.def.ScenarioDef

/** `data/scenarios/<id>.yaml` → [ScenarioDef] (data-formats.md §Scénario). References are checked by the catalog. */
internal object ScenarioYaml {
    val ID = Regex("[a-z0-9-]+")
    private const val DEFAULT_MAX_TICKS = 6000
    private val MAX_TICKS_BOUND = Bound.between(1.0, ReplayFormat.LAST_START_TICK.toDouble())
    private const val DEFAULT_SPACING = 1.0
    private const val AT_ARITY = 2

    fun read(fields: YamlFields): ScenarioDef {
        fields.allowOnly(listOf("id", "arena", "seed", "maxTicks", "armies"))
        val id = fields.required("id").string(ID)
        val arenaId = fields.required("arena").string()
        val seed = fields.required("seed").long()
        val maxTicks = fields.optional("maxTicks")?.int(MAX_TICKS_BOUND) ?: DEFAULT_MAX_TICKS
        val armies = fields.required("armies").fields()
        armies.allowOnly(Team.entries.map { it.name.lowercase() })
        return ScenarioDef(
            id = id,
            arenaId = arenaId,
            seed = seed,
            maxTicks = maxTicks,
            armies = Team.entries.associateWith { readArmy(armies, it.name.lowercase()) },
        )
    }

    private fun readArmy(armies: YamlFields, team: String): List<ArmyEntry> {
        val items = armies.required(team).items()
        if (items.isEmpty()) armies.fail(armies.keyPath(team), "at least one army entry is required")
        return items.map { readEntry(it.fields()) }
    }

    private fun readEntry(entry: YamlFields): ArmyEntry {
        entry.allowOnly(listOf("unit", "at", "count", "rows", "spacing"))
        val unit = entry.required("unit").string()
        val at = entry.required("at").items()
        if (at.size != AT_ARITY) entry.fail(entry.keyPath("at"), "expected [x, z], got ${at.size} values")
        val count = entry.optional("count")?.int(Bound.atLeast(1.0)) ?: 1
        return ArmyEntry(
            unit = unit,
            atX = at[0].double(),
            atZ = at[1].double(),
            count = count,
            rows = entry.optional("rows")?.int(Bound.between(1.0, count.toDouble())) ?: 1,
            spacing = entry.optional("spacing")?.double(Bound.above(0.0)) ?: DEFAULT_SPACING,
        )
    }
}
