package fortlisa.battle.domain.random

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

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
        val reference = Rng(7)
        val rng = Rng(7)
        repeat(100) {
            val expected = (reference.nextLong() ushr 11) * (1.0 / (1L shl 53))
            val actual = rng.nextDouble()
            assertEquals(expected, actual)
            assertTrue(actual >= 0.0 && actual < 1.0)
        }
    }

    @Test
    fun `nextInt maps the top 32 bits of nextLong onto the bound`() {
        val reference = Rng(7)
        val rng = Rng(7)
        repeat(100) {
            val expected = (((reference.nextLong() ushr 32) * 10) ushr 32).toInt()
            assertEquals(expected, rng.nextInt(10))
        }
    }

    @Test
    fun `nextInt rejects a bound that is not positive`() {
        assertFailsWith<IllegalArgumentException> { Rng(0).nextInt(0) }
    }

    @Test
    fun `state words follow the draws and only four exist`() {
        val rng = Rng(0)
        val before = (0..3).map { rng.stateWord(it) }
        rng.nextLong()
        assertTrue((0..3).map { rng.stateWord(it) } != before)
        assertFailsWith<IndexOutOfBoundsException> { rng.stateWord(4) }
    }
}
