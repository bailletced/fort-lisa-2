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

    /** Targets of the current impact, sorted by edge then id: reused, never kept. */
    private val targets = ArrayList<UnitState>()

    override fun accepts(params: KindParams): Boolean = params is CleaveParams

    override fun extraTargets(world: World, attacker: UnitState, target: UnitState, ability: AbilityDef): Int {
        val strikeX = strikeX(attacker, target)
        val strikeZ = strikeZ(attacker, target)
        var count = 0
        for (i in 0 until world.units.size) {
            val other = world.units[i]
            if (other !== target && inStrike(attacker, other, ability, strikeX, strikeZ)) count++
        }
        return minOf(count, (ability.params as CleaveParams).maxTargets - 1)
    }

    override fun impact(world: World, attacker: UnitState, abilityIndex: Int) {
        val ability = attacker.def.abilities[abilityIndex]
        val knockback = (ability.params as CleaveParams).knockback
        val primary = world.livingTargetOf(attacker)
        val strikeX = strikeX(attacker, primary)
        val strikeZ = strikeZ(attacker, primary)
        selectTargets(world, attacker, ability, strikeX, strikeZ)
        for (k in 0 until targets.size) {
            val target = targets[k]
            Damage.deal(world, attacker.id, ability, target)
            if (!target.alive) continue
            val dx = target.x - attacker.x
            val dz = target.z - attacker.z
            val length = EngineMath.sqrt(dx * dx + dz * dz)
            // away from the attacker; along the strike when both centres coincide
            if (length > 0.0) {
                knockback.push(world, attacker.id, target, dx / length, dz / length)
            } else {
                knockback.push(world, attacker.id, target, strikeX, strikeZ)
            }
        }
    }

    /** Strike direction, x: towards the living primary target, else along the yaw (also on coinciding centres). */
    private fun strikeX(attacker: UnitState, primary: UnitState?): Double {
        val length = centreDistance(attacker, primary)
        return if (primary != null && length > 0.0) (primary.x - attacker.x) / length else EngineMath.cos(attacker.yaw)
    }

    /** Strike direction, z: see strikeX. */
    private fun strikeZ(attacker: UnitState, primary: UnitState?): Double {
        val length = centreDistance(attacker, primary)
        return if (primary != null && length > 0.0) (primary.z - attacker.z) / length else EngineMath.sin(attacker.yaw)
    }

    private fun centreDistance(attacker: UnitState, primary: UnitState?): Double {
        if (primary == null) return 0.0
        val dx = primary.x - attacker.x
        val dz = primary.z - attacker.z
        return EngineMath.sqrt(dx * dx + dz * dz)
    }

    /** A living enemy within range and within the arc around the strike direction. */
    private fun inStrike(
        attacker: UnitState,
        other: UnitState,
        ability: AbilityDef,
        strikeX: Double,
        strikeZ: Double,
    ): Boolean {
        if (!other.alive || other.team == attacker.team || edge(attacker, other) > ability.range) return false
        val dx = other.x - attacker.x
        val dz = other.z - attacker.z
        val cross = strikeX * dz - strikeZ * dx
        val dot = strikeX * dx + strikeZ * dz
        val halfArc = (ability.params as CleaveParams).arcDegrees / 2.0
        // centres that coincide are inside the arc
        return (dx == 0.0 && dz == 0.0) || EngineMath.toDegrees(EngineMath.abs(EngineMath.atan2(cross, dot))) <= halfArc
    }

    /** Keeps the maxTargets first candidates by edge then id. */
    private fun selectTargets(
        world: World,
        attacker: UnitState,
        ability: AbilityDef,
        strikeX: Double,
        strikeZ: Double,
    ) {
        val maxTargets = (ability.params as CleaveParams).maxTargets
        targets.clear()
        for (i in 0 until world.units.size) {
            val other = world.units[i]
            if (inStrike(attacker, other, ability, strikeX, strikeZ)) keep(attacker, other, maxTargets)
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

    /** Knocks [target] back along the unit vector (dirX, dirZ): KnockedBack, then KNOCKED_BACK (engine.md §6.3). */
    private fun KnockbackDef.push(world: World, sourceId: Int, target: UnitState, dirX: Double, dirZ: Double) {
        target.knockback = KnockbackMotion(
            dirX,
            dirZ,
            perTick = distance / ticks,
            height,
            totalTicks = ticks,
            elapsed = 0,
        )
        world.events += KnockedBack(target.id, sourceId, dirX, dirZ, distance, ticks)
        world.enterState(target, UnitStateKind.KNOCKED_BACK) // cancels a windup, without refund (engine.md §5.5)
        target.intent.hold()
    }
}
