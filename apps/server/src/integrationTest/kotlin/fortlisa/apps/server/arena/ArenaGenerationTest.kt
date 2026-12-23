package fortlisa.apps.server.arena

import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.infra.content.YamlContentCatalog
import net.minestom.server.instance.Instance
import net.minestom.server.instance.block.Block
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.nio.file.Path
import kotlin.test.assertEquals

/** ADR 0009 and architecture.md §Serveur: the instance blocks come from the ArenaDef, and from nothing else. */
@EnvTest
internal class ArenaGenerationTest {
    @Test
    fun `the floor covers the arena and the border rises on its outer ring`(env: Env) {
        val arena = YamlContentCatalog(Path.of("data")).resolve("mixed-20v20").definition.arena // flat-small
        val instance = env.createEmptyInstance()

        ArenaGenerator.generate(instance, arena)

        assertEquals(emptyList(), mismatches(instance, arena))
    }

    @Test
    fun `generating another arena first removes the blocks of the previous one`(env: Env) {
        val large = arena(sizeX = 24, sizeZ = 20, floorY = 10, borderHeight = 3)
        val small = arena(sizeX = 12, sizeZ = 10, floorY = 12, borderHeight = 1)
        val instance = env.createEmptyInstance()
        ArenaGenerator.generate(instance, large)

        ArenaGenerator.clear(instance, large)
        ArenaGenerator.generate(instance, small)

        assertEquals(emptyList(), mismatches(instance, small))
        assertEquals(Block.AIR, instance.getBlock(20, large.floorY, 15)) // floor of the large arena only
    }

    @Test
    fun `an unknown block id fails, naming the block`(env: Env) {
        val instance = env.createEmptyInstance()

        val error = assertThrows<IllegalArgumentException> {
            ArenaGenerator.generate(instance, arena(sizeX = 12, sizeZ = 10).copy(floorBlock = "grass_blok"))
        }

        assertEquals("unknown block 'grass_blok' in arena 'test-arena'", error.message)
    }

    /**
     * Every position whose block differs from the ArenaDef, scanned one block beyond the arena on each side and from
     * the floor to one block above the border.
     */
    private fun mismatches(instance: Instance, arena: ArenaDef): List<String> {
        for (chunkX in Math.floorDiv(-1, CHUNK_SIZE)..arena.sizeX / CHUNK_SIZE) {
            for (chunkZ in Math.floorDiv(-1, CHUNK_SIZE)..arena.sizeZ / CHUNK_SIZE) {
                instance.loadChunk(chunkX, chunkZ).join() // reading an unloaded chunk fails
            }
        }
        val found = mutableListOf<String>()
        for (x in -1..arena.sizeX) {
            for (z in -1..arena.sizeZ) {
                for (y in arena.floorY..arena.floorY + arena.borderHeight + 1) {
                    val expected = expectedBlock(arena, x, y, z)
                    val actual = instance.getBlock(x, y, z)
                    if (actual.compare(expected)) continue
                    found += "($x, $y, $z): ${actual.name()} instead of ${expected.name()}"
                }
            }
        }
        return found
    }

    /** The floor inside the arena, the border on its outer ring, air everywhere else. */
    private fun expectedBlock(arena: ArenaDef, x: Int, y: Int, z: Int): Block {
        val inside = x in 0 until arena.sizeX && z in 0 until arena.sizeZ
        val onRing = inside && (x == 0 || z == 0 || x == arena.sizeX - 1 || z == arena.sizeZ - 1)
        return when {
            inside && y == arena.floorY -> checkNotNull(Block.fromKey(arena.floorBlock))
            onRing && y <= arena.floorY + arena.borderHeight -> checkNotNull(Block.fromKey(arena.borderBlock))
            else -> Block.AIR
        }
    }

    private fun arena(sizeX: Int, sizeZ: Int, floorY: Int = 64, borderHeight: Int = 2) = ArenaDef(
        id = "test-arena",
        sizeX = sizeX,
        sizeZ = sizeZ,
        floorY = floorY,
        floorBlock = "grass_block",
        borderBlock = "stone_bricks",
        borderHeight = borderHeight,
        deployZones = emptyMap(),
    )

    private companion object {
        const val CHUNK_SIZE = 16
    }
}
