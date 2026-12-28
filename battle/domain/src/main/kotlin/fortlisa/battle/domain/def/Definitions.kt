package fortlisa.battle.domain.def

import fortlisa.battle.domain.api.DamageType
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.api.UnitTag
import fortlisa.battle.domain.tuning.Tuning

// contracts.md C2. Maps are for lookup only: anything iterated goes through sorted lists.

data class MatchDefinition(
    val arena: ArenaDef,
    /** Sorted by id. */
    val unitTypes: List<UnitDef>,
    val scenario: ScenarioDef,
)

data class ArenaDef(
    val id: String,
    val sizeX: Int,
    val sizeZ: Int,
    val floorY: Int,
    val floorBlock: String,
    val borderBlock: String,
    val borderHeight: Int,
    val deployZones: Map<Team, CellRect>,
    /** By name, besides the bases that every arena has ([Place]). */
    val places: Map<String, PlaceDef> = emptyMap(),
    /** What is not plain ground; where two zones overlap, the last one counts. */
    val terrain: List<TerrainZone> = emptyList(),
) {
    /** With [zones] over what is there. */
    fun with(zones: List<TerrainZone>): ArenaDef = copy(terrain = terrain + zones)

    fun terrainAt(i: Int, j: Int): Terrain = terrain.lastOrNull { it.cells.contains(i, j) }?.terrain ?: Terrain.GROUND

    /** The cells of wall that touch (i, j): to the west, the east, the north then the south. */
    fun wallsBeside(i: Int, j: Int): List<CellRect> = listOf(i - 1 to j, i + 1 to j, i to j - 1, i to j + 1)
        .filter { (besideI, besideJ) -> terrainAt(besideI, besideJ) == Terrain.WALL }
        .map { (besideI, besideJ) -> CellRect(minX = besideI, maxX = besideI, minZ = besideJ, maxZ = besideJ) }

    /** The one a ladder at (i, j) leans on. */
    fun wallBeside(i: Int, j: Int): CellRect? = wallsBeside(i, j).firstOrNull()

    /** Of the wall in the cell (i, j), or of the one its ladder leans on, in blocks; 0 without any. */
    fun wallHeightAt(i: Int, j: Int): Int {
        val zone = terrain.lastOrNull { it.cells.contains(i, j) }
        return when (zone?.terrain) {
            Terrain.WALL -> zone.height ?: borderHeight
            Terrain.LADDER -> wallBeside(i, j)?.let { wallHeightAt(it.minX, it.minZ) } ?: 0
            else -> 0
        }
    }

    /** What a flying unit must pass over. */
    val highestWall: Int get() = maxOf(borderHeight, terrain.maxOfOrNull { it.height ?: 0 } ?: 0)

    /** Of the blocks shown, above the floor: higher than any unit flies. */
    val towerHeight: Int get() = highestWall + Tuning.TOWER_RISE
}

/**
 * What a cell is made of. Every unit crosses the ground, none a tower. A flying unit crosses a wall; one that climbs
 * walks on its top, which it reaches by a ladder leaning on it ([UnitDef.crossings]).
 */
enum class Terrain { GROUND, WALL, WATER, LADDER, TOWER }

data class TerrainZone(
    val terrain: Terrain,
    val cells: CellRect,
    /** Of a wall, in blocks; null: as high as the border. */
    val height: Int? = null,
)

data class PlaceDef(val x: Double, val z: Double)

/** Bounds included. */
data class CellRect(val minX: Int, val maxX: Int, val minZ: Int, val maxZ: Int) {
    fun contains(i: Int, j: Int): Boolean = i in minX..maxX && j in minZ..maxZ
}

data class UnitDef(
    val id: String,
    val model: String,
    val tags: Set<UnitTag>,
    val cost: Int,
    val hp: Double,
    val radius: Double,
    /** Blocks per second. */
    val speed: Double,
    val armor: Map<DamageType, Double>,
    val preferredRange: Double?,
    val targeting: TargetingDef,
    /** Order is significant (engine.md §5.3). */
    val abilities: List<AbilityDef>,
    val animations: AnimationSet,
    val deathTicks: Int,
    /** Null: the unit perceives the whole arena. */
    val perception: PerceptionDef? = null,
    /** The first valid one wins (engine.md §5.1). */
    val behaviors: List<BehaviorDef> = BehaviorDef.DEFAULT,
    /**
     * The terrains it can cross besides the ground, and how many times longer a block of each takes. It chooses its way
     * by the same number: it crosses only if the way round would take more time (engine.md §8).
     */
    val traversal: Map<Terrain, Double> = emptyMap(),
    /** Blocks between its feet and the ground: above 0, the unit flies, and has no [traversal]. */
    val altitude: Double = 0.0,
    /** A knockback neither moves it nor interrupts what it does (engine.md §6.3). */
    val isSteady: Boolean = false,
) {
    val flies: Boolean get() = altitude > 0.0

    /** Of the ability named [abilityId]; −1 if there is none. */
    fun indexOf(abilityId: String): Int = abilities.indexOfFirst { it.id == abilityId }

    /** The last blow of a chain ([AbilityDef.next]). */
    fun isFinisher(ability: Int): Boolean =
        abilities[ability].next == null && abilities.any { it.next == abilities[ability].id }

    /**
     * The terrains it crosses besides the ground, and their cost: [traversal], or all but the towers in the air. WALL
     * is there only for a unit that flies: LADDER is what opens the top of the walls (engine.md §8, "Grille").
     */
    val crossings: Map<Terrain, Double> get() = if (flies) IN_THE_AIR else traversal

    private companion object {
        val IN_THE_AIR = mapOf(Terrain.WALL to 1.0, Terrain.WATER to 1.0, Terrain.LADDER to 1.0)
    }
}

