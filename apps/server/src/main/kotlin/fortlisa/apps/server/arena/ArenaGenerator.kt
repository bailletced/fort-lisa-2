package fortlisa.apps.server.arena

import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.def.Terrain
import net.minestom.server.instance.Instance
import net.minestom.server.instance.block.Block

/**
 * Places the blocks of an [ArenaDef] in an instance (ADR 0009: the ArenaDef is the only source of both the engine's
 * grid and the blocks shown). architecture.md §Serveur: the floor at `floorY` on `[0, sizeX) × [0, sizeZ)`, and the
 * border on the outer ring, from `floorY + 1` to `floorY + borderHeight`. Walls and ladders are as high, towers higher;
 * water replaces the floor: units swim at its surface.
 */
object ArenaGenerator {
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
        fill(instance, arena) { terrain, isFloor ->
            when (terrain) {
                Terrain.GROUND -> if (isFloor) floor else Block.AIR
                Terrain.WALL, Terrain.TOWER -> if (isFloor) floor else wall
                Terrain.WATER -> if (isFloor) Block.WATER else Block.AIR
                Terrain.LADDER -> if (isFloor) floor else Block.LADDER
            }
        }
    }

    /** Puts air back wherever [generate] placed a block of this arena. */
    fun clear(instance: Instance, arena: ArenaDef) = fill(instance, arena) { _, _ -> Block.AIR }

    private fun fill(instance: Instance, arena: ArenaDef, blockFor: (terrain: Terrain, isFloor: Boolean) -> Block) {
        for (x in 0 until arena.sizeX) {
            for (z in 0 until arena.sizeZ) {
                val onRing = x == 0 || z == 0 || x == arena.sizeX - 1 || z == arena.sizeZ - 1
                val terrain = if (onRing) Terrain.WALL else arena.terrainAt(x, z)
                val height = if (terrain == Terrain.TOWER) arena.towerHeight else arena.borderHeight
                for (y in arena.floorY..arena.floorY + height) {
                    instance.setBlock(x, y, z, blockFor(terrain, y == arena.floorY))
                }
            }
        }
    }

    private fun blockOf(blockId: String, arena: ArenaDef): Block =
        requireNotNull(Block.fromKey(blockId)) { "unknown block '$blockId' in arena '${arena.id}'" }
}
