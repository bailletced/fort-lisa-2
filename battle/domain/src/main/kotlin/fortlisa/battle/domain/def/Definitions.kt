package fortlisa.battle.domain.def

import fortlisa.battle.domain.api.DamageType
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.api.UnitTag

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
)

/** Bounds included. */
data class CellRect(val minX: Int, val maxX: Int, val minZ: Int, val maxZ: Int)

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
)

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

sealed interface KindParams

data object MeleeParams : KindParams

data class RangedParams(val projectileSpeed: Double) : KindParams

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

data class TerrorParams(val fearTicks: Int) : KindParams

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
