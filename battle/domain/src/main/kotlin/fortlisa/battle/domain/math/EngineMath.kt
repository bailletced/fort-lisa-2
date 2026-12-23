package fortlisa.battle.domain.math

/** The engine's only math entry point (engine.md §3.3): StrictMath gives the same bits on every JVM. */
object EngineMath {
    const val PI: Double = StrictMath.PI

    fun sqrt(v: Double): Double = StrictMath.sqrt(v)
    fun sin(v: Double): Double = StrictMath.sin(v)
    fun cos(v: Double): Double = StrictMath.cos(v)
    fun atan2(y: Double, x: Double): Double = StrictMath.atan2(y, x)
    fun hypot(x: Double, y: Double): Double = StrictMath.hypot(x, y)
    fun abs(v: Double): Double = StrictMath.abs(v)
    fun min(a: Double, b: Double): Double = StrictMath.min(a, b)
    fun max(a: Double, b: Double): Double = StrictMath.max(a, b)
    fun floor(v: Double): Double = StrictMath.floor(v)
    fun ceil(v: Double): Double = StrictMath.ceil(v)
    fun clamp(v: Double, lo: Double, hi: Double): Double = StrictMath.min(StrictMath.max(v, lo), hi)
    fun toDegrees(radians: Double): Double = StrictMath.toDegrees(radians)
}
