package fortlisa.battle.infra.content

import fortlisa.battle.application.reader.ContentException
import fortlisa.battle.domain.api.DamageType
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.api.UnitTag
import fortlisa.battle.domain.def.AbilityDef
import fortlisa.battle.domain.def.AnimationSet
import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.def.ArmyEntry
import fortlisa.battle.domain.def.BlazeParams
import fortlisa.battle.domain.def.CellRect
import fortlisa.battle.domain.def.ChargeParams
import fortlisa.battle.domain.def.CleaveParams
import fortlisa.battle.domain.def.DamageDef
import fortlisa.battle.domain.def.DwellingDef
import fortlisa.battle.domain.def.HeightRange
import fortlisa.battle.domain.def.HeroDef
import fortlisa.battle.domain.def.KnockbackDef
import fortlisa.battle.domain.def.MeleeParams
import fortlisa.battle.domain.def.PlaceDef
import fortlisa.battle.domain.def.RangedParams
import fortlisa.battle.domain.def.RuinDef
import fortlisa.battle.domain.def.ScenarioDef
import fortlisa.battle.domain.def.SiegeDef
import fortlisa.battle.domain.def.TargetingDef
import fortlisa.battle.domain.def.Terrain
import fortlisa.battle.domain.def.TerrainZone
import fortlisa.battle.domain.def.TerrorParams
import fortlisa.battle.domain.def.UnitDef
import fortlisa.battle.domain.def.UtilityDef
import fortlisa.battle.domain.def.WaveDef
import fortlisa.battle.domain.def.WeaponDef
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.deleteExisting
import kotlin.io.path.writeBytes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** YAML → definitions (data-formats.md §Unité, §Arène, §Scénario), and the strict cases StrictYamlTest omits. */
class YamlContentCatalogTest {
    @TempDir
    lateinit var root: Path

    private fun catalog() = YamlContentCatalog(
        root,
        ModelValidator(root.resolve("models"), requireModels = false, warn = {}),
    )

    private fun failure(vararg overrides: Pair<String, String>): ContentException {
        ContentFiles.write(root, *overrides)
        return assertFailsWith<ContentException> { catalog().resolve("duel") }
    }

    @Test
    fun `a cleave unit is read with every value of its file`() {
        ContentFiles.write(root)

        val troll = catalog().resolve("duel").definition.unitTypes.single { it.id == "troll" }

        val expected = UnitDef(
            id = "troll", model = "troll", tags = setOf(UnitTag.LARGE), cost = 60,
            hp = 600.0, radius = 1.2, speed = 2.2,
            armor = mapOf(DamageType.HACK to 0.3, DamageType.PIERCE to 0.7, DamageType.CRUSH to 0.1),
            preferredRange = null, targeting = TargetingDef(emptyMap()),
            abilities = listOf(
                AbilityDef(
                    id = "troll_smash", kind = "cleave_knockback", range = 1.5,
                    windupTicks = 14, recoverTicks = 10, cooldownTicks = 50,
                    damage = DamageDef(DamageType.CRUSH, 30.0), bonus = emptyMap(), animation = "smash",
                    utility = UtilityDef(base = 1.0, perExtraTarget = 0.5),
                    params = CleaveParams(arcDegrees = 120.0, maxTargets = 5, knockback = KnockbackDef(3.0, 1.5, 8)),
                ),
            ),
            animations = AnimationSet("idle", "walk", "death", "flee", climb = "climb", swim = "swim"), deathTicks = 40,
        )
        assertEquals(expected, troll)
    }

