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
 * What throws a target: away from the attacker, or along the strike (strikeX, strikeZ) if the centres coincide or if
 * it [followsStrike]. If it [freezes], the target slides on the ground for FREEZE_TICKS, unable to act (engine.md §12).
 */
internal class KnockbackBlow(
    val def: KnockbackDef,
    val strikeX: Double,
    val strikeZ: Double,
    val freezes: Boolean = false,
    val followsStrike: Boolean = false,
)

/**
 * The knockback of engine.md §6.3, shared by the kinds that push their targets: throws a living [target] with
 * [blow]. KnockedBack, then KNOCKED_BACK. The banner of a siege stays where it is, and so does a steady unit;
 * a frozen one keeps its ice, neither thrown out of it nor frozen for longer: blows without a pause
 * cannot hold it for ever.
 */
internal fun World.knockBack(attacker: UnitState, target: UnitState, blow: KnockbackBlow) {
    if (target.isBanner || target.def.isSteady || target.knockback?.isFreeze == true) return
    val dx = target.x - attacker.x
    val dz = target.z - attacker.z
    val length = EngineMath.sqrt(dx * dx + dz * dz)
    val isAway = length > 0.0 && !blow.followsStrike
    val dirX = if (isAway) dx / length else blow.strikeX
    val dirZ = if (isAway) dz / length else blow.strikeZ
    val distance = blow.def.distance * pushFactor(attacker)
    val ticks = if (blow.freezes) Tuning.FREEZE_TICKS else blow.def.ticks
    target.knockback = KnockbackMotion(
        dirX,
        dirZ,
        perTick = distance / ticks,
        height = if (blow.freezes) 0.0 else blow.def.height,
        totalTicks = ticks,
        elapsed = 0,
        isFreeze = blow.freezes,
    )
    target.charge = null
    events += KnockedBack(target.id, attacker.id, dirX, dirZ, distance, ticks)
    if (blow.freezes) events += Afflicted(target.id, attacker.id, Affliction.FROZEN, ticks)
    fire(target, UnitTrigger.KNOCK_BACK) // cancels a windup, without refund (engine.md §5.5)
    target.intent.hold()
}
