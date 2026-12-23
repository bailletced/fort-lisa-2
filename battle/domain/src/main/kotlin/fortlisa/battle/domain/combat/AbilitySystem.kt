package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.combat.kinds.AbilityKinds
import fortlisa.battle.domain.core.TickSystem
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World

/** Phase 4: cooldowns, then impacts (engine.md §2, §5.5, §6). */
class AbilitySystem : TickSystem {
    private val kinds = AbilityKinds()

    override fun run(world: World) {
        val units = world.units
        // Every cooldown first, so that an impact of this tick cannot spare a unit its decrement.
        for (i in 0 until units.size) {
            val unit = units[i]
            if (!unit.alive) continue
            val cooldowns = unit.cooldowns
            for (k in 0 until cooldowns.size) if (cooldowns[k] > 0) cooldowns[k] -= 1
        }
        for (i in 0 until units.size) {
            val unit = units[i]
            // read now: a unit knocked back earlier in this loop has lost its windup
            if (unit.state == UnitStateKind.WINDUP) endWindup(world, unit)
        }
    }

    private fun endWindup(world: World, unit: UnitState) {
        val abilityIndex = checkNotNull(unit.pendingAbility) { "unit ${unit.id} in WINDUP without pendingAbility" }
        val ability = unit.def.abilities[abilityIndex]
        if (unit.stateTicks != ability.windupTicks) return
        if (unit.alive) kinds.of(ability).impact(world, unit, abilityIndex)
        world.enterState(unit, UnitStateKind.RECOVER) // even if the attacker died (engine.md §5.5)
    }
}