/**
 * Edge to edge, in blocks: an enemy is noticed within [radius], and given up beyond [leash]. When the unit starts an
 * attack or is struck, its allies within [alarm] are alerted: they then perceive the whole arena, for good.
 */
data class PerceptionDef(val radius: Double, val leash: Double, val alarm: Double = 0.0)

sealed interface BehaviorDef {
    /** The [Place] it leads to, if it names one. */
    val placeId: String? get() = null

    data class Engage(val condition: EnemyCondition) : BehaviorDef

    data class Avoid(val condition: EnemyCondition) : BehaviorDef

    /** To the place named [to] ([Place]). */
    data class Advance(val to: String) : BehaviorDef {
        override val placeId: String get() = to
    }

    /**
     * To the place named [to], as a guide: only while one of the heroes follows, and while no enemy is perceived
     * (engine.md §12).
     */
    data class Lead(val to: String) : BehaviorDef {
        override val placeId: String get() = to
    }

    /** Carries out the order given to the army, if any (engine.md §11). */
    data object Obey : BehaviorDef

    data object Hold : BehaviorDef

    companion object {
        /** Of a unit that lists none: it fights. */
        val DEFAULT: List<BehaviorDef> = listOf(Engage(EnemyCondition.ENEMY_PERCEIVED))
    }
}

/** Each condition names the enemy that the behavior is about. */
enum class EnemyCondition { ENEMY_PERCEIVED, ATTACKED, BANNER }

data class TargetingDef(val preferTags: Map<UnitTag, Double>)

/** [climb] and [swim]: null for a unit that does it with the clip it has on the ground. */
data class AnimationSet(
    val idle: String,
    val move: String,
    val death: String,
    val flee: String,
    val climb: String? = null,
    val swim: String? = null,
)

data class AbilityDef(
    val id: String,
    val kind: String,
    val range: Double,
    val windupTicks: Int,
    val recoverTicks: Int,
    val cooldownTicks: Int,
    /** Null for a kind that deals none (engine.md §6.5). */
    val damage: DamageDef?,
    val bonus: Map<UnitTag, Double>,
    val animation: String,
    val utility: UtilityDef,
    val params: KindParams,
    val heightRange: HeightRange = params.defaultHeightRange,
    /** The ability that a hero strikes with next, if its player asks for it soon enough (engine.md §11). */
    val next: String? = null,
)

/** How far above and below its own feet an ability reaches those of its target, in blocks (engine.md §5.3). */
data class HeightRange(val up: Double, val down: Double) {
    companion object {
        /** Of a blow: the height of a body. */
        val ARMS_LENGTH = HeightRange(up = Tuning.BODY_HEIGHT, down = Tuning.BODY_HEIGHT)
        val UNLIMITED = HeightRange(up = Double.POSITIVE_INFINITY, down = Double.POSITIVE_INFINITY)
    }
}

data class DamageDef(val type: DamageType, val base: Double)

data class UtilityDef(val base: Double, val perExtraTarget: Double)

sealed interface KindParams {
    /** The height range of an ability whose YAML gives none (engine.md §5.3). */
    val defaultHeightRange: HeightRange get() = HeightRange.ARMS_LENGTH
}

data object MeleeParams : KindParams

data class RangedParams(val projectileSpeed: Double) : KindParams {
    override val defaultHeightRange: HeightRange get() = HeightRange.UNLIMITED
}

/** [knockback]: null for a blow that throws nobody. */
data class CleaveParams(val arcDegrees: Double, val maxTargets: Int, val knockback: KnockbackDef?) : KindParams

/** [speed]: blocks per second; [width]: of its front, in blocks. The range of the ability is how far it runs. */
data class BlazeParams(val speed: Double, val width: Double, val knockback: KnockbackDef) : KindParams

/**
 * The charge starts between [minRange] and [range][AbilityDef.range], edge to edge in blocks; [speed] is in blocks per
 * second.
 */
data class ChargeParams(
    val minRange: Double,
    val speed: Double,
    /** How far beyond its target the charge goes, in blocks. */
    val overrun: Double,
    /** The clip of CHARGING, a loop. */
    val runAnimation: String,
    /** The clip of RECOVER, even when the charge was not launched (engine.md §5.6). */
    val stopAnimation: String,
    val knockback: KnockbackDef,
) : KindParams

data class TerrorParams(val fearTicks: Int) : KindParams {
    override val defaultHeightRange: HeightRange get() = HeightRange.UNLIMITED
}

data class KnockbackDef(val distance: Double, val height: Double, val ticks: Int)

data class ScenarioDef(
    val id: String,
    val arenaId: String,
    val seed: Long,
    val maxTicks: Int,
    val armies: Map<Team, List<ArmyEntry>>,
    /** Null for a battle between two armies. */
    val siege: SiegeDef? = null,
) {
    /** Those of [team] who are there from the start. */
    fun firstUnits(team: Team): List<ArmyEntry> =
        armies[team].orEmpty() + siege?.dwelling?.lurkers?.takeIf { team == SiegeDef.ATTACKERS }.orEmpty()

    /** Every unit that [team] may bring, from the start or later. */
    fun deployments(team: Team): List<ArmyEntry> = firstUnits(team) + siege?.reinforcements(team).orEmpty()
}

data class ArmyEntry(
    val unit: String,
    val atX: Double,
    val atZ: Double,
    val count: Int,
    val rows: Int,
    val spacing: Double,
)