    @Test
    fun `absent optional keys take the defaults of data-formats md`() {
        val minimal = """
            id: footman
            model: footman
            cost: 10
            hp: 120
            radius: 0.4
            speed: 4.0
            animations: { idle: idle, move: walk, death: death, flee: flee }
            abilities:
              - { id: sword_slash, kind: melee_strike, range: 0.6, windupTicks: 8, recoverTicks: 6,
                  cooldownTicks: 20, damage: { type: hack, base: 16 }, animation: slash }
        """.trimIndent()
        ContentFiles.write(root, "units/footman.yaml" to minimal)

        val footman = catalog().resolve("duel").definition.unitTypes.single { it.id == "footman" }

        assertEquals(emptySet(), footman.tags)
        assertEquals(emptyMap(), footman.armor)
        assertEquals(null, footman.preferredRange)
        assertEquals(TargetingDef(emptyMap()), footman.targeting)
        assertEquals(30, footman.deathTicks)
        val ability = footman.abilities.single()
        assertEquals(emptyMap(), ability.bonus)
        assertEquals(UtilityDef(base = 1.0, perExtraTarget = 0.0), ability.utility)
        assertEquals(MeleeParams, ability.params)
    }

    @Test
    fun `a ranged unit reads its projectile, preferred range, targeting and bonus`() {
        val archer = """
            id: archer
            model: archer
            tags: [ranged, infantry]
            cost: 12
            hp: 70
            radius: 0.35
            speed: 4.2
            preferredRange: 9.0
            targeting: { preferTags: { large: 4.0, infantry: 1.0 } }
            animations: { idle: idle, move: walk, death: death, flee: flee }
            abilities:
              - { id: bow_shot, kind: ranged_shot, range: 10.0, windupTicks: 12, recoverTicks: 8,
                  cooldownTicks: 30, damage: { type: pierce, base: 14 }, bonus: { large: 2.0 }, animation: shoot,
                  projectile: { speed: 20.0 } }
        """.trimIndent()
        ContentFiles.write(root, "units/archer.yaml" to archer)

        val unitTypes = catalog().resolve("duel").definition.unitTypes
        val read = unitTypes.single { it.id == "archer" }

        assertEquals(listOf("archer", "footman", "troll"), unitTypes.map { it.id })
        // Sets and maps follow the declaration order of the enums, not the file order.
        assertEquals(listOf(UnitTag.INFANTRY, UnitTag.RANGED), read.tags.toList())
        assertEquals(listOf(UnitTag.INFANTRY, UnitTag.LARGE), read.targeting.preferTags.keys.toList())
        assertEquals(mapOf(UnitTag.INFANTRY to 1.0, UnitTag.LARGE to 4.0), read.targeting.preferTags)
        assertEquals(9.0, read.preferredRange)
        assertEquals(mapOf(UnitTag.LARGE to 2.0), read.abilities.single().bonus)
        assertEquals(RangedParams(projectileSpeed = 20.0), read.abilities.single().params)
    }

    @Test
    fun `a fire and a chain of blows are read, and a chain leads to a known ability`() {
        val knightHead = ContentFiles.FOOTMAN.replace("id: footman", "id: knight").substringBefore("abilities:")
        fun hero(next: String) = knightHead + """
            |abilities:
            |  - { id: cut, kind: cleave_knockback, range: 2.0, windupTicks: 3, recoverTicks: 5, cooldownTicks: 8,
            |      damage: { type: hack, base: 10 }, animation: slash, arc: 90, maxTargets: 2, next: $next }
            |  - { id: fire, kind: blaze, range: 9.0, windupTicks: 4, recoverTicks: 5, cooldownTicks: 60,
            |      damage: { type: crush, base: 20 }, animation: slash, blaze: { speed: 15, width: 2.5 },
            |      knockback: { distance: 3, height: 1, ticks: 6 } }
        """.trimMargin()

        ContentFiles.write(root, "units/knight.yaml" to hero(next = "fire")) // not deployed: only a hero may be
        val knight = catalog().resolve("duel").definition.unitTypes.single { it.id == "knight" }
        val (cut, fire) = knight.abilities

        assertEquals("fire" to null, cut.next to fire.next)
        assertEquals(CleaveParams(arcDegrees = 90.0, maxTargets = 2, knockback = null), cut.params)
        assertEquals(BlazeParams(speed = 15.0, width = 2.5, KnockbackDef(3.0, 1.0, 6)), fire.params)
        assertEquals("abilities[0].next", failure("units/knight.yaml" to hero(next = "stab")).key)
        val wrong = mapOf(
            ("speed: 15" to "speed: 0") to "abilities[1].blaze.speed",
            ("width: 2.5" to "width: 0") to "abilities[1].blaze.width",
            ("width: 2.5" to "width: 2.5, height: 1") to "abilities[1].blaze.height",
            ("knockback:" to "knockbacks:") to "abilities[1].knockbacks",
        )
        for ((change, key) in wrong) {
            assertEquals(key, failure("units/knight.yaml" to hero("fire").replace(change.first, change.second)).key)
        }
    }

