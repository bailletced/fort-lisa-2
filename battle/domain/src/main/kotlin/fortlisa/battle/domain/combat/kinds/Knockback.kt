package fortlisa.battle.domain.combat.kinds

import fortlisa.battle.domain.api.KnockedBack
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.core.KnockbackMotion
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.def.KnockbackDef
import fortlisa.battle.domain.math.EngineMath

/**
 * The knockback of engine.md §6.3, shared by the kinds that push their targets: throws a living [target] away from
 * [attacker], or along the strike (strikeX, strikeZ) when their centres coincide. KnockedBack, then KNOCKED_BACK.
 */
internal fun World.knockBack(
    attacker: UnitState,
    target: UnitState,
    knockback: KnockbackDef,
    strikeX: Double,
    strikeZ: Double,
) {
    val dx = target.x - attacker.x
    val dz = target.z - attacker.z
    val length = EngineMath.sqrt(dx * dx + dz * dz)
    val dirX = if (length > 0.0) dx / length else strikeX
    val dirZ = if (length > 0.0) dz / length else strikeZ
    target.knockback = KnockbackMotion(
        dirX,
        dirZ,
        perTick = knockback.distance / knockback.ticks,
        knockback.height,
        totalTicks = knockback.ticks,
        elapsed = 0,
    )
    target.charge = null
    events += KnockedBack(target.id, attacker.id, dirX, dirZ, knockback.distance, knockback.ticks)
    enterState(target, UnitStateKind.KNOCKED_BACK) // cancels a windup, without refund (engine.md §5.5)
    target.intent.hold()
}
