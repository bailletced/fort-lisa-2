package fortlisa.battle.domain.random

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class RngTest {
    @Test
    fun `SplitMix64 of 0 first yields the control value of engine md 3_3`() {
        assertEquals(0xe220a8397b1dcdafuL.toLong(), SplitMix64(0).next())
    }

    @Test
    fun `Rng of 0 yields the first outputs of the reference C xoshiro256 starstar`() {
        // Computed with the reference implementation of prng.di.unimi.it, seeded by 4 SplitMix64(0) outputs.
        val rng = Rng(0)
        assertEquals(0x99ec5f36cb75f2b4uL.toLong(), rng.nextLong())
        assertEquals(0xbf6e1f784956452auL.toLong(), rng.nextLong())
        assertEquals(0x1a5f849d4933e6e0uL.toLong(), rng.nextLong())
    }

    @Test
    fun `nextDouble keeps the top 53 bits of nextLong`() {
        // First nextLong() of Rng(0) is 0x99ec5f36cb75f2b4; (it ushr 11) × 2^-53 = 0.6012629994179048.
        assertEquals(0.6012629994179048, Rng(0).nextDouble())
    }

    @Test
    fun `nextInt maps the top 32 bits of nextLong onto the bound`() {
        // ((0x99ec5f36cb75f2b4 ushr 32) × 10) ushr 32 = 6.
        assertEquals(6, Rng(0).nextInt(10))
    }

    @Test
    fun `nextInt rejects a bound that is not positive`() {
        assertFailsWith<IllegalArgumentException> { Rng(0).nextInt(0) }
    }

    @Test
    fun `the four state words after one draw match the reference`() {
        val rng = Rng(0)
        rng.nextLong()

        val expected = listOf(0x74d38efba8e829b7uL, 0x8a9c6b4b5aaded14uL, 0xd831b65330fc88e0uL, 0xbc8312de64d85a7euL)
        assertEquals(expected.map { it.toLong() }, (0..3).map { rng.stateWord(it) })
        assertFailsWith<IndexOutOfBoundsException> { rng.stateWord(4) }
        assertFailsWith<IndexOutOfBoundsException> { rng.stateWord(-1) }
    }
}
