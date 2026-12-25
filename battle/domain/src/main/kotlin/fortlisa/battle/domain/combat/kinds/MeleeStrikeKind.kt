package fortlisa.battle.domain.combat.kinds

import fortlisa.battle.domain.combat.Damage
import fortlisa.battle.domain.combat.edge
import fortlisa.battle.domain.combat.livingTargetOf
import fortlisa.battle.domain.combat.reachesInHeight
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.def.AbilityDef
import fortlisa.battle.domain.def.KindParams
import fortlisa.battle.domain.def.MeleeParams
import fortlisa.battle.domain.tuning.Tuning

/** `melee_strike` (engine.md §6.1): hits a living target within range + MELEE_TOLERANCE, else misses silently. */
class MeleeStrikeKind : AbilityKind {
    override val id: String = "melee_strike"

    override fun accepts(params: KindParams): Boolean = params == MeleeParams

    /** A single target: no extra one (engine.md §5.3). */
    override fun extraTargets(world: World, attacker: UnitState, target: UnitState, ability: AbilityDef): Int = 0

    override fun impact(world: World, attacker: UnitState, abilityIndex: Int) {
        val ability = attacker.def.abilities[abilityIndex]
        val target = world.livingTargetOf(attacker) ?: return
        val reach = ability.range + Tuning.MELEE_TOLERANCE
        val touches = edge(attacker, target) <= reach && reachesInHeight(attacker, target, ability)
        if (touches) Damage.deal(world, attacker.id, ability, target)
    }
}
