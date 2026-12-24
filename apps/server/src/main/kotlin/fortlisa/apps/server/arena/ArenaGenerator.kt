package fortlisa.apps.server.arena

import fortlisa.battle.domain.def.ArenaDef
import net.minestom.server.instance.Instance
import net.minestom.server.instance.block.Block

/**
 * Places the blocks of an [ArenaDef] in an instance (ADR 0009: the ArenaDef is the only source of both the engine's
 * grid and the blocks shown). architecture.md §Serveur: the floor at `floorY` on `[0, sizeX) × [0, sizeZ)`, and the
 * border on the outer ring, from `floorY + 1` to `floorY + borderHeight`.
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
        fill(instance, arena, floor = blockOf(arena.floorBlock, arena), border = blockOf(arena.borderBlock, arena))
    }

    /** Puts air back wherever [generate] placed a block of this arena. */
    fun clear(instance: Instance, arena: ArenaDef) {
        fill(instance, arena, floor = Block.AIR, border = Block.AIR)
    }

    private fun fill(instance: Instance, arena: ArenaDef, floor: Block, border: Block) {
        for (x in 0 until arena.sizeX) {
            for (z in 0 until arena.sizeZ) {
                instance.setBlock(x, arena.floorY, z, floor)
                val onRing = x == 0 || z == 0 || x == arena.sizeX - 1 || z == arena.sizeZ - 1
                if (!onRing) continue
                for (y in arena.floorY + 1..arena.floorY + arena.borderHeight) instance.setBlock(x, y, z, border)
            }
        }
    }

    private fun blockOf(blockId: String, arena: ArenaDef): Block =
        requireNotNull(Block.fromKey(blockId)) { "unknown block '$blockId' in arena '${arena.id}'" }
}
