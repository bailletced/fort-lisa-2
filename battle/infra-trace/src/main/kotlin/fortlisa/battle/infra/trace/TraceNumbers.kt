package fortlisa.battle.infra.trace

import java.math.BigDecimal
import java.math.RoundingMode

/** data-formats.md §Trace, « Nombres »: the trace is for display, only `h` is authoritative. */
internal object TraceNumbers {
    private const val THREE = 3
    private const val ONE = 1

    /** Positions, yaw and every other double that is neither hp nor an amount. */
    fun threeDecimals(value: Double): Double = round(value, THREE)

    /** Hit points and damage amounts. */
    fun oneDecimal(value: Double): Double = round(value, ONE)

    private fun round(value: Double, decimals: Int): Double =
        BigDecimal.valueOf(value).setScale(decimals, RoundingMode.HALF_UP).toDouble()
}
