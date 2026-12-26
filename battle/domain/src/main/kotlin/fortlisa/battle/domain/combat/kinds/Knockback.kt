package fortlisa.battle.domain.combat.kinds

import fortlisa.battle.domain.api.Afflicted
import fortlisa.battle.domain.api.Affliction
import fortlisa.battle.domain.api.KnockedBack
import fortlisa.battle.domain.combat.pushFactor
import fortlisa.battle.domain.core.KnockbackMotion
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.UnitTrigger
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.def.KnockbackDef
import fortlisa.battle.domain.math.EngineMath
import fortlisa.battle.domain.tuning.Tuning

/**
 * What throws a target: [knockback], along the strike (strikeX, strikeZ) if the centres coincide. If it [freezes], the
 * target slides on the ground for FREEZE_TICKS, unable to act (engine.md §12).
 */
internal class Knockback(
    val knockback: KnockbackDef,
    val strikeX: Double,
    val strikeZ: Double,
    val freezes: Boolean = false,
)

/**
 * The knockback of engine.md §6.3, shared by the kinds that push their targets: throws a living [target] away from
 * [attacker]. KnockedBack, then KNOCKED_BACK. The banner of a siege stays where it is, and so does a steady unit.
 */
internal fun World.knockBack(attacker: UnitState, target: UnitState, thrown: Knockback) {
    if (target.isBanner || target.def.isSteady) return
    val dx = target.x - attacker.x
    val dz = target.z - attacker.z
    val length = EngineMath.sqrt(dx * dx + dz * dz)
    val dirX = if (length > 0.0) dx / length else thrown.strikeX
    val dirZ = if (length > 0.0) dz / length else thrown.strikeZ
    val distance = thrown.knockback.distance * pushFactor(attacker)
    val ticks = if (thrown.freezes) Tuning.FREEZE_TICKS else thrown.knockback.ticks
    target.knockback = KnockbackMotion(
        dirX,
        dirZ,
        perTick = distance / ticks,
        height = if (thrown.freezes) 0.0 else thrown.knockback.height,
        totalTicks = ticks,
        elapsed = 0,
    )
    target.charge = null
    events += KnockedBack(target.id, attacker.id, dirX, dirZ, distance, ticks)
    if (thrown.freezes) events += Afflicted(target.id, attacker.id, Affliction.FROZEN, ticks)
    fire(target, UnitTrigger.KNOCK_BACK) // cancels a windup, without refund (engine.md §5.5)
    target.intent.hold()
}