    @Test
    fun `a charge and a wave of terror are read with every value`() {
        ContentFiles.write(root, "units/troll.yaml" to rider())

        val abilities = catalog().resolve("duel").definition.unitTypes.single { it.id == "troll" }.abilities

        assertEquals(
            ChargeParams(
                minRange = 5.0,
                speed = 14.0,
                overrun = 3.0,
                runAnimation = "gallop",
                stopAnimation = "halt",
                knockback = KnockbackDef(3.0, 1.0, 9),
            ),
            abilities[0].params,
        )
        assertEquals(DamageDef(DamageType.CRUSH, 45.0), abilities[0].damage)
        assertEquals(TerrorParams(fearTicks = 80), abilities[1].params)
        assertEquals(null, abilities[1].damage)
    }

    @Test
    fun `a wave of terror takes no damage key, and a charge starts beyond its minimum range`() {
        val damaging = failure("units/troll.yaml" to rider(terror = "fearTicks: 80, damage: { type: crush, base: 1 }"))
        assertEquals("abilities[1].damage", damaging.key)

        val pointBlank = failure("units/troll.yaml" to rider(minRange = "12.0"))
        assertEquals("abilities[0].charge.minRange", pointBlank.key)
    }

    private fun rider(minRange: String = "5.0", terror: String = "fearTicks: 80") = """
        id: troll
        model: troll
        cost: 60
        hp: 600
        radius: 1.2
        speed: 2.2
        animations: { idle: idle, move: walk, death: death, flee: flee }
        abilities:
          - { id: ride_down, kind: charge, range: 12.0, windupTicks: 14, recoverTicks: 10,
              cooldownTicks: 200, damage: { type: crush, base: 45 }, animation: rear,
              charge: { minRange: $minRange, speed: 14.0, overrun: 3.0, run: gallop, stop: halt },
              knockback: { distance: 3.0, height: 1.0, ticks: 9 } }
          - { id: terror, kind: terror_wave, range: 10.0, windupTicks: 14, recoverTicks: 10,
              cooldownTicks: 300, animation: scream, $terror }
    """.trimIndent()

    @Test
    fun `an ability says how far it goes up and down, else its kind does`() {
        fun rangeOf(yaml: String, kind: String = "melee_strike"): HeightRange {
            val footman = ContentFiles.FOOTMAN.replace("animation: slash", "animation: slash$yaml")
                .replace("kind: melee_strike", "kind: $kind")
            ContentFiles.write(root, "units/footman.yaml" to footman)
            return catalog().resolve("duel").definition.unitTypes.first { it.id == "footman" }.abilities[0].heightRange
        }

        assertEquals(HeightRange.ARMS_LENGTH, rangeOf(""))
        assertEquals(HeightRange.UNLIMITED, rangeOf(", projectile: { speed: 20.0 }", kind = "ranged_shot"))
        assertEquals(HeightRange(up = 0.0, down = 6.0), rangeOf(", heightRange: { up: 0, down: 6 }"))
        val wrong = mapOf(
            ", heightRange: { up: 1 }" to "abilities[0].heightRange.down",
            ", heightRange: { up: -1, down: 6 }" to "abilities[0].heightRange.up",
            ", heightRange: { up: 1, down: 1, side: 1 }" to "abilities[0].heightRange.side",
        )
        for ((yaml, key) in wrong) {
            assertEquals(key, assertFailsWith<ContentException>(yaml) { rangeOf(yaml) }.key, yaml)
        }
    }

