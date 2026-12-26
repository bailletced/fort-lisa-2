package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.ProjectileExpired
import fortlisa.battle.domain.core.Projectile
import fortlisa.battle.domain.core.TickSystem
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.tuning.Tuning

/** Phase 5: projectiles fly to their target and deal damage on arrival (engine.md §6.2). */
class ProjectileSystem : TickSystem {
    override fun run(world: World) {
        val projectiles = world.projectiles
        var kept = 0 // compaction in place keeps the list sorted by id without allocating
        for (i in 0 until projectiles.size) {
            val projectile = projectiles[i]
            if (fly(world, projectile)) projectiles[kept++] = projectile
        }
        while (projectiles.size > kept) projectiles.removeAt(projectiles.size - 1)
    }

    /** One tick of flight; false when the projectile is gone (expired or arrived). */
    private fun fly(world: World, projectile: Projectile): Boolean {
        val target = world.unit(projectile.targetId)
        if (target == null || !target.alive || target.isSheltered) {
            world.events += ProjectileExpired(projectile.id)
            return false
        }
        // engine.md §6.2 "advances by the fraction 1 / ticksRemaining" read as (aim − p) / ticksRemaining: the target
        // may have moved, so the remaining way is re-measured each tick and reached on the last one.
        val remaining = projectile.ticksRemaining
        projectile.x += (target.x - projectile.x) / remaining
        projectile.y += (target.y + Tuning.HIT_HEIGHT - projectile.y) / remaining
        projectile.z += (target.z - projectile.z) / remaining
        projectile.ticksRemaining = remaining - 1
        val arrived = projectile.ticksRemaining == 0
        // The shooter may be gone: the projectile carries its definition (contracts.md C1b).
        if (arrived) {
            val ability = projectile.ownerDef.abilities[projectile.abilityIndex]
            Damage.deal(world, projectile.ownerId, ability, target)
        }
        return !arrived
    }
}
