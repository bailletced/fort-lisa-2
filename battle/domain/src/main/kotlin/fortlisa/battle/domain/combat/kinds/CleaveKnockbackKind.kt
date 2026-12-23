package fortlisa.battle.domain.combat.kinds

import fortlisa.battle.domain.api.KnockedBack
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.combat.Damage
import fortlisa.battle.domain.combat.edge
import fortlisa.battle.domain.combat.livingTargetOf
import fortlisa.battle.domain.core.KnockbackMotion
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.def.AbilityDef
import fortlisa.battle.domain.def.CleaveParams
import fortlisa.battle.domain.def.KindParams
import fortlisa.battle.domain.def.KnockbackDef
import fortlisa.battle.domain.math.EngineMath

/**
 * `cleave_knockback` (engine.md §6.3): hits up to maxTargets enemies in an arc, nearest first, and knocks the
 * survivors back. Scans world.units directly: in J1 perception covers the whole arena, and a cleave is rare.
 */
class CleaveKnockbackKind : AbilityKind {
    override val id: String = "cleave_knockback"

    /** Strike direction of the current call, a unit vector. */
    private var strikeX = 0.0
    private var strikeZ = 0.0

    /** Targets of the current impact, sorted by edge then id: reused, never kept. */
    private val targets = ArrayList<UnitState>()

    override fun accepts(params: KindParams): Boolean = params is CleaveParams

    override fun extraTargets(world: World, attacker: UnitState, target: UnitState, ability: AbilityDef): Int {
        val params = ability.params as CleaveParams
        aimAt(attacker, target)
        var count = 0
        for (i in 0 until world.units.size) {
            val other = world.units[i]
            if (other !== target && inStrike(attacker, other, ability.range, params.arcDegrees)) count++
        }
        return minOf(count, params.maxTargets - 1)
    }

    override fun impact(world: World, attacker: UnitState, abilityIndex: Int) {
        val ability = attacker.def.abilities[abilityIndex]
        val params = ability.params as CleaveParams
        aimAt(attacker, world.livingTargetOf(attacker))
        selectTargets(world, attacker, ability.range, params)
        for (k in 0 until targets.size) {
            val target = targets[k]
            Damage.deal(world, attacker.id, ability, target)
            if (target.alive) knockBack(world, attacker, target, params.knockback)
        }
    }

    /** Towards the living primary target, else along the yaw (also when both centres coincide). */
    private fun aimAt(attacker: UnitState, primary: UnitState?) {
        if (primary != null) {
            val dx = primary.x - attacker.x
            val dz = primary.z - attacker.z
            val length = EngineMath.sqrt(dx * dx + dz * dz)
            if (length > 0.0) {
                strikeX = dx / length
                strikeZ = dz / length
                return
            }
        }
        strikeX = EngineMath.cos(attacker.yaw)
        strikeZ = EngineMath.sin(attacker.yaw)
    }

    /** A living enemy within range and within the arc around the strike direction. */
    private fun inStrike(attacker: UnitState, other: UnitState, range: Double, arcDegrees: Double): Boolean {
        if (!other.alive || other.team == attacker.team || edge(attacker, other) > range) return false
        val dx = other.x - attacker.x
        val dz = other.z - attacker.z
        val cross = strikeX * dz - strikeZ * dx
        val dot = strikeX * dx + strikeZ * dz
        // centres that coincide are inside the arc
        return (dx == 0.0 && dz == 0.0) ||
            EngineMath.toDegrees(EngineMath.abs(EngineMath.atan2(cross, dot))) <= arcDegrees / 2.0
    }

    /** Keeps the maxTargets first candidates by edge then id, by insertion into the sorted buffer. */
    private fun selectTargets(world: World, attacker: UnitState, range: Double, params: CleaveParams) {
        targets.clear()
        for (i in 0 until world.units.size) {
            val other = world.units[i]
            if (inStrike(attacker, other, range, params.arcDegrees)) {
                keep(attacker, other, params.maxTargets)
            }
        }
    }

    /**
     * Insertion into the sorted targets; units come by increasing id, so an equal edge goes after those kept.
     * Edges are recomputed rather than stored: the same inputs give the same bits, and maxTargets is small.
     */
    private fun keep(attacker: UnitState, unit: UnitState, maxTargets: Int) {
        val unitEdge = edge(attacker, unit)
        var at = targets.size
        while (at > 0 && edge(attacker, targets[at - 1]) > unitEdge) at--
        if (at >= maxTargets) return
        if (targets.size == maxTargets) targets.removeAt(targets.size - 1)
        targets.add(at, unit)
    }

    private fun knockBack(world: World, attacker: UnitState, target: UnitState, knockback: KnockbackDef) {
        var dirX = target.x - attacker.x
        var dirZ = target.z - attacker.z
        val length = EngineMath.sqrt(dirX * dirX + dirZ * dirZ)
        if (length > 0.0) {
            dirX /= length
            dirZ /= length
        } else {
            dirX = strikeX
            dirZ = strikeZ
        }
        target.knockback = KnockbackMotion(
            dirX = dirX,
            dirZ = dirZ,
            perTick = knockback.distance / knockback.ticks,
            height = knockback.height,
            totalTicks = knockback.ticks,
            elapsed = 0,
        )
        world.events += KnockedBack(target.id, attacker.id, dirX, dirZ, knockback.distance, knockback.ticks)
        world.enterState(target, UnitStateKind.KNOCKED_BACK) // cancels a windup, without refund (engine.md §5.5)
        target.intent.hold()
    }
}
