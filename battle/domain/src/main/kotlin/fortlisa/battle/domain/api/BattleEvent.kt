package fortlisa.battle.domain.api

/** Domain events. JSON names are the class names. */
sealed interface BattleEvent

data object BattleStarted : BattleEvent

data class UnitSpawned(val unitId: Int) : BattleEvent

data class StateChanged(val unitId: Int, val from: UnitStateKind, val to: UnitStateKind) : BattleEvent

/** [targetId] is null for a hero, which strikes where it looks. */
data class AttackStarted(val unitId: Int, val targetId: Int?, val abilityId: String) : BattleEvent

data class ProjectileLaunched(val projectileId: Int, val ownerId: Int, val targetId: Int) : BattleEvent

data class ProjectileExpired(val projectileId: Int) : BattleEvent

data class Damaged(
    val sourceId: Int,
    val targetId: Int,
    val amount: Double,
    val type: DamageType,
    val hpAfter: Double,
) : BattleEvent

data class KnockedBack(
    val unitId: Int,
    val sourceId: Int,
    val dirX: Double,
    val dirZ: Double,
    val distance: Double,
    val ticks: Int,
) : BattleEvent

/** [ticks]: how long the fear lasts, time in the air included, unless a new wave renews it. */
data class Frightened(val unitId: Int, val sourceId: Int, val ticks: Int) : BattleEvent

data class Died(val unitId: Int, val killerId: Int?) : BattleEvent

data class Removed(val unitId: Int) : BattleEvent

data class MatchEnded(val winner: Team?, val reason: EndReason) : BattleEvent
