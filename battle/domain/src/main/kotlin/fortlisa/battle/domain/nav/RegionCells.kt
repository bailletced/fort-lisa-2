package fortlisa.battle.domain.nav

/**
 * Tells at once that a region has no cell around another one. When a river cuts the arena in two, every unit asks it
 * about every enemy: reading the cells one by one would take most of the tick.
 */
internal class RegionCells(private val regions: IntArray, private val sizeX: Int, private val sizeZ: Int) {
    /** By region, filled when first asked: at (i, j), how many cells of the region have a lower i and a lower j. */
    private val counts = arrayOfNulls<IntArray>(regions.size)
    private val width = sizeX + 1

    /** [region] has a cell at most [around] cells aside from (i, j), diagonals included. */
    fun isAnyAround(region: Int, i: Int, j: Int, around: Int): Boolean {
        val count = counts[region] ?: count(region).also { counts[region] = it }
        val fromI = (i - around).coerceIn(0, sizeX)
        val toI = (i + around + 1).coerceIn(0, sizeX)
        val fromJ = (j - around).coerceIn(0, sizeZ) * width
        val toJ = (j + around + 1).coerceIn(0, sizeZ) * width
        return count[toJ + toI] - count[toJ + fromI] - count[fromJ + toI] + count[fromJ + fromI] > 0
    }

    private fun count(region: Int): IntArray {
        val count = IntArray(width * (sizeZ + 1))
        for (j in 0 until sizeZ) {
            var inRow = 0
            for (i in 0 until sizeX) {
                if (regions[j * sizeX + i] == region) inRow += 1
                count[(j + 1) * width + i + 1] = count[j * width + i + 1] + inRow
            }
        }
        return count
    }
}
