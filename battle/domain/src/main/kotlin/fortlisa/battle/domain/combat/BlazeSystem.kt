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

    /** One tick further; false once it has run its range, or met a wall: its last step is cut short there. */
    private fun burn(world: World, blaze: Blaze): Boolean {
        val ability = blaze.owner.def.abilities[blaze.ability]
        val params = ability.params as BlazeParams
        val step = params.speed / Tuning.TICKS_PER_SECOND
        val length = freeLength(world, blaze, minOf(step, ability.range - blaze.run))
        if (length <= 0.0) return false
        blaze.run += length
        blaze.x += blaze.dirX * length
        blaze.z += blaze.dirZ * length
        for (i in 0 until world.units.size) {
            val enemy = world.units[i]
            if (!isReached(blaze, enemy, params.width, length) || enemy.id in blaze.hitIds) continue
            blaze.hitIds += enemy.id
            Damage.deal(world, blaze.owner.id, ability, enemy)
            if (enemy.alive) world.knockBack(blaze.owner, enemy, blowOf(world, blaze, params))
        }
        return length == step
    }

    private fun blowOf(world: World, blaze: Blaze, params: BlazeParams): KnockbackBlow {
        val freezes = world.hasGift(blaze.owner, Gift.PATIENCE)
        return KnockbackBlow(params.knockback, blaze.dirX, blaze.dirZ, freezes, followsStrike = true)
    }

    /** How much of [length] it can run before a wall, even one so thin that a step would cross it. */
    private fun freeLength(world: World, blaze: Blaze, length: Double): Double {
        val paths = world.nav.pathsOf(blaze.owner.def)
        var free = length
        while (free > 0.0) {
            val toX = blaze.x + blaze.dirX * free
            val toZ = blaze.z + blaze.dirZ * free
            val isFree = paths.isValid(toX, toZ, blaze.footing) &&
                paths.isWayClear(blaze.x, blaze.z, toX, toZ, blaze.footing)
            if (isFree) return free
            free -= Tuning.BLAZE_CONTACT
        }
        return 0.0
    }

    /** The front of the fire passed over [enemy] during this tick. It runs along what it was launched from. */
    private fun isReached(blaze: Blaze, enemy: UnitState, width: Double, length: Double): Boolean {
        val isLevel = EngineMath.abs(enemy.height - blaze.footing.height) < Tuning.BODY_HEIGHT
        if (!enemy.alive || enemy.team == blaze.owner.team || !isLevel) return false
        val dx = enemy.x - blaze.x
        val dz = enemy.z - blaze.z
        val ahead = dx * blaze.dirX + dz * blaze.dirZ
        val aside = EngineMath.abs(dx * blaze.dirZ - dz * blaze.dirX)
        return ahead <= enemy.def.radius && ahead >= -length - enemy.def.radius && aside <= width / 2 + enemy.def.radius
    }
}