    @Test
    fun `the arena and the scenario are read with their defaults`() {
        ContentFiles.write(root)

        val definition = catalog().resolve("duel").definition

        val zones = mapOf(Team.RED to CellRect(2, 18, 2, 37), Team.BLUE to CellRect(45, 61, 2, 37))
        assertEquals(ArenaDef("flat-small", 64, 40, 64, "grass_block", "stone_bricks", 2, zones), definition.arena)
        val armies = mapOf(
            Team.RED to listOf(ArmyEntry("footman", 12.0, 20.0, count = 3, rows = 1, spacing = 1.0)),
            Team.BLUE to listOf(ArmyEntry("troll", 52.0, 20.0, count = 1, rows = 1, spacing = 1.0)),
        )
        assertEquals(ScenarioDef("duel", "flat-small", seed = 1, maxTicks = 6000, armies = armies), definition.scenario)
    }

    @Test
    fun `scenario ids are the scenario files, sorted`() {
        ContentFiles.write(
            root,
            "scenarios/zulu.yaml" to ContentFiles.DUEL.replace("id: duel", "id: zulu"),
            "scenarios/alpha.yaml" to ContentFiles.DUEL.replace("id: duel", "id: alpha"),
            "scenarios/notes.txt" to "not content",
        )

        assertEquals(listOf("alpha", "duel", "zulu"), catalog().scenarioIds())
    }

    @Test
    fun `an unknown scenario names its expected file`() {
        ContentFiles.write(root)

        val error = assertFailsWith<ContentException> { catalog().resolve("nowhere") }

        assertEquals("scenarios/nowhere.yaml", error.file)
    }

    @Test
    fun `a scenario id that is not a plain id never reaches the file system`() {
        ContentFiles.write(root)

        val error = assertFailsWith<ContentException> { catalog().resolve("../units/footman") }

        assertEquals(null, error.key)
        assertTrue("unknown scenario" in error.message.orEmpty())
    }

    @Test
    fun `a missing scenarios directory is an error`() {
        ContentFiles.write(root)
        root.resolve("scenarios/duel.yaml").deleteExisting()
        root.resolve("scenarios").deleteExisting()

        val error = assertFailsWith<ContentException> { catalog().scenarioIds() }

        assertEquals("scenarios", error.file)
    }

    @Test
    fun `a missing required key is named`() {
        val error = failure("units/footman.yaml" to ContentFiles.FOOTMAN.replace("hp: 120\n", ""))

        assertEquals("units/footman.yaml", error.file)
        assertEquals("hp", error.key)
    }

    @Test
    fun `a value of the wrong type is named`() {
        val error = failure("units/footman.yaml" to ContentFiles.FOOTMAN.replace("cost: 10", "cost: 10.5"))

        assertEquals("cost", error.key)
    }

    @Test
    fun `a number written as text that Kotlin would parse is still rejected`() {
        val error = failure("units/footman.yaml" to ContentFiles.FOOTMAN.replace("hp: 120", "hp: NaN"))

        assertEquals("hp", error.key)
    }

    @Test
    fun `a key of another kind is forbidden`() {
        val footman = ContentFiles.FOOTMAN.replace("animation: slash", "animation: slash, projectile: { speed: 20.0 }")

        val error = failure("units/footman.yaml" to footman)

        assertEquals("abilities[0].projectile", error.key)
        assertTrue("ranged_shot" in error.message.orEmpty())
    }

    @Test
    fun `a key required by the kind is named when absent`() {
        val error = failure("units/troll.yaml" to ContentFiles.TROLL.replace("arc: 120, ", ""))

        assertEquals("abilities[0].arc", error.key)
    }

