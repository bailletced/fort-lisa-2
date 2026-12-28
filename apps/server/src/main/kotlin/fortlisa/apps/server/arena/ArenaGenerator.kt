package fortlisa.apps.server.arena

import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.def.Terrain
import net.minestom.server.coordinate.Vec
import net.minestom.server.instance.Instance
import net.minestom.server.instance.block.Block

/**
 * Places the blocks of an [ArenaDef] in an instance (ADR 0009: the ArenaDef is the only source of both the engine's
 * grid and the blocks shown). architecture.md §Serveur: the floor at `floorY` on `[0, sizeX) × [0, sizeZ)`, and the
 * border on the outer ring, from `floorY + 1` to `floorY + borderHeight`. A ladder is as high as its wall, towers rise
 * above everything. Water replaces the floor and is two blocks deep, so that swimmers sink into it: the arena then has
 * a bed.
 */
object ArenaGenerator {
    /** Two blocks of water, then the bed. */
    private const val BED_DEPTH = 2

    /**
     * Throws IllegalArgumentException, naming it, for a block id Minecraft does not know (CLAUDE.md rule 7). Run on the
     * command thread before a session is asked for, so that the tick task never meets an unknown block.
     */
    fun check(arena: ArenaDef) {
        blockOf(arena.floorBlock, arena)
        blockOf(arena.borderBlock, arena)
    }

    /** Throws IllegalArgumentException for a block id Minecraft does not know: see [check]. */
    fun generate(instance: Instance, arena: ArenaDef) {
        val floor = blockOf(arena.floorBlock, arena)
        val wall = blockOf(arena.borderBlock, arena)
        fill(instance, arena) { terrain, x, y, z ->
            when {
                y < arena.floorY - 1 -> floor
                y <= arena.floorY -> if (terrain == Terrain.WATER) Block.WATER else floor
                terrain == Terrain.WALL || terrain == Terrain.TOWER -> wall
                terrain == Terrain.LADDER -> ladderAt(arena, x, z)
                else -> Block.AIR
            }
        }
    }

    /** [to] over [from], of the same size: what stood higher goes. */
    fun replace(instance: Instance, from: ArenaDef, to: ArenaDef) {
        for (x in 0 until to.sizeX) {
            for (z in 0 until to.sizeZ) {
                val top = heightOf(terrainAt(to, x, z), to, x, z)
                val before = heightOf(terrainAt(from, x, z), from, x, z)
                for (height in top + 1..before) instance.setBlock(x, to.floorY + height, z, Block.AIR)
            }
        }
        generate(instance, to)
    }

    /** Against its wall, which it faces away from. */
    private fun ladderAt(arena: ArenaDef, x: Int, z: Int): Block {
        val wall = arena.wallBeside(x, z) ?: return Block.LADDER
        val facing = when {
            wall.minX < x -> "east"
            wall.minX > x -> "west"
            wall.minZ < z -> "south"
            else -> "north"
        }
        return Block.LADDER.withProperty("facing", facing)
    }

    /** Puts air back wherever [generate] placed a block of this arena. */
    fun clear(instance: Instance, arena: ArenaDef) = fill(instance, arena) { _, _, _, _ -> Block.AIR }

    private fun fill(
        instance: Instance,
        arena: ArenaDef,
        blockFor: (terrain: Terrain, x: Int, y: Int, z: Int) -> Block,
    ) {
        val lowest = if (arena.terrain.any { it.terrain == Terrain.WATER }) arena.floorY - BED_DEPTH else arena.floorY
        for (x in 0 until arena.sizeX) {
            for (z in 0 until arena.sizeZ) {
                val terrain = terrainAt(arena, x, z)
                val height = heightOf(terrain, arena, x, z)
                for (y in lowest..arena.floorY + height) {
                    val block = blockFor(terrain, x, y, z)
                    // A ruin raised during a battle changes a few blocks of thousands.
                    if (!instance.isShowing(x, y, z, block)) instance.setBlock(x, y, z, block)
                }
            }
        }
    }

    /** A chunk not loaded yet shows nothing: placing a block loads it. */
    private fun Instance.isShowing(x: Int, y: Int, z: Int, block: Block): Boolean =
        isChunkLoaded(Vec(x.toDouble(), y.toDouble(), z.toDouble())) && getBlock(x, y, z) == block

    private fun heightOf(terrain: Terrain, arena: ArenaDef, x: Int, z: Int): Int = when (terrain) {
        Terrain.TOWER -> arena.towerHeight
        Terrain.WALL, Terrain.LADDER -> if (isOnRing(arena, x, z)) arena.borderHeight else arena.wallHeightAt(x, z)
        Terrain.GROUND, Terrain.WATER -> 0
    }

    private fun terrainAt(arena: ArenaDef, x: Int, z: Int): Terrain =
        if (isOnRing(arena, x, z)) Terrain.WALL else arena.terrainAt(x, z)

    private fun isOnRing(arena: ArenaDef, x: Int, z: Int): Boolean =
        x == 0 || z == 0 || x == arena.sizeX - 1 || z == arena.sizeZ - 1

    private fun blockOf(blockId: String, arena: ArenaDef): Block =
        requireNotNull(Block.fromKey(blockId)) { "unknown block '$blockId' in arena '${arena.id}'" }
}
