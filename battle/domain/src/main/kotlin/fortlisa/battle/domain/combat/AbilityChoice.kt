package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.ScoredAbility
import fortlisa.battle.domain.combat.kinds.AbilityKinds
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.def.AbilityDef

/** The choice of an ability once the target is known (engine.md §5.3). */
internal class AbilityChoice {
    private val abilityKinds = AbilityKinds()

    /** Debug only: the utilities compared by the last [choose]. */
    val utilities = ArrayList<ScoredAbility>()

    fun clear() = utilities.clear()

    /** Its kind accepts the target, and a path leads to where it is within range. */
    fun usable(world: World, unit: UnitState, target: UnitState, ability: AbilityDef): Boolean =
        abilityKinds.of(ability).usable(world, unit, target, ability) && world.canReach(unit, target, ability.range)

    /** Sets pendingAbility: the ready and usable ability of highest utility, the first on a tie, else [nextReady]. */
    fun choose(world: World, unit: UnitState, target: UnitState) {
        val abilities = unit.def.abilities
        val recordUtilities = world.debug != null
        utilities.clear()
        var best = NONE
        var bestUtility = 0.0
        for (k in 0 until abilities.size) {
            val ability = abilities[k]
            if (unit.cooldowns[k] != 0 || !usable(world, unit, target, ability)) continue
            val extraTargets = abilityKinds.of(ability).extraTargets(world, unit, target, ability)
            val utility = ability.utility.base + ability.utility.perExtraTarget * extraTargets
            if (best == NONE || utility > bestUtility) {
                best = k
                bestUtility = utility
            }
            if (recordUtilities) utilities += ScoredAbility(ability.id, utility)
        }
        if (best == NONE) best = nextReady(world, unit, target)
        if (unit.pendingAbility != best) unit.pendingAbility = best // no boxing when the ability is kept
    }

    /** The usable ability whose cooldown ends first, the first on a tie; the first of all if none is usable. */
    private fun nextReady(world: World, unit: UnitState, target: UnitState): Int {
        val abilities = unit.def.abilities
        var best = NONE
        for (k in 0 until abilities.size) {
            if (!usable(world, unit, target, abilities[k])) continue
            if (best == NONE || unit.cooldowns[k] < unit.cooldowns[best]) best = k
        }
        return if (best == NONE) 0 else best
    }

    private companion object {
        /** No ability index. */
        const val NONE = -1
    }
}