    @Test
    fun `a cooldown shorter than the windup is out of bounds`() {
        val error = failure(
            "units/footman.yaml" to ContentFiles.FOOTMAN.replace("cooldownTicks: 20", "cooldownTicks: 7"),
        )

        assertEquals("abilities[0].cooldownTicks", error.key)
    }

    @Test
    fun `a preferred range not below the smallest ability range is out of bounds`() {
        val error = failure("units/footman.yaml" to ContentFiles.FOOTMAN + "\npreferredRange: 0.6")

        assertEquals("preferredRange", error.key)
    }

    @Test
    fun `an armor of 1 or more is out of bounds`() {
        val error = failure("units/footman.yaml" to ContentFiles.FOOTMAN.replace("crush: 0.1", "crush: 1.0"))

        assertEquals("armor.crush", error.key)
    }

    @Test
    fun `two abilities with the same id are rejected`() {
        val second = "\n  - { id: sword_slash, kind: melee_strike, range: 0.6, windupTicks: 8, recoverTicks: 6,\n" +
            "      cooldownTicks: 20, damage: { type: hack, base: 16 }, animation: slash }"

        val error = failure("units/footman.yaml" to ContentFiles.FOOTMAN + second)

        assertEquals("abilities[1].id", error.key)
    }

    @Test
    fun `a unit without abilities is rejected`() {
        val footman = ContentFiles.FOOTMAN.substringBefore("abilities:") + "abilities: []"

        val error = failure("units/footman.yaml" to footman)

        assertEquals("abilities", error.key)
    }

    @Test
    fun `a file whose id differs from its name is rejected`() {
        val error = failure("units/footman.yaml" to ContentFiles.FOOTMAN.replace("id: footman", "id: soldier"))

        assertEquals("units/footman.yaml", error.file)
        assertEquals("id", error.key)
    }

    @Test
    fun `an id outside its pattern is rejected`() {
        val error = failure("units/footman.yaml" to ContentFiles.FOOTMAN.replace("id: footman", "id: Footman"))

        assertEquals("id", error.key)
    }

    @Test
    fun `overlapping deploy zones are rejected`() {
        val error = failure("arenas/flat-small.yaml" to ContentFiles.FLAT_SMALL.replace("minX: 45", "minX: 18"))

        assertEquals("arenas/flat-small.yaml", error.file)
        assertEquals("deployZones", error.key)
    }

    @Test
    fun `a deploy zone on the border ring is out of bounds`() {
        // size.x = 64: the ring is column 63, so maxX ≤ size − 2 = 62.
        val error = failure("arenas/flat-small.yaml" to ContentFiles.FLAT_SMALL.replace("maxX: 61", "maxX: 63"))

        assertEquals("deployZones.blue.maxX", error.key)
    }

    @Test
    fun `a block id with its namespace is rejected`() {
        val arena = ContentFiles.FLAT_SMALL.replace("floorBlock: grass_block", "floorBlock: minecraft:grass_block")

        val error = failure("arenas/flat-small.yaml" to arena)

        assertEquals("floorBlock", error.key)
    }

    @Test
    fun `more rows than units is out of bounds`() {
        val error = failure("scenarios/duel.yaml" to ContentFiles.DUEL.replace("rows: 1", "rows: 4"))

        assertEquals("armies.red[0].rows", error.key)
    }

    @Test
    fun `a position needs exactly two coordinates`() {
        val error = failure(
            "scenarios/duel.yaml" to ContentFiles.DUEL.replace("at: [52.0, 20.0]", "at: [52.0, 65.0, 20.0]"),
        )

        assertEquals("armies.blue[0].at", error.key)
    }

    @Test
    fun `an army without entries is rejected`() {
        val scenario = ContentFiles.DUEL.substringBefore("  blue:") + "  blue: []"

        val error = failure("scenarios/duel.yaml" to scenario)

        assertEquals("armies.blue", error.key)
    }

    /** A troll with two abilities. */
    private val knight = ContentFiles.TROLL.replace("id: troll\n", "id: knight\n") + "\n" +
        ContentFiles.TROLL.substringAfter("abilities:\n").replace("troll_smash", "second_smash")

