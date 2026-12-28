package fortlisa.battle.domain.combat.kinds

import fortlisa.battle.domain.combat.Damage
import fortlisa.battle.domain.combat.edge
import fortlisa.battle.domain.combat.hasClearWay
import fortlisa.battle.domain.combat.livingTargetOf
import fortlisa.battle.domain.combat.reachesInHeight
import fortlisa.battle.domain.combat.unitsNear
import fortlisa.battle.domain.core.ChargeMotion
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.def.AbilityDef
import fortlisa.battle.domain.def.ChargeParams
import fortlisa.battle.domain.def.KindParams
import fortlisa.battle.domain.math.EngineMath
import fortlisa.battle.domain.tuning.Tuning

/**
 * `charge` (engine.md §6.4): a straight run through the position its target had at the end of the windup, which
 * strikes and knocks back every enemy on its way, once each. MovementSystem runs it.
 */
class ChargeKind : AbilityKind {
    override val id: String = "charge"

    override fun accepts(params: KindParams): Boolean = params is ChargeParams

    /** Too close, there is no run-up; and a charge goes straight. */
    override fun usable(world: World, attacker: UnitState, target: UnitState, ability: AbilityDef): Boolean {
        val farEnough = edge(attacker, target) >= (ability.params as ChargeParams).minRange
        return farEnough && world.hasClearWay(attacker, target)
    }

    /** Who stands on the way is not known before the run: no extra target (engine.md §5.3). */
    override fun extraTargets(world: World, attacker: UnitState, target: UnitState, ability: AbilityDef): Int = 0

    override fun impact(world: World, attacker: UnitState, abilityIndex: Int) {
        val params = attacker.def.abilities[abilityIndex].params as ChargeParams
        val target = world.livingTargetOf(attacker) ?: return
        val dx = target.x - attacker.x
        val dz = target.z - attacker.z
        val distance = EngineMath.sqrt(dx * dx + dz * dz)
        if (distance == 0.0) return
        val perTick = params.speed / Tuning.TICKS_PER_SECOND
        attacker.yaw = EngineMath.atan2(dz, dx)
        attacker.charge = ChargeMotion(
            dirX = dx / distance,
            dirZ = dz / distance,
            perTick = perTick,
            totalTicks = EngineMath.ceil((distance + params.overrun) / perTick).toInt(),
        )
    }

    /** One tick of contact, before the run goes on: enemies within CHARGE_REACH and not behind, by id. */
    fun strike(world: World, attacker: UnitState, abilityIndex: Int, charge: ChargeMotion) {
        val ability = attacker.def.abilities[abilityIndex]
        val candidates = world.unitsNear(attacker, Tuning.CHARGE_REACH)
        for (i in 0 until candidates.size) {
            val enemy = candidates[i]
            if (!reachesInHeight(attacker, enemy, ability) || !touches(attacker, enemy, charge)) continue
            charge.hitIds += enemy.id
            Damage.deal(world, attacker.id, ability, enemy)
            if (enemy.alive) {
                val knockback = (ability.params as ChargeParams).knockback
                world.knockBack(attacker, enemy, KnockbackBlow(knockback, charge.dirX, charge.dirZ))
            }
        }
    }

    private fun touches(attacker: UnitState, other: UnitState, charge: ChargeMotion): Boolean {
        if (!other.alive || other.team == attacker.team) return false
        val ahead = (other.x - attacker.x) * charge.dirX + (other.z - attacker.z) * charge.dirZ >= 0.0
        // hitIds last: it boxes the id, so only enemies in contact are looked up
        return ahead && edge(attacker, other) <= Tuning.CHARGE_REACH && other.id !in charge.hitIds
    }
}
