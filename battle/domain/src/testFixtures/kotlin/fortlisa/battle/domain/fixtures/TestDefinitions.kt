package fortlisa.battle.domain.fixtures

import fortlisa.battle.domain.api.DamageType
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.api.UnitTag
import fortlisa.battle.domain.def.AbilityDef
import fortlisa.battle.domain.def.AnimationSet
import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.def.ArmyEntry
import fortlisa.battle.domain.def.BehaviorDef
import fortlisa.battle.domain.def.CellRect
import fortlisa.battle.domain.def.ChargeParams
import fortlisa.battle.domain.def.CleaveParams
import fortlisa.battle.domain.def.DamageDef
import fortlisa.battle.domain.def.DwellingDef
import fortlisa.battle.domain.def.EnemyCondition
import fortlisa.battle.domain.def.HeroDef
import fortlisa.battle.domain.def.KnockbackDef
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.def.MeleeParams
import fortlisa.battle.domain.def.PerceptionDef
import fortlisa.battle.domain.def.Place
import fortlisa.battle.domain.def.PlaceDef
import fortlisa.battle.domain.def.RangedParams
import fortlisa.battle.domain.def.ScenarioDef
import fortlisa.battle.domain.def.SiegeDef
import fortlisa.battle.domain.def.TargetingDef
import fortlisa.battle.domain.def.TerrorParams
import fortlisa.battle.domain.def.UnitDef
import fortlisa.battle.domain.def.UtilityDef
import fortlisa.battle.domain.def.WaveDef

/**
 * Match definitions built in code, with the values of docs/data-formats.md §Unité and the flat-small arena.
 * Immutable: tests derive variants with `copy(...)`.
 */
object TestDefinitions {
    private val animations = AnimationSet(idle = "idle", move = "walk", death = "death", flee = "flee")
    private val defaultUtility = UtilityDef(base = 1.0, perExtraTarget = 0.0)
    private const val DEFAULT_DEATH_TICKS = 30

    val footman = UnitDef(
        id = "footman", model = "footman", tags = setOf(UnitTag.INFANTRY), cost = 10,
        hp = 120.0, radius = 0.4, speed = 4.0,
        armor = mapOf(DamageType.HACK to 0.2, DamageType.PIERCE to 0.2, DamageType.CRUSH to 0.1),
        preferredRange = null, targeting = TargetingDef(emptyMap()),
        abilities = listOf(
            AbilityDef(
                id = "sword_slash", kind = "melee_strike", range = 0.6,
                windupTicks = 8, recoverTicks = 6, cooldownTicks = 20,
                damage = DamageDef(DamageType.HACK, 16.0), bonus = emptyMap(), animation = "slash",
                utility = defaultUtility, params = MeleeParams,
            ),
        ),
        animations = animations, deathTicks = DEFAULT_DEATH_TICKS,
    )

    val archer = UnitDef(
        id = "archer", model = "archer", tags = setOf(UnitTag.INFANTRY, UnitTag.RANGED), cost = 12,
        hp = 70.0, radius = 0.35, speed = 4.2,
        armor = mapOf(DamageType.PIERCE to 0.1),
        preferredRange = 9.0, targeting = TargetingDef(emptyMap()),
        abilities = listOf(
            AbilityDef(
                id = "bow_shot", kind = "ranged_shot", range = 10.0,
                windupTicks = 12, recoverTicks = 8, cooldownTicks = 30,
                damage = DamageDef(DamageType.PIERCE, 14.0), bonus = emptyMap(), animation = "shoot",
                utility = defaultUtility, params = RangedParams(projectileSpeed = 20.0),
            ),
        ),
        animations = animations, deathTicks = DEFAULT_DEATH_TICKS,
    )

    val pikeman = UnitDef(
        id = "pikeman", model = "pikeman", tags = setOf(UnitTag.INFANTRY), cost = 12,
        hp = 110.0, radius = 0.4, speed = 3.6,
        armor = mapOf(DamageType.HACK to 0.1, DamageType.PIERCE to 0.3, DamageType.CRUSH to 0.1),
        preferredRange = null, targeting = TargetingDef(mapOf(UnitTag.LARGE to 4.0)),
        abilities = listOf(
            AbilityDef(
                id = "pike_thrust", kind = "melee_strike", range = 1.6,
                windupTicks = 8, recoverTicks = 6, cooldownTicks = 24,
                damage = DamageDef(DamageType.PIERCE, 14.0), bonus = mapOf(UnitTag.LARGE to 5.0), animation = "thrust",
                utility = defaultUtility, params = MeleeParams,
            ),
        ),
        animations = animations, deathTicks = DEFAULT_DEATH_TICKS,
    )

