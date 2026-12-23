package fortlisa.battle.domain.combat.kinds

import fortlisa.battle.domain.api.ProjectileLaunched
import fortlisa.battle.domain.combat.edge
import fortlisa.battle.domain.combat.livingTargetOf
import fortlisa.battle.domain.core.Projectile
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.def.AbilityDef
import fortlisa.battle.domain.def.KindParams
import fortlisa.battle.domain.def.RangedParams
import fortlisa.battle.domain.math.EngineMath
import fortlisa.battle.domain.tuning.Tuning

/** `ranged_shot` (engine.md §6.2): launches a homing projectile at a living target; ProjectileSystem flies it. */
class RangedShotKind : AbilityKind {
    override val id: String = "ranged_shot"

    override fun accepts(params: KindParams): Boolean = params is RangedParams

    /** A single target: no extra one (engine.md §5.3). */
    override fun extraTargets(world: World, attacker: UnitState, target: UnitState, ability: AbilityDef): Int = 0

    override fun impact(world: World, attacker: UnitState, abilityIndex: Int) {
        val params = attacker.def.abilities[abilityIndex].params as RangedParams
        val target = world.livingTargetOf(attacker) ?: return
        val flight = EngineMath.ceil(edge(attacker, target) / params.projectileSpeed * Tuning.TICKS_PER_SECOND)
        val projectile = Projectile(
            id = world.nextProjectileId(),
            ownerId = attacker.id,
            ownerTeam = attacker.team,
            ownerDef = attacker.def,
            targetId = target.id,
            abilityIndex = abilityIndex,
            x = attacker.x,
            y = attacker.y + Tuning.SHOT_HEIGHT,
            z = attacker.z,
            ticksRemaining = maxOf(1, flight.toInt()),
        )
        world.projectiles += projectile // ids only grow: the list stays sorted by id
        world.events += ProjectileLaunched(projectile.id, attacker.id, target.id)
    }
}
