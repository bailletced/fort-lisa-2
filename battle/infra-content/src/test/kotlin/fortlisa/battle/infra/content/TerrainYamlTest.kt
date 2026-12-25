package fortlisa.battle.infra.content

import fortlisa.battle.application.reader.ContentException
import fortlisa.battle.domain.def.CellRect
import fortlisa.battle.domain.def.HeightRange
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.def.Terrain
import fortlisa.battle.domain.def.TerrainZone
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** data-formats.md §Unité and §Arène: the keys `traversal` and `altitude` of a unit, and `terrain` of an arena. */
class TerrainYamlTest {
    @TempDir
    lateinit var root: Path

    private fun resolve(vararg overrides: Pair<String, String>): MatchDefinition {
        ContentFiles.write(root, *overrides)
        val modelValidator = ModelValidator(root.resolve("models"), requireModels = false, warn = {})
        return YamlContentCatalog(root, modelValidator).resolve("duel").definition
    }

    private fun traversalOf(yaml: String): Map<Terrain, Double> =
        resolve("units/footman.yaml" to ContentFiles.FOOTMAN + "\n" + yaml).unitTypes.first { it.id == "footman" }
            .traversal

    private fun terrainOf(yaml: String): List<TerrainZone> =
        resolve("arenas/flat-small.yaml" to ContentFiles.FLAT_SMALL + "\n" + yaml).arena.terrain

    @Test
    fun `a unit names the terrains it crosses and their cost`() {
        assertEquals(emptyMap(), traversalOf(""))
        assertEquals(
            mapOf(Terrain.WATER to 2.5, Terrain.LADDER to 1.0),
            traversalOf("traversal: { ladder: 1, water: 2.5 }"),
        )
    }

    @Test
    fun `a wrong traversal names its key`() {
        val wrong = mapOf(
            "traversal: { wall: 2.0 }" to "traversal.wall",
            "traversal: { tower: 2.0 }" to "traversal.tower",
            "traversal: { ground: 2.0 }" to "traversal.ground",
            "traversal: { lava: 2.0 }" to "traversal.lava",
            "traversal: { water: 0.9 }" to "traversal.water",
            "traversal: { water: 20.1 }" to "traversal.water",
        )
        for ((yaml, key) in wrong) {
            assertEquals(key, assertFailsWith<ContentException>(yaml) { traversalOf(yaml) }.key, yaml)
        }
    }

    @Test
    fun `a unit flies at the altitude it names, on the ground by default`() {
        fun altitudeOf(yaml: String) = resolve("units/footman.yaml" to ContentFiles.FOOTMAN + "\n" + yaml)
            .unitTypes.first { it.id == "footman" }.altitude

        assertEquals(0.0, altitudeOf(""))
        assertEquals(4.5, altitudeOf("altitude: 4.5"))
        val wrong = mapOf(
            "altitude: 0" to "altitude",
            "altitude: 8.1" to "altitude",
            "altitude: 4\ntraversal: { water: 2.0 }" to "traversal",
        )
        for ((yaml, key) in wrong) {
            assertEquals(key, assertFailsWith<ContentException>(yaml) { altitudeOf(yaml) }.key, yaml)
        }
    }

    @Test
    fun `an ability says how far it goes up and down, else its kind does`() {
        fun rangeOf(yaml: String) = resolve(
            "units/footman.yaml" to ContentFiles.FOOTMAN.replace("animation: slash", "animation: slash$yaml"),
        ).unitTypes.first { it.id == "footman" }.abilities[0].heightRange

        assertEquals(HeightRange.ARMS_LENGTH, rangeOf(""))
        assertEquals(HeightRange(up = 0.0, down = 6.0), rangeOf(", heightRange: { up: 0, down: 6 }"))
        val wrong = mapOf(
            ", heightRange: { up: 1 }" to "abilities[0].heightRange.down",
            ", heightRange: { up: -1, down: 6 }" to "abilities[0].heightRange.up",
        )
        for ((yaml, key) in wrong) {
            assertEquals(key, assertFailsWith<ContentException>(yaml) { rangeOf(yaml) }.key, yaml)
        }
    }

    @Test
    fun `an arena lists its terrains in the order of the file`() {
        val yaml = """
            terrain:
              - { type: wall, minX: 30, maxX: 30, minZ: 1, maxZ: 38 }
              - { type: ladder, minX: 30, maxX: 30, minZ: 20, maxZ: 20 }
              - { type: tower, minX: 31, maxX: 32, minZ: 5, maxZ: 6 }
              - { type: wall, minX: 34, maxX: 34, minZ: 1, maxZ: 2, height: 3 }
        """.trimIndent()

        assertEquals(emptyList(), terrainOf(""))
        assertEquals(
            listOf(
                TerrainZone(Terrain.WALL, CellRect(minX = 30, maxX = 30, minZ = 1, maxZ = 38)),
                TerrainZone(Terrain.LADDER, CellRect(minX = 30, maxX = 30, minZ = 20, maxZ = 20)),
                TerrainZone(Terrain.TOWER, CellRect(minX = 31, maxX = 32, minZ = 5, maxZ = 6)),
                TerrainZone(Terrain.WALL, CellRect(minX = 34, maxX = 34, minZ = 1, maxZ = 2), height = 3),
            ),
            terrainOf(yaml),
        )
    }

    @Test
    fun `a wrong terrain names its key`() {
        val wrong = mapOf(
            "terrain: [{ type: lava, minX: 30, maxX: 30, minZ: 1, maxZ: 2 }]" to "terrain[0].type",
            "terrain: [{ minX: 30, maxX: 30, minZ: 1, maxZ: 2 }]" to "terrain[0].type",
            "terrain: [{ type: wall, minX: 0, maxX: 30, minZ: 1, maxZ: 2 }]" to "terrain[0].minX",
            "terrain: [{ type: wall, minX: 30, maxX: 30, minZ: 1, maxZ: 39 }]" to "terrain[0].maxZ",
            "terrain: [{ type: wall, minX: 30, maxX: 30, minZ: 1, maxZ: 2, height: 11 }]" to "terrain[0].height",
            "terrain: [{ type: tower, minX: 30, maxX: 30, minZ: 1, maxZ: 2, height: 3 }]" to "terrain[0].height",
        )
        for ((yaml, key) in wrong) {
            assertEquals(key, assertFailsWith<ContentException>(yaml) { terrainOf(yaml) }.key, yaml)
        }
    }
}
