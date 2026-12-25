package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.combat.kinds.AbilityKinds
import fortlisa.battle.domain.core.TickSystem
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.UnitTrigger
import fortlisa.battle.domain.core.World

/** Phase 4: cooldowns, then impacts and running charges (engine.md §2, §5.5, §6). */
class AbilitySystem : TickSystem {
    private val abilityKinds = AbilityKinds()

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
            // state re-read per unit: an earlier impact of this loop may have knocked it back or frightened it,
            // cancelling its windup or its charge
            when (unit.state) {
                UnitStateKind.WINDUP -> endWindup(world, unit)
                UnitStateKind.CHARGING -> if (unit.alive) charge(world, unit)
                else -> Unit
            }
        }
    }

    private fun endWindup(world: World, unit: UnitState) {
        val abilityIndex = checkNotNull(unit.pendingAbility) { "unit ${unit.id} in WINDUP without pendingAbility" }
        val ability = unit.def.abilities[abilityIndex]
        if (unit.stateTicks != ability.windupTicks) return
        if (unit.alive) abilityKinds.of(ability).impact(world, unit, abilityIndex)
        // the windup ends even if the attacker died (engine.md §5.5)
        world.fire(unit, if (unit.charge == null) UnitTrigger.STRIKE else UnitTrigger.START_CHARGE)
    }

    /** engine.md §6.4: strikes until the end of the run, then recovers. */
    private fun charge(world: World, unit: UnitState) {
        val motion = checkNotNull(unit.charge) { "unit ${unit.id} CHARGING without motion" }
        val abilityIndex = checkNotNull(unit.pendingAbility) { "unit ${unit.id} CHARGING without ability" }
        abilityKinds.charge.strike(world, unit, abilityIndex, motion)
        if (motion.elapsed < motion.totalTicks) return
        unit.charge = null
        world.fire(unit, UnitTrigger.END_CHARGE)
    }
}
