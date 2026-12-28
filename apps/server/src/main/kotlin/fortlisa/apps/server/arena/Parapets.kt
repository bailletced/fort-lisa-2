package fortlisa.apps.server.arena

import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.def.Terrain
import net.minestom.server.coordinate.BlockVec
import net.minestom.server.instance.Instance
import net.minestom.server.instance.block.Block

/**
 * Invisible barriers around the top of the walls: the engine lets nobody fall from a wall (engine.md §8), so neither
 * must a player on foot. They stand over the cells beside the wall, except over a ladder, the way up and down, and
 * beyond a ladder, which a player could jump over.
 */
object Parapets {
    /** Blocks: a player does not jump over it. */
    private const val HEIGHT = 2

    fun raise(instance: Instance, arena: ArenaDef) = place(instance, barriersOf(arena), Block.BARRIER)

    fun remove(instance: Instance, arena: ArenaDef) = place(instance, barriersOf(arena), Block.AIR)

    /** Around [change], which builds [to] in place of [from]: only the barriers that differ, a few among hundreds. */
    fun move(instance: Instance, from: ArenaDef, to: ArenaDef, change: () -> Unit) {
        val before = barriersOf(from)
        val after = barriersOf(to)
        place(instance, before - after, Block.AIR)
        change()
        place(instance, after - before, Block.BARRIER)
    }

    private fun place(instance: Instance, at: Set<BlockVec>, block: Block) = at.forEach { instance.setBlock(it, block) }

    private fun barriersOf(arena: ArenaDef): Set<BlockVec> = buildSet {
        for (x in 0 until arena.sizeX) {
            for (z in 0 until arena.sizeZ) {
                val top = arena.highestWallBeside(x, z) ?: arena.highestLadderBeside(x, z)
                if (top == null || arena.isPassage(x, z, top)) continue
                val lowest = if (arena.isOnRing(x, z)) maxOf(top, arena.borderHeight) else top // never in the border
                for (height in lowest + 1..top + HEIGHT) add(BlockVec(x, arena.floorY + height, z))
            }
        }
    }

    /** One can walk there from the wall: another wall as high, or a ladder. A tower already stops everyone. */
    private fun ArenaDef.isPassage(x: Int, z: Int, height: Int): Boolean {
        if (isOnRing(x, z)) return false
        return when (terrainAt(x, z)) {
            Terrain.WALL -> wallHeightAt(x, z) == height
            Terrain.LADDER, Terrain.TOWER -> true
            Terrain.GROUND, Terrain.WATER -> false
        }
    }

    /** Null if there is no wall beside. */
    private fun ArenaDef.highestWallBeside(x: Int, z: Int): Int? =
        cellsBeside(x, z, Terrain.WALL).maxOfOrNull { (i, j) -> wallHeightAt(i, j) }

    /** Up to the wall it leans on; null if there is no ladder beside. */
    private fun ArenaDef.highestLadderBeside(x: Int, z: Int): Int? =
        cellsBeside(x, z, Terrain.LADDER).mapNotNull { (i, j) -> highestWallBeside(i, j) }.maxOrNull()

    /** Those of [terrain] among the cell and its 8 neighbours, inside the border. */
    private fun ArenaDef.cellsBeside(x: Int, z: Int, terrain: Terrain): List<Pair<Int, Int>> {
        val columns = maxOf(x - 1, 1)..minOf(x + 1, sizeX - 2)
        val rows = maxOf(z - 1, 1)..minOf(z + 1, sizeZ - 2)
        return columns.flatMap { i -> rows.map { j -> i to j } }.filter { (i, j) -> terrainAt(i, j) == terrain }
    }

    private fun ArenaDef.isOnRing(x: Int, z: Int): Boolean = x == 0 || z == 0 || x == sizeX - 1 || z == sizeZ - 1
}
