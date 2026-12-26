package fortlisa.battle.infra.content

import fortlisa.battle.domain.def.ArmyEntry
import fortlisa.battle.domain.def.DwellingDef
import fortlisa.battle.domain.def.RuinDef
import fortlisa.battle.domain.def.WeaponDef

/** `siege.dwelling` of a scenario → [DwellingDef] (data-formats.md §Scénario). */
internal object DwellingYaml {
    private val RUIN = Regex("[a-z_]+")

    fun read(dwelling: YamlFields): DwellingDef {
        dwelling.allowOnly(
            listOf(
                "hearth", "companion", "shards", "hiddenShards", "garrison", "lurkers", "ruins", "weapons",
                "altars",
            ),
        )
        return DwellingDef(
            hearth = dwelling.required("hearth").string(),
            companion = ScenarioYaml.readHero(dwelling.required("companion").fields()),
            shards = dwelling.required("shards").int(Bound.atLeast(0.0)),
            hiddenShards = dwelling.optional("hiddenShards")?.items().orEmpty().map(ScenarioYaml::readPlace),
            garrison = readArmy(dwelling, "garrison"),
            lurkers = readArmy(dwelling, "lurkers"),
            ruins = readRuins(dwelling),
            weapons = dwelling.optional("weapons")?.items().orEmpty().map { readWeapon(it.fields()) },
            altars = dwelling.required("altars").items().map(ScenarioYaml::readPlace),
        )
    }

    private fun readArmy(fields: YamlFields, key: String): List<ArmyEntry> =
        if (fields.contains(key)) ScenarioYaml.readArmy(fields, key, mayBeEmpty = false) else emptyList()

    private fun readRuins(dwelling: YamlFields): List<RuinDef> {
        val ruins = dwelling.optional("ruins")?.items().orEmpty().map { readRuin(it.fields()) }
        val twin = ruins.groupBy { it.id }.values.firstOrNull { it.size > 1 }?.first()
        if (twin != null) dwelling.fail(dwelling.keyPath("ruins"), "two ruins are named '${twin.id}'")
        return ruins
    }

    private fun readRuin(ruin: YamlFields): RuinDef {
        ruin.allowOnly(listOf("id", "at", "terrain", "garrison"))
        return RuinDef(
            id = ruin.required("id").string(RUIN),
            at = ScenarioYaml.readPlace(ruin.required("at")),
            terrain = ArenaYaml.readTerrain(ruin),
            garrison = readArmy(ruin, "garrison"),
        )
    }

    private fun readWeapon(weapon: YamlFields): WeaponDef {
        weapon.allowOnly(listOf("ability", "at"))
        return WeaponDef(weapon.required("ability").string(), ScenarioYaml.readPlace(weapon.required("at")))
    }
}
