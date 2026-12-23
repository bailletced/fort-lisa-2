package fortlisa.battle.infra.content

/** A numeric bound of data-formats.md, with the text quoted by the error message. */
internal class Bound(val text: String, val test: (Double) -> Boolean) {
    companion object {
        val ANY = Bound("any number") { true }

        fun atLeast(min: Double) = Bound("≥ ${format(min)}") { it >= min }

        fun above(min: Double) = Bound("> ${format(min)}") { it > min }

        /** [min, max]. */
        fun between(min: Double, max: Double) = Bound("in [${format(min)}, ${format(max)}]") { it in min..max }

        /** ]min, max]. */
        fun aboveUpTo(min: Double, max: Double) = Bound("in ]${format(min)}, ${format(max)}]") { it > min && it <= max }

        /** [min, max[. */
        fun atLeastBelow(min: Double, max: Double) =
            Bound("in [${format(min)}, ${format(max)}[") { it >= min && it < max }

        /** Whole numbers without `.0`, so that integer bounds read naturally. */
        fun format(value: Double): String {
            val whole = value == Math.rint(value) && Math.abs(value) < EXACT_LONG
            return if (whole) value.toLong().toString() else value.toString()
        }

        private const val EXACT_LONG = 1e15
    }
}
