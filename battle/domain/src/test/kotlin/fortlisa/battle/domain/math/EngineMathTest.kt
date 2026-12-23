package fortlisa.battle.domain.math

import kotlin.test.Test
import kotlin.test.assertEquals

class EngineMathTest {
    @Test
    fun `every function returns the StrictMath value, frozen bit for bit`() {
        assertEquals(StrictMath.PI, EngineMath.PI)
        assertEquals(1.4142135623730951, EngineMath.sqrt(2.0))
        assertEquals(0.644217687237691, EngineMath.sin(0.7))
        assertEquals(0.7648421872844885, EngineMath.cos(0.7))
        assertEquals(2.677945044588987, EngineMath.atan2(1.0, -2.0))
        assertEquals(5.0, EngineMath.hypot(3.0, 4.0))
        assertEquals(2.5, EngineMath.abs(-2.5))
        assertEquals(-1.0, EngineMath.min(-1.0, 2.0))
        assertEquals(2.0, EngineMath.max(-1.0, 2.0))
        assertEquals(-2.0, EngineMath.floor(-1.5))
        assertEquals(-1.0, EngineMath.ceil(-1.5))
        assertEquals(180.0, EngineMath.toDegrees(StrictMath.PI))
    }

    @Test
    fun `clamp bounds a value on both sides`() {
        assertEquals(0.0, EngineMath.clamp(-0.5, 0.0, 1.0))
        assertEquals(1.0, EngineMath.clamp(1.5, 0.0, 1.0))
        assertEquals(0.25, EngineMath.clamp(0.25, 0.0, 1.0))
    }
}
