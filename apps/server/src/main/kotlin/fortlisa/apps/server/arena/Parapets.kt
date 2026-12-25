package fortlisa.apps.server.arena

import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.def.Terrain
import net.minestom.server.instance.Instance
import net.minestom.server.instance.block.Block

/**
 * Invisible barriers around the top of the walls: the engine lets nobody fall from a wall (engine.md §8), so neither
 * must a player on foot. They stand over the cells beside the wall, except over a ladder, the way up and down.
 */
object Parapets {
    /** Blocks: a player does not jump over it. */
    private const val HEIGHT = 2

    fun raise(instance: Instance, arena: ArenaDef) = place(instance, arena, Block.BARRIER)

    fun remove(instance: Instance, arena: ArenaDef) = place(instance, arena, Block.AIR)

    private fun place(instance: Instance, arena: ArenaDef, block: Block) {
        for (x in 0 until arena.sizeX) {
            for (z in 0 until arena.sizeZ) {
                val top = arena.highestWallBeside(x, z)
                if (top == null || arena.isPassage(x, z, top)) continue
                val lowest = if (arena.isOnRing(x, z)) maxOf(top, arena.borderHeight) else top // never in the border
                for (height in lowest + 1..top + HEIGHT) instance.setBlock(x, arena.floorY + height, z, block)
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

    /** Of the cell and its 8 neighbours, inside the border; null if none is a wall. */
    private fun ArenaDef.highestWallBeside(x: Int, z: Int): Int? {
        var highest: Int? = null
        for (i in x - 1..x + 1) {
            for (j in z - 1..z + 1) {
                val isInside = i in 1 until sizeX - 1 && j in 1 until sizeZ - 1
                if (isInside && terrainAt(i, j) == Terrain.WALL) highest = maxOf(highest ?: 0, wallHeightAt(i, j))
            }
        }
        return highest
    }

    private fun ArenaDef.isOnRing(x: Int, z: Int): Boolean = x == 0 || z == 0 || x == sizeX - 1 || z == sizeZ - 1
}
