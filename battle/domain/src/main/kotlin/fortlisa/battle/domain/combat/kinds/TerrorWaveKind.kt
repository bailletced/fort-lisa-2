package fortlisa.battle.domain.combat.kinds

import fortlisa.battle.domain.api.BehaviorKind
import fortlisa.battle.domain.api.Frightened
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.combat.edge
import fortlisa.battle.domain.combat.reachesInHeight
import fortlisa.battle.domain.combat.unitsNear
import fortlisa.battle.domain.core.Fear
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.UnitTrigger
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.def.AbilityDef
import fortlisa.battle.domain.def.KindParams
import fortlisa.battle.domain.def.TerrorParams

/** `terror_wave` (engine.md §6.5): every living enemy within range flees from the attacker; no damage. */
class TerrorWaveKind : AbilityKind {
    override val id: String = "terror_wave"

    override val dealsDamage: Boolean = false

    override fun accepts(params: KindParams): Boolean = params is TerrorParams

    override fun extraTargets(world: World, attacker: UnitState, target: UnitState, ability: AbilityDef): Int {
        var count = 0
        val candidates = world.unitsNear(attacker, ability.range)
        for (i in 0 until candidates.size) {
            val other = candidates[i]
            if (other !== target && inWave(attacker, other, ability)) count++
        }
        return count
    }

    override fun impact(world: World, attacker: UnitState, abilityIndex: Int) {
        val ability = attacker.def.abilities[abilityIndex]
        val fearTicks = (ability.params as TerrorParams).fearTicks
        val candidates = world.unitsNear(attacker, ability.range)
        for (i in 0 until candidates.size) {
            val enemy = candidates[i]
            if (inWave(attacker, enemy, ability)) frighten(world, attacker, enemy, fearTicks)
        }
    }

    private fun inWave(attacker: UnitState, other: UnitState, ability: AbilityDef): Boolean {
        // A hero knows no fear: its player keeps control (engine.md §11).
        val isEnemy = other.alive && other.team != attacker.team && other.hero == null
        return isEnemy && reachesInHeight(attacker, other, ability) && edge(attacker, other) <= ability.range
    }

    /** A unit in the air lands first; one already fleeing keeps its clip. */
    private fun frighten(world: World, attacker: UnitState, enemy: UnitState, fearTicks: Int) {
        enemy.fear = Fear(attacker.id, attacker.x, attacker.z, fearTicks)
        world.events += Frightened(enemy.id, attacker.id, fearTicks)
        if (enemy.state == UnitStateKind.KNOCKED_BACK) return
        enemy.charge = null
        world.adopt(enemy, BehaviorKind.FLEE)
        if (enemy.state != UnitStateKind.MOVING) world.fire(enemy, UnitTrigger.INTERRUPT)
        enemy.intent.flee(attacker.x, attacker.z) // phase 3 is over: without it, the run would start a tick late
    }
}
