package fortlisa.battle.domain.combat.kinds

import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.def.AbilityDef
import fortlisa.battle.domain.def.KindParams

/**
 * The code of a kind (engine.md §6). Each system owns its own instances (see AbilityKinds): a kind may
 * keep reusable buffers, so instances are never shared between matches.
 */
interface AbilityKind {
    /** The kind's name in YAML (docs/data-formats.md §Unité). */
    val id: String

    /** True when params are those this kind reads. */
    fun accepts(params: KindParams): Boolean

    /** False for a kind whose abilities carry no damage. */
    val dealsDamage: Boolean get() = true

    /**
     * False when the kind refuses [target], like a charge one too close or behind a wall; range and cooldown apart
     * (engine.md §5.3).
     */
    fun usable(world: World, attacker: UnitState, target: UnitState, ability: AbilityDef): Boolean = true

    /**
     * N of engine.md §5.3: the enemies other than target that an impact would hit now, capped at maxTargets − 1.
     * Zero for kinds without an area.
     */
    fun extraTargets(world: World, attacker: UnitState, target: UnitState, ability: AbilityDef): Int

    /** The impact (engine.md §6), in phase 4 when stateTicks == windupTicks and only if the attacker is alive. */
    fun impact(world: World, attacker: UnitState, abilityIndex: Int)
}
