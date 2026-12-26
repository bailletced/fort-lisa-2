package fortlisa.battle.domain.hash

import fortlisa.battle.domain.api.Gift
import fortlisa.battle.domain.core.DwellingState
import fortlisa.battle.domain.core.SiegeState
import fortlisa.battle.domain.core.World

/** FNV-1a 64 over the little-endian bytes of the layout of engine.md §3.4. Allocates nothing. */
object StateHash {
    const val OFFSET_BASIS: Long = -0x340d631b7bdddcdbL // 0xcbf29ce484222325
    const val PRIME: Long = 0x100000001b3L
    private const val NONE = -1

    private const val WORLD_RNG_WORDS = 4

    fun of(world: World): Long {
        var h = OFFSET_BASIS
        h = mixInt(h, world.tick)
        h = mixInt(h, world.phase.ordinal)
        h = mixInt(h, world.units.size)
        for (i in 0 until world.units.size) {
            val u = world.units[i]
            h = mixInt(h, u.id)
            h = mixInt(h, u.team.ordinal)
            h = mixDouble(h, u.x)
            h = mixDouble(h, u.z)
            h = mixDouble(h, u.y)
            h = mixDouble(h, u.yaw)
            h = mixDouble(h, u.vx)
            h = mixDouble(h, u.vz)
            h = mixDouble(h, u.hp)
            h = mixInt(h, u.state.ordinal)
            h = mixInt(h, u.stateTicks)
            h = mixInt(h, u.targetId ?: NONE)
            h = mixInt(h, u.pendingAbility ?: NONE)
            for (c in u.cooldowns) h = mixInt(h, c)
            h = mixInt(h, u.knockback?.elapsed ?: NONE)
            h = mixInt(h, u.charge?.elapsed ?: NONE)
            h = mixInt(h, u.fear?.ticksRemaining ?: NONE)
            h = mixInt(h, u.behavior.ordinal)
            h = mixInt(h, u.chosenBehavior.ordinal)
            h = mixInt(h, u.attackerId ?: NONE)
            // Only once alerted: the hash of a battle without alarm stays what it was (engine.md §3.4).
            if (u.isAlerted) h = mixInt(h, 1)
        }
        h = mixProjectiles(h, world)
        for (w in 0 until WORLD_RNG_WORDS) h = mixLong(h, world.rng.stateWord(w))
        val siege = world.siege ?: return h
        h = mixBlazes(mixSiege(h, siege), world)
        return siege.dwelling?.let { mixDwelling(h, world, siege, it) } ?: h
    }

    private fun mixProjectiles(start: Long, world: World): Long {
        var h = mixInt(start, world.projectiles.size)
        for (i in 0 until world.projectiles.size) {
            val p = world.projectiles[i]
            h = mixInt(h, p.id)
            h = mixInt(h, p.ownerId)
            h = mixInt(h, p.targetId)
            h = mixDouble(h, p.x)
            h = mixDouble(h, p.y)
            h = mixDouble(h, p.z)
            h = mixInt(h, p.ticksRemaining)
        }
        return h
    }

    /** Without orderedBy, whose effect shows in orderPlace as soon as that hero moves. */
    private fun mixSiege(start: Long, siege: SiegeState): Long {
        var h = mixInt(start, siege.wavesSent)
        h = mixInt(h, siege.restTicks ?: NONE)
        h = mixInt(h, siege.order?.ordinal ?: NONE)
        h = mixDouble(h, siege.orderPlace?.x ?: 0.0)
        h = mixDouble(h, siege.orderPlace?.z ?: 0.0)
        h = mixInt(h, siege.heroes.size)
        for (i in 0 until siege.heroes.size) {
            val hero = siege.heroes[i]
            h = mixInt(h, hero.playerId)
            h = mixInt(h, hero.unitId ?: NONE)
            h = mixInt(h, hero.respawnTicks)
            h = mixDouble(h, hero.x)
            h = mixDouble(h, hero.z)
            h = mixDouble(h, hero.elevation)
            h = mixDouble(h, hero.yaw)
            h = mixInt(h, hero.strike ?: NONE)
            hero.chained?.let { h = mixInt(mixInt(h, it), hero.chainTicks) }
        }
        return h
    }

