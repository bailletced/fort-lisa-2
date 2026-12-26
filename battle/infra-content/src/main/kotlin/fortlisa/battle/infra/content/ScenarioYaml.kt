package fortlisa.battle.infra.content

import fortlisa.battle.application.replay.ReplayFormat
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.def.ArmyEntry
import fortlisa.battle.domain.def.HeroDef
import fortlisa.battle.domain.def.PlaceDef
import fortlisa.battle.domain.def.ScenarioDef
import fortlisa.battle.domain.def.SiegeDef
import fortlisa.battle.domain.def.WaveDef

/** `data/scenarios/<id>.yaml` → [ScenarioDef] (data-formats.md §Scénario). References are checked by the catalog. */
internal object ScenarioYaml {
    val ID = Regex("[a-z0-9-]+")
    private const val DEFAULT_MAX_TICKS = 6000
    private val MAX_TICKS_BOUND = Bound.between(1.0, ReplayFormat.LAST_START_TICK.toDouble())
    private const val DEFAULT_SPACING = 1.0
    private const val AT_ARITY = 2

    fun read(fields: YamlFields): ScenarioDef {
        fields.allowOnly(listOf("id", "arena", "seed", "maxTicks", "armies", "siege"))
        val id = fields.required("id").string(ID)
        val arenaId = fields.required("arena").string()
        val seed = fields.required("seed").long()
        val maxTicks = fields.optional("maxTicks")?.int(MAX_TICKS_BOUND) ?: DEFAULT_MAX_TICKS
        val armies = fields.required("armies").fields()
        armies.allowOnly(Team.entries.map { it.name.lowercase() })
        val siege = fields.optional("siege")?.fields()?.let(::readSiege)
        return ScenarioDef(
            id = id,
            arenaId = arenaId,
            seed = seed,
            maxTicks = maxTicks,
            // The attackers of a siege may all come in its waves.
            armies = Team.entries.associateWith { team ->
                readArmy(armies, team.name.lowercase(), mayBeEmpty = siege != null && team == SiegeDef.ATTACKERS)
            },
            siege = siege,
        )
    }

    private fun readSiege(siege: YamlFields): SiegeDef {
        siege.allowOnly(listOf("banner", "hero", "waves", "dwelling"))
        val waves = siege.required("waves").items()
        if (waves.isEmpty()) siege.fail(siege.keyPath("waves"), "at least one wave is required")
        return SiegeDef(
            banner = siege.required("banner").string(),
            hero = readHero(siege.required("hero").fields()),
            waves = waves.map { readWave(it.fields()) },
            dwelling = siege.optional("dwelling")?.fields()?.let(DwellingYaml::read),
        )
    }

    private fun readHero(hero: YamlFields): HeroDef {
        hero.allowOnly(listOf("unit", "at", "respawnTicks"))
        return HeroDef(
            unit = hero.required("unit").string(),
            at = readPlace(hero.required("at")),
            respawnTicks = hero.required("respawnTicks").int(Bound.atLeast(0.0)),
        )
    }

    private fun readWave(wave: YamlFields): WaveDef {
        wave.allowOnly(listOf("restTicks", "army"))
        return WaveDef(wave.required("restTicks").int(Bound.atLeast(0.0)), readArmy(wave, "army", mayBeEmpty = false))
    }

    fun readArmy(parent: YamlFields, key: String, mayBeEmpty: Boolean): List<ArmyEntry> {
        val items = parent.required(key).items()
        if (items.isEmpty() && !mayBeEmpty) parent.fail(parent.keyPath(key), "at least one army entry is required")
        return items.map { readEntry(it.fields()) }
    }

    /** `[x, z]`. */
    fun readPlace(at: YamlValue): PlaceDef {
        val numbers = at.items()
        if (numbers.size != AT_ARITY) at.fail("expected [x, z], got ${numbers.size} values")
        return PlaceDef(numbers[0].double(), numbers[1].double())
    }

    private fun readEntry(entry: YamlFields): ArmyEntry {
        entry.allowOnly(listOf("unit", "at", "count", "rows", "spacing"))
        val unit = entry.required("unit").string()
        val at = readPlace(entry.required("at"))
        val count = entry.optional("count")?.int(Bound.atLeast(1.0)) ?: 1
        return ArmyEntry(
            unit = unit,
            atX = at.x,
            atZ = at.z,
            count = count,
            rows = entry.optional("rows")?.int(Bound.between(1.0, count.toDouble())) ?: 1,
            spacing = entry.optional("spacing")?.double(Bound.above(0.0)) ?: DEFAULT_SPACING,
        )
    }
}