    val troll = UnitDef(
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
                params = CleaveParams(
                    arcDegrees = 120.0,
                    maxTargets = 5,
                    knockback = KnockbackDef(distance = 3.0, height = 1.5, ticks = 8),
                ),
            ),
        ),
        animations = animations, deathTicks = 40,
    )

    /** A sword (ability 0), and the two kinds no other fixture has: a charge (1) and a wave of terror (2). */
    val rider = UnitDef(
        id = "rider", model = "rider", tags = setOf(UnitTag.LARGE), cost = 100,
        hp = 900.0, radius = 1.0, speed = 6.0, armor = emptyMap(),
        preferredRange = null, targeting = TargetingDef(emptyMap()),
        abilities = listOf(
            AbilityDef(
                id = "sword", kind = "melee_strike", range = 1.5,
                windupTicks = 10, recoverTicks = 10, cooldownTicks = 30,
                damage = DamageDef(DamageType.HACK, 90.0), bonus = emptyMap(), animation = "blow",
                utility = defaultUtility, params = MeleeParams,
            ),
            AbilityDef(
                id = "ride_down", kind = "charge", range = 12.0,
                windupTicks = 10, recoverTicks = 10, cooldownTicks = 200,
                damage = DamageDef(DamageType.CRUSH, 40.0), bonus = emptyMap(), animation = "rear",
                utility = UtilityDef(base = 3.0, perExtraTarget = 0.0),
                params = ChargeParams(
                    minRange = 5.0,
                    speed = 10.0,
                    overrun = 2.0,
                    runAnimation = "gallop",
                    stopAnimation = "halt",
                    knockback = KnockbackDef(distance = 2.0, height = 1.0, ticks = 8),
                ),
            ),
            AbilityDef(
                id = "terror", kind = "terror_wave", range = 10.0,
                windupTicks = 10, recoverTicks = 10, cooldownTicks = 300,
                damage = null, bonus = emptyMap(), animation = "scream",
                utility = UtilityDef(base = 0.5, perExtraTarget = 0.5), params = TerrorParams(fearTicks = 60),
            ),
        ),
        animations = animations, deathTicks = 40,
    )

    private val sight = PerceptionDef(radius = 8.0, leash = 12.0)

    /** Hostile: attacks whoever it sees, otherwise marches on the enemy base. */
    val raider = footman.copy(
        id = "raider",
        perception = sight,
        behaviors = listOf(
            BehaviorDef.Engage(EnemyCondition.ENEMY_PERCEIVED),
            BehaviorDef.Advance(Place.ENEMY_BASE),
        ),
    )

    /** Peaceful: never attacks, runs from whoever it sees, otherwise goes home. */
    val villager = footman.copy(
        id = "villager",
        perception = sight,
        behaviors = listOf(BehaviorDef.Avoid(EnemyCondition.ENEMY_PERCEIVED), BehaviorDef.Advance(Place.OWN_BASE)),
    )

    /** Neutral: holds its place, and attacks only who struck it. */
    val hermit = footman.copy(
        id = "hermit",
        perception = sight,
        behaviors = listOf(BehaviorDef.Engage(EnemyCondition.ATTACKED), BehaviorDef.Hold),
    )

    /** What a siege defends: it never moves nor strikes. */
    val banner = footman.copy(id = "banner", hp = 1000.0, radius = 1.0, behaviors = listOf(BehaviorDef.Hold))

    /** A hero: quick, with a wide blow (ability 0) and one all around (1). */
    val champion = troll.copy(
        id = "champion",
        tags = setOf(UnitTag.INFANTRY),
        hp = 400.0,
        radius = 0.4,
        speed = 8.0,
        armor = emptyMap(),
        abilities = listOf(
            sweep("sweep", arcDegrees = 120.0, cooldownTicks = 10),
            sweep("quake", arcDegrees = 360.0, cooldownTicks = 100),
        ),
    )

    private fun sweep(id: String, arcDegrees: Double, cooldownTicks: Int) = AbilityDef(
        id = id, kind = "cleave_knockback", range = 2.5,
        windupTicks = 4, recoverTicks = 4, cooldownTicks = cooldownTicks,
        damage = DamageDef(DamageType.HACK, base = 40.0), bonus = emptyMap(), animation = id,
        utility = defaultUtility,
        params = CleaveParams(
            arcDegrees,
            maxTargets = 10,
            knockback = KnockbackDef(distance = 2.0, height = 0.5, ticks = 6),
        ),
    )

    /** Sorted by id, as MatchDefinition requires. */
    val allUnits: List<UnitDef> = listOf(archer, footman, pikeman, troll)

    val flatSmall = ArenaDef(
        id = "flat-small",
        sizeX = 64,
        sizeZ = 40,
        floorY = 64,
        floorBlock = "grass_block",
        borderBlock = "stone_bricks",
        borderHeight = 2,
        deployZones = mapOf(
            Team.RED to CellRect(minX = 2, maxX = 18, minZ = 2, maxZ = 37),
            Team.BLUE to CellRect(minX = 45, maxX = 61, minZ = 2, maxZ = 37),
        ),
    )

    /** 1 footman against 1 footman, face to face across the arena. */
    fun duel(maxTicks: Int = 6000): MatchDefinition = definition(
        id = "duel",
        maxTicks = maxTicks,
        red = listOf(ArmyEntry("footman", atX = 10.5, atZ = 20.5, count = 1, rows = 1, spacing = 1.0)),
        blue = listOf(ArmyEntry("footman", atX = 53.5, atZ = 20.5, count = 1, rows = 1, spacing = 1.0)),
    )

    /** 10 against 10 of mixed types: 4 footmen, 3 archers, 2 pikemen and a troll per side, mirrored. */
    fun mixed(): MatchDefinition = definition(
        id = "mixed",
        maxTicks = 6000,
        red = listOf(
            ArmyEntry("footman", atX = 14.0, atZ = 12.0, count = 4, rows = 2, spacing = 1.0),
            ArmyEntry("archer", atX = 8.0, atZ = 20.0, count = 3, rows = 1, spacing = 1.0),
            ArmyEntry("pikeman", atX = 14.0, atZ = 28.0, count = 2, rows = 1, spacing = 1.0),
            ArmyEntry("troll", atX = 12.0, atZ = 20.0, count = 1, rows = 1, spacing = 1.0),
        ),
        blue = listOf(
            ArmyEntry("footman", atX = 50.0, atZ = 12.0, count = 4, rows = 2, spacing = 1.0),
            ArmyEntry("archer", atX = 56.0, atZ = 20.0, count = 3, rows = 1, spacing = 1.0),
            ArmyEntry("pikeman", atX = 50.0, atZ = 28.0, count = 2, rows = 1, spacing = 1.0),
            ArmyEntry("troll", atX = 52.0, atZ = 20.0, count = 1, rows = 1, spacing = 1.0),
        ),
    )

    /** A banner alone at (55, 20) against [waves]; a hero appears at (50, 20). */
    fun siege(
        waves: List<WaveDef>,
        blue: List<ArmyEntry> = emptyList(),
        maxTicks: Int = 6000,
        respawnTicks: Int = 40,
        units: List<UnitDef> = emptyList(),
    ): MatchDefinition {
        val bannerEntry = ArmyEntry("banner", atX = 55.0, atZ = 20.0, count = 1, rows = 1, spacing = 1.0)
        val base = definition("siege", maxTicks, red = emptyList(), blue = listOf(bannerEntry) + blue)
        val hero = HeroDef("champion", at = PlaceDef(50.0, 20.0), respawnTicks = respawnTicks)
        return base.copy(
            unitTypes = (allUnits + banner + champion + units).sortedBy { it.id },
            scenario = base.scenario.copy(siege = SiegeDef("banner", hero, waves)),
        )
    }

    /** A hero who may find a weapon: its third ability, narrow and long. */
    val wayfarer = champion.copy(
        id = "wayfarer",
        abilities = champion.abilities + sweep("lunge", arcDegrees = 40.0, cooldownTicks = 10).copy(range = 5.0),
    )

    /** The light of a dwelling: 0.2 block per tick towards the hearth, unless an enemy comes within 4 blocks. */
    val guide = banner.copy(
        speed = 4.0,
        perception = PerceptionDef(radius = 4.0, leash = 4.0),
        behaviors = listOf(BehaviorDef.Lead("hearth"), BehaviorDef.Hold),
    )

    /**
     * An escort: the banner of [siege] is a light at (55, 20), which leads to the hearth at (50, 8). The hero appears
     * at (50, 20).
     */
    fun dwelling(
        waves: List<WaveDef>,
        dwelling: DwellingDef = quietDwelling,
        maxTicks: Int = 6000,
        units: List<UnitDef> = emptyList(),
    ): MatchDefinition {
        val base = siege(waves, maxTicks = maxTicks, units = listOf(wayfarer) + units)
        val scenario = base.scenario
        val siege = checkNotNull(scenario.siege)
        return base.copy(
            unitTypes = base.unitTypes.map { if (it.id == guide.id) guide else it },
            arena = flatSmall.copy(
                places = mapOf("hearth" to PlaceDef(x = 50.0, z = 8.0), "door" to PlaceDef(x = 50.0, z = 1.5)),
            ),
            scenario = scenario.copy(
                siege = siege.copy(hero = siege.hero.copy(unit = "wayfarer"), dwelling = dwelling),
            ),
        )
    }

    /** Two shards for the team, two altars, one on each side of (56, 8), and nothing to find. */
    val quietDwelling = DwellingDef(
        hearth = "hearth",
        shards = 2,
        hiddenShards = emptyList(),
        garrison = emptyList(),
        lurkers = emptyList(),
        ruins = emptyList(),
        weapons = emptyList(),
        altars = listOf(PlaceDef(56.0, 4.0), PlaceDef(56.0, 12.0)),
    )

    fun definition(id: String, maxTicks: Int, red: List<ArmyEntry>, blue: List<ArmyEntry>) = MatchDefinition(
        arena = flatSmall,
        unitTypes = allUnits,
        scenario = ScenarioDef(
            id = id,
            arenaId = flatSmall.id,
            seed = 1L,
            maxTicks = maxTicks,
            armies = mapOf(Team.RED to red, Team.BLUE to blue),
        ),
    )
}