    /** Without the ids already struck: they follow from past states, and their number tells two fires apart. */
    private fun mixBlazes(start: Long, world: World): Long {
        // Only when some burn: the hash of a siege without fire stays what it was.
        var h = if (world.blazes.isEmpty()) start else mixInt(start, world.blazes.size)
        for (i in 0 until world.blazes.size) {
            val blaze = world.blazes[i]
            h = mixInt(h, blaze.owner.id)
            h = mixInt(h, blaze.ability)
            h = mixDouble(h, blaze.x)
            h = mixDouble(h, blaze.z)
            h = mixDouble(h, blaze.dirX)
            h = mixDouble(h, blaze.dirZ)
            h = mixDouble(h, blaze.run)
            h = mixInt(h, blaze.hitIds.size)
        }
        return h
    }

    /**
     * After the siege: what an escort adds to the world, to its heroes and to every unit. Without lastLurkerId,
     * which never changes.
     */
    private fun mixDwelling(start: Long, world: World, siege: SiegeState, dwelling: DwellingState): Long {
        var h = mixInt(start, if (dwelling.isLightSet) 1 else 0)
        h = mixInt(h, dwelling.shards)
        for (i in 0 until dwelling.def.hiddenShards.size) {
            h = mixInt(h, if (dwelling.def.hiddenShards[i] in dwelling.shardsLeft) 1 else 0)
        }
        for (i in 0 until dwelling.def.ruins.size) {
            h = mixInt(h, dwelling.raisedRuins.indexOf(dwelling.def.ruins[i].id))
        }
        for (i in 0 until siege.heroes.size) {
            val hero = siege.heroes[i]
            h = mixInt(h, if (hero.usesHands) 1 else 0)
            h = mixInt(h, hero.weapon ?: NONE)
            h = mixGifts(h, hero.gifts)
            h = mixGifts(h, hero.offer)
        }
        for (i in 0 until world.units.size) {
            h = mixInt(h, world.units[i].markedTicks)
            h = mixInt(h, world.units[i].slowedTicks)
        }
        return h
    }

    private fun mixGifts(start: Long, gifts: List<Gift>): Long {
        var h = mixInt(start, gifts.size)
        for (i in 0 until gifts.size) h = mixInt(h, gifts[i].ordinal)
        return h
    }

    /** 16 lowercase hex digits, unsigned, zero-padded (engine.md §3.4, "Forme texte"). */
    fun toHex(hash: Long): String = hash.toULong().toString(HEX_RADIX).padStart(HEX_DIGITS, '0')

    private fun mixByte(h: Long, b: Int): Long = (h xor (b and BYTE_MASK).toLong()) * PRIME

    /** Little-endian: lowest byte first. Unrolled, as it runs for every field of every unit every tick. */
    private fun mixInt(h: Long, v: Int): Long = mixByte(
        mixByte(mixByte(mixByte(h, v), v ushr SHIFT_8), v ushr SHIFT_16),
        v ushr SHIFT_24,
    )

    private fun mixLong(h: Long, v: Long): Long = mixInt(mixInt(h, v.toInt()), (v ushr Int.SIZE_BITS).toInt())

    /** −0.0 is normalised to 0.0 so that equal positions hash equally. */
    private fun mixDouble(h: Long, v: Double): Long = mixLong(h, (if (v == 0.0) 0.0 else v).toRawBits())

    private const val BYTE_MASK = 0xff
    private const val SHIFT_8 = 8
    private const val SHIFT_16 = 16
    private const val SHIFT_24 = 24
    private const val HEX_RADIX = 16
    private const val HEX_DIGITS = 16
}
