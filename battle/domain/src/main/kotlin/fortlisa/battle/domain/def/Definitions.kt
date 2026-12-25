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
    fun terrainAt(i: Int, j: Int): Terrain = terrain.lastOrNull { it.cells.contains(i, j) }?.terrain ?: Terrain.GROUND

    /** The first cell of wall that touches (i, j), to the west, the east, the north then the south. */
    fun wallBeside(i: Int, j: Int): CellRect? = listOf(i - 1 to j, i + 1 to j, i to j - 1, i to j + 1)
        .firstOrNull { (besideI, besideJ) -> terrainAt(besideI, besideJ) == Terrain.WALL }
        ?.let { (besideI, besideJ) -> CellRect(minX = besideI, maxX = besideI, minZ = besideJ, maxZ = besideJ) }

    /** Of the blocks shown, above the floor: higher than any unit flies. */
    val towerHeight: Int get() = borderHeight + Tuning.TOWER_RISE
}

/**
 * What a cell is made of. Every unit crosses the ground, none a tower. A flying unit crosses a wall; one that climbs
 * walks on its top, which it reaches by a ladder leaning on it ([UnitDef.crossings]).
 */
enum class Terrain { GROUND, WALL, WATER, LADDER, TOWER }

data class TerrainZone(val terrain: Terrain, val cells: CellRect)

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
) {
    val flies: Boolean get() = altitude > 0.0

    /**
     * The terrains it crosses besides the ground, and their cost: [traversal], or all but the towers in the air. WALL
     * is there only for a unit that flies: LADDER is what opens the top of the walls (engine.md §8, "Grille").
     */
    val crossings: Map<Terrain, Double> get() = if (flies) IN_THE_AIR else traversal

    private companion object {
        val IN_THE_AIR = mapOf(Terrain.WALL to 1.0, Terrain.WATER to 1.0, Terrain.LADDER to 1.0)
    }
}

/** Edge to edge, in blocks: an enemy is noticed within [radius], and given up beyond [leash]. */
data class PerceptionDef(val radius: Double, val leash: Double)

sealed interface BehaviorDef {
    data class Engage(val condition: EnemyCondition) : BehaviorDef

    data class Avoid(val condition: EnemyCondition) : BehaviorDef

    /** To the place named [to] ([Place]). */
    data class Advance(val to: String) : BehaviorDef

    data object Hold : BehaviorDef

    companion object {
        /** Of a unit that lists none: it fights. */
        val DEFAULT: List<BehaviorDef> = listOf(Engage(EnemyCondition.ENEMY_PERCEIVED))
    }
}

/** Each condition names the enemy that the behavior is about. */
enum class EnemyCondition { ENEMY_PERCEIVED, ATTACKED }

data class TargetingDef(val preferTags: Map<UnitTag, Double>)

data class AnimationSet(val idle: String, val move: String, val death: String, val flee: String)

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
)

data class DamageDef(val type: DamageType, val base: Double)

data class UtilityDef(val base: Double, val perExtraTarget: Double)

sealed interface KindParams {
    /** The body of the unit strikes, so that a wall keeps its target out of reach; otherwise height does not matter. */
    val isAtArmsLength: Boolean get() = true
}

data object MeleeParams : KindParams

data class RangedParams(val projectileSpeed: Double) : KindParams {
    override val isAtArmsLength: Boolean get() = false
}

data class CleaveParams(val arcDegrees: Double, val maxTargets: Int, val knockback: KnockbackDef) : KindParams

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
    override val isAtArmsLength: Boolean get() = false
}

data class KnockbackDef(val distance: Double, val height: Double, val ticks: Int)

data class ScenarioDef(
    val id: String,
    val arenaId: String,
    val seed: Long,
    val maxTicks: Int,
    val armies: Map<Team, List<ArmyEntry>>,
)

data class ArmyEntry(
    val unit: String,
    val atX: Double,
    val atZ: Double,
    val count: Int,
    val rows: Int,
    val spacing: Double,
)
