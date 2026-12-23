package fortlisa.battle.infra.trace

import java.math.BigDecimal
import java.math.RoundingMode

/** data-formats.md §Trace, « Nombres »: the trace is for display, only `h` is authoritative. */
internal object TraceNumbers {
    private const val POSITION_DECIMALS = 3
    private const val HP_DECIMALS = 1

    /** Positions, yaw and every other double that is neither hp nor an amount. */
    fun position(value: Double): Double = round(value, POSITION_DECIMALS)

    /** Hit points and damage amounts. */
    fun hp(value: Double): Double = round(value, HP_DECIMALS)

    private fun round(value: Double, decimals: Int): Double =
        BigDecimal.valueOf(value).setScale(decimals, RoundingMode.HALF_UP).toDouble()
}
