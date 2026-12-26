package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.Gift
import fortlisa.battle.domain.combat.kinds.KnockbackBlow
import fortlisa.battle.domain.combat.kinds.knockBack
import fortlisa.battle.domain.core.Blaze
import fortlisa.battle.domain.core.TickSystem
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.def.BlazeParams
import fortlisa.battle.domain.math.EngineMath
import fortlisa.battle.domain.tuning.Tuning

/** Phase 5, after the projectiles: the fires run, and strike once each enemy they reach (engine.md §6.6). */
class BlazeSystem : TickSystem {
    override fun run(world: World) {
        val blazes = world.blazes
        var kept = 0
        for (i in 0 until blazes.size) {
            val blaze = blazes[i]
            if (burn(world, blaze)) blazes[kept++] = blaze
        }
        while (blazes.size > kept) blazes.removeAt(blazes.size - 1)
    }

    /** One tick further; false once it has run its range, or met a wall. */
    private fun burn(world: World, blaze: Blaze): Boolean {
        val ability = blaze.owner.def.abilities[blaze.ability]
        val params = ability.params as BlazeParams
        val step = params.speed / Tuning.TICKS_PER_SECOND
        blaze.run += step
        if (blaze.run > ability.range || !advance(world, blaze, step)) return false
        val freezes = world.hasGift(blaze.owner, Gift.PATIENCE)
        val blow = KnockbackBlow(params.knockback, blaze.dirX, blaze.dirZ, freezes, followsStrike = true)
        for (i in 0 until world.units.size) {
            val enemy = world.units[i]
            if (!isReached(blaze, enemy, params.width, step) || enemy.id in blaze.hitIds) continue
            blaze.hitIds += enemy.id
            Damage.deal(world, blaze.owner.id, ability, enemy)
            if (enemy.alive) world.knockBack(blaze.owner, enemy, blow)
        }
        return true
    }

    /** False against a wall, even one so thin that a step would cross it. */
    private fun advance(world: World, blaze: Blaze, step: Double): Boolean {
        val paths = world.nav.pathsOf(blaze.owner.def)
        val toX = blaze.x + blaze.dirX * step
        val toZ = blaze.z + blaze.dirZ * step
        val isFree = paths.isValid(toX, toZ, blaze.footing) &&
            paths.isWayClear(blaze.x, blaze.z, toX, toZ, blaze.footing)
        blaze.x = toX
        blaze.z = toZ
        return isFree
    }

    /** The front of the fire passed over [enemy] during this tick. It runs along the ground. */
    private fun isReached(blaze: Blaze, enemy: UnitState, width: Double, step: Double): Boolean {
        if (!enemy.alive || enemy.team == blaze.owner.team || enemy.height >= Tuning.BODY_HEIGHT) return false
        val dx = enemy.x - blaze.x
        val dz = enemy.z - blaze.z
        val ahead = dx * blaze.dirX + dz * blaze.dirZ
        val aside = EngineMath.abs(dx * blaze.dirZ - dz * blaze.dirX)
        return ahead <= enemy.def.radius && ahead >= -step - enemy.def.radius && aside <= width / 2 + enemy.def.radius
    }
}
