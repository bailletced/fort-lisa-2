package fortlisa.battle.domain.hash

import fortlisa.battle.domain.core.World

/** FNV-1a 64 over the little-endian bytes of the layout of engine.md §3.4. Allocates nothing. */
object StateHash {
    const val OFFSET_BASIS: Long = -0x340d631b7bdddcdbL // 0xcbf29ce484222325
    const val PRIME: Long = 0x100000001b3L
    private const val NONE = -1
    private const val WORLD_RNG_WORDS = 4

    fun of(world: World): Long {
        var h = OFFSET_BASIS
        h = int(h, world.tick)
        h = int(h, world.phase.ordinal)
        h = int(h, world.units.size)
        for (i in 0 until world.units.size) {
            val u = world.units[i]
            h = int(h, u.id)
            h = int(h, u.team.ordinal)
            h = double(h, u.x)
            h = double(h, u.z)
            h = double(h, u.y)
            h = double(h, u.yaw)
            h = double(h, u.vx)
            h = double(h, u.vz)
            h = double(h, u.hp)
            h = int(h, u.state.ordinal)
            h = int(h, u.stateTicks)
            h = int(h, u.targetId ?: NONE)
            h = int(h, u.pendingAbility ?: NONE)
            for (c in u.cooldowns) h = int(h, c)
            h = int(h, u.knockback?.elapsed ?: NONE)
        }
        h = int(h, world.projectiles.size)
        for (i in 0 until world.projectiles.size) {
            val p = world.projectiles[i]
            h = int(h, p.id)
            h = int(h, p.ownerId)
            h = int(h, p.targetId)
            h = double(h, p.x)
            h = double(h, p.y)
            h = double(h, p.z)
            h = int(h, p.ticksRemaining)
        }
        for (w in 0 until WORLD_RNG_WORDS) h = long(h, world.rng.stateWord(w))
        return h
    }

    /** 16 lowercase hex digits, unsigned, zero-padded (engine.md §3.4, "Forme texte"). */
    fun toHex(hash: Long): String = hash.toULong().toString(HEX_RADIX).padStart(HEX_DIGITS, '0')

    private fun byte(h: Long, b: Int): Long = (h xor (b and BYTE_MASK).toLong()) * PRIME

    /** Little-endian: lowest byte first. Unrolled, as it runs for every field of every unit every tick. */
    private fun int(h: Long, v: Int): Long = byte(
        byte(byte(byte(h, v), v ushr SHIFT_8), v ushr SHIFT_16),
        v ushr SHIFT_24,
    )

    private fun long(h: Long, v: Long): Long = int(int(h, v.toInt()), (v ushr Int.SIZE_BITS).toInt())

    /** −0.0 is normalised to 0.0 so that equal positions hash equally. */
    private fun double(h: Long, v: Double): Long = long(h, (if (v == 0.0) 0.0 else v).toRawBits())

    private const val BYTE_MASK = 0xff
    private const val SHIFT_8 = 8
    private const val SHIFT_16 = 16
    private const val SHIFT_24 = 24
    private const val HEX_RADIX = 16
    private const val HEX_DIGITS = 16
}