    /** A troll as banner: what it is does not matter here. */
    private val siege = """
        id: duel
        arena: flat-small
        seed: 1
        armies:
          red: []
          blue:
            - { unit: troll, at: [52.0, 20.0] }
        siege:
          banner: troll
          hero: { unit: knight, at: [50.0, 21.5], respawnTicks: 60 }
          waves:
            - { restTicks: 100, army: [{ unit: footman, at: [12.0, 20.0], count: 4 }] }
            - { restTicks: 0, army: [{ unit: troll, at: [12.0, 20.0] }] }
    """.trimIndent()

    @Test
    fun `a siege is read, and its attackers may all come in waves`() {
        ContentFiles.write(root, "units/knight.yaml" to knight, "scenarios/duel.yaml" to siege)

        val scenario = catalog().resolve("duel").definition.scenario

        val expected = SiegeDef(
            banner = "troll",
            hero = HeroDef("knight", PlaceDef(50.0, 21.5), respawnTicks = 60),
            waves = listOf(
                WaveDef(100, listOf(ArmyEntry("footman", 12.0, 20.0, count = 4, rows = 1, spacing = 1.0))),
                WaveDef(0, listOf(ArmyEntry("troll", 12.0, 20.0, count = 1, rows = 1, spacing = 1.0))),
            ),
        )
        assertEquals(expected, scenario.siege)
        assertEquals(emptyList(), scenario.armies.getValue(Team.RED))
    }

    @Test
    fun `a wrong siege names its key`() {
        val wrong = mapOf(
            siege.replace("banner: troll", "banner: flag") to "siege.banner",
            siege.replace("hero: { unit: knight", "hero: { unit: ghost") to "siege.hero.unit",
            siege.replace("respawnTicks: 60", "respawnTicks: -1") to "siege.hero.respawnTicks",
            siege.replace("[50.0, 21.5]", "[50.0]") to "siege.hero.at",
            siege.replace("restTicks: 0", "restTicks: soon") to "siege.waves[1].restTicks",
            siege.replace("army: [{ unit: troll", "army: [{ unit: ogre") to "siege.waves[1].army[0].unit",
            siege.replace("army: [{ unit: troll, at: [12.0, 20.0] }]", "army: []") to "siege.waves[1].army",
            siege.replace("- { unit: troll, at: [52.0, 20.0] }", "[]") to "armies.blue",
            siege.substringBefore("  waves:") + "  waves: []" to "siege.waves",
        )
        for ((yaml, key) in wrong) {
            val error = failure("units/knight.yaml" to knight, "scenarios/duel.yaml" to yaml)
            assertEquals(key, error.key, yaml)
        }
    }

    /** The knight, with a third ability. */
    private val armedKnight = knight + "\n" +
        ContentFiles.TROLL.substringAfter("abilities:\n").replace("troll_smash", "lunge")

    private val dwelling = siege + "\n" + """
        dwelling:
          hearth: own_base
          shards: 2
          hiddenShards: [[60.0, 4.0]]
          garrison: [{ unit: footman, at: [47.0, 30.0] }]
          lurkers: [{ unit: footman, at: [30.0, 30.0] }]
          ruins:
            - id: breach
              at: [44.0, 9.0]
              terrain: [{ type: wall, minX: 40, maxX: 40, minZ: 4, maxZ: 8, height: 3 }]
              garrison: [{ unit: footman, at: [47.0, 10.0] }]
          weapons: [{ ability: lunge, at: [60.0, 9.0] }]
          altars: [[50.0, 5.0], [50.0, 9.0]]
    """.trimIndent().prependIndent("  ")

