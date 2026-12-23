package fortlisa.battle.domain.core

import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.def.UnitDef

/** Mutable state of one unit. Initial values are those of engine.md §4; WorldFactory sets the position. */
class UnitState(val id: Int, val team: Team, val def: UnitDef) {
    var x: Double = 0.0
    var z: Double = 0.0
    var y: Double = 0.0
    var yaw: Double = 0.0
    var vx: Double = 0.0
    var vz: Double = 0.0
    var hp: Double = def.hp
    var state: UnitStateKind = UnitStateKind.IDLE
    var stateTicks: Int = 0
    var targetId: Int? = null

    /** Index in def.abilities. */
    var pendingAbility: Int? = null
    val cooldowns: IntArray = IntArray(def.abilities.size)
    var knockback: KnockbackMotion? = null

    /** Mutated in place: no allocation per tick. */
    val intent: MovementIntent = MovementIntent()
    var animation: String = def.animations.idle
    var animationStartTick: Int = 0

    /** sourceId of the hit that took hp to ≤ 0. */
    var killerId: Int? = null
    val alive: Boolean get() = hp > 0.0
}

data class KnockbackMotion(
    val dirX: Double,
    val dirZ: Double,
    val perTick: Double,
    val height: Double,
    val totalTicks: Int,
    var elapsed: Int,
)
