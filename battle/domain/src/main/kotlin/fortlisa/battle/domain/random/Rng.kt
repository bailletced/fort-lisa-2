package fortlisa.battle.domain.random

/**
 * xoshiro256** seeded with four successive SplitMix64 outputs (engine.md §3.3).
 * Its state is part of the state hash, even when no system draws from it.
 */
class Rng(seed: Long) {
    private var s0: Long
    private var s1: Long
    private var s2: Long
    private var s3: Long

    init {
        val seeder = SplitMix64(seed)
        s0 = seeder.next()
        s1 = seeder.next()
        s2 = seeder.next()
        s3 = seeder.next()
    }

    fun nextLong(): Long {
        val result = (s1 * STAR_1).rotateLeft(RESULT_ROTATION) * STAR_2
        val t = s1 shl STATE_SHIFT
        s2 = s2 xor s0
        s3 = s3 xor s1
        s1 = s1 xor s2
        s0 = s0 xor s3
        s2 = s2 xor t
        s3 = s3.rotateLeft(STATE_ROTATION)
        return result
    }

    /** (nextLong() ushr 11) × 2^-53: uniform in [0, 1). */
    fun nextDouble(): Double = (nextLong() ushr MANTISSA_DROP) * DOUBLE_UNIT

    /** ((nextLong() ushr 32) × bound) ushr 32: uniform in [0, bound) without division. */
    fun nextInt(bound: Int): Int {
        require(bound > 0) { "bound must be positive, was $bound" }
        return (((nextLong() ushr HALF) * bound) ushr HALF).toInt()
    }

    /** The 4 state words, in order, for the state hash (engine.md §3.4). */
    fun stateWord(index: Int): Long {
        if (index !in 0 until WORDS) throw IndexOutOfBoundsException("state word $index")
        return when (index) {
            0 -> s0
            1 -> s1
            2 -> s2
            else -> s3
        }
    }

    // STAR_1 to STATE_ROTATION and WORDS: the reference xoshiro256** (prng.di.unimi.it).
    // MANTISSA_DROP, HALF, DOUBLE_UNIT: the derivations of engine.md §3.3.
    private companion object {
        const val STAR_1 = 5L
        const val STAR_2 = 9L
        const val RESULT_ROTATION = 7
        const val STATE_SHIFT = 17
        const val STATE_ROTATION = 45
        const val MANTISSA_DROP = 11
        const val HALF = 32
        const val WORDS = 4
        const val DOUBLE_UNIT = 1.0 / (1L shl 53)
    }
}

/** Seeder of Rng (Steele, Lea, Flood). */
class SplitMix64(private var state: Long) {
    fun next(): Long {
        state += GOLDEN_GAMMA
        var z = state
        z = (z xor (z ushr SHIFT_1)) * MIX_1
        z = (z xor (z ushr SHIFT_2)) * MIX_2
        return z xor (z ushr SHIFT_3)
    }

    private companion object {
        const val GOLDEN_GAMMA = -0x61c8864680b583ebL // 0x9e3779b97f4a7c15
        const val MIX_1 = -0x40a7b892e31b1a47L // 0xbf58476d1ce4e5b9
        const val MIX_2 = -0x6b2fb644ecceee15L // 0x94d049bb133111eb
        const val SHIFT_1 = 30
        const val SHIFT_2 = 27
        const val SHIFT_3 = 31
    }
}