    @Test
    fun `a dwelling is read, with all that it holds`() {
        val arena = ContentFiles.FLAT_SMALL.trimEnd() + "\nplaces: { door: [50.0, 1.5] }\n"
        ContentFiles.write(
            root,
            "arenas/flat-small.yaml" to arena,
            "units/knight.yaml" to armedKnight,
            "scenarios/duel.yaml" to dwelling,
        )

        val read = catalog().resolve("duel").definition.scenario.siege?.dwelling

        fun footman(x: Double, z: Double) = listOf(ArmyEntry("footman", x, z, count = 1, rows = 1, spacing = 1.0))
        val wall = TerrainZone(Terrain.WALL, CellRect(minX = 40, maxX = 40, minZ = 4, maxZ = 8), height = 3)
        val expected = DwellingDef(
            hearth = "own_base",
            shards = 2,
            hiddenShards = listOf(PlaceDef(60.0, 4.0)),
            garrison = footman(47.0, 30.0),
            lurkers = footman(30.0, 30.0),
            ruins = listOf(RuinDef("breach", PlaceDef(44.0, 9.0), listOf(wall), footman(47.0, 10.0))),
            weapons = listOf(WeaponDef("lunge", PlaceDef(60.0, 9.0))),
            altars = listOf(PlaceDef(50.0, 5.0), PlaceDef(50.0, 9.0)),
        )
        assertEquals(expected, read)
    }

    @Test
    fun `a wrong dwelling names its key`() {
        val wrong = mapOf(
            dwelling.replace("shards: 2", "shards: -1") to "shards",
            dwelling.replace("[[60.0, 4.0]]", "[[60.0]]") to "hiddenShards[0]",
            dwelling.replace("lurkers: [{ unit: footman", "lurkers: [{ unit: ghost") to "lurkers[0].unit",
            dwelling.replace("id: breach", "id: Breach") to "ruins[0].id",
            dwelling.replace("type: wall", "type: lava") to "ruins[0].terrain[0].type",
            dwelling.replace("weapons: [{ ability", "weapons: [{ skill") to "weapons[0].skill",
            dwelling.replace("weapons: [", "ruines: [") to "ruines",
            dwelling.replace("    weapons:", "      - { id: breach, at: [1.0, 1.0] }\n    weapons:") to "ruins",
        )
        for ((yaml, key) in wrong) {
            val error = failure("units/knight.yaml" to armedKnight, "scenarios/duel.yaml" to yaml)
            assertEquals("siege.dwelling.$key", error.key, yaml)
        }
    }

    @Test
    fun `a duplicate key is a YAML error naming the file`() {
        val error = failure("units/footman.yaml" to ContentFiles.FOOTMAN + "\ncost: 11")

        assertEquals("units/footman.yaml", error.file)
    }

    @Test
    fun `a file that is not a mapping is rejected`() {
        val error = failure("arenas/flat-small.yaml" to "- just\n- a list")

        assertEquals("arenas/flat-small.yaml", error.file)
    }

    @Test
    fun `a unit file is checked even when no scenario uses it`() {
        val error = failure(
            "units/pikeman.yaml" to ContentFiles.FOOTMAN.replace("id: footman", "id: pikeman") + "\nmorale: 3",
        )

        assertEquals("units/pikeman.yaml", error.file)
        assertEquals("morale", error.key)
    }

    @Test
    fun `every unit goes through the model validator`() {
        ContentFiles.write(root)
        val strict = YamlContentCatalog(root, ModelValidator(root.resolve("models"), requireModels = true, warn = {}))

        val error = assertFailsWith<ContentException> { strict.resolve("duel") }

        assertEquals("units/footman.yaml", error.file)
        assertEquals("model", error.key)
    }

    @Test
    fun `a file that is not valid UTF-8 is rejected`() {
        ContentFiles.write(root)
        root.resolve("units/troll.yaml").writeBytes(ContentFiles.TROLL.toByteArray() + byteArrayOf(0xC3.toByte()))

        val error = assertFailsWith<ContentException> { catalog().resolve("duel") }

        assertEquals("units/troll.yaml", error.file)
        assertTrue("UTF-8" in error.message.orEmpty(), error.message)
    }
}
