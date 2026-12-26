package fortlisa.battle.infra.content

import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.def.CellRect
import fortlisa.battle.domain.def.Place
import fortlisa.battle.domain.def.PlaceDef
import fortlisa.battle.domain.def.Terrain
import fortlisa.battle.domain.def.TerrainZone

/** `data/arenas/<id>.yaml` → [ArenaDef] (data-formats.md §Arène). */
internal object ArenaYaml {
    val ID = Regex("[a-z0-9-]+")

    val PLACE = Regex("[a-z_]+")

    /** Minecraft block ids are written without the `minecraft:` namespace. */
    private val BLOCK = Regex("[a-z0-9_]+")
    private const val BLOCK_TEXT = "a block id without namespace ([a-z0-9_]+)"
    private val CELL_KEYS = listOf("minX", "maxX", "minZ", "maxZ")
    private const val MIN_SIZE = 8.0
    private const val MAX_SIZE = 512
    private const val MIN_FLOOR_Y = -64.0
    private const val MAX_FLOOR_Y = 300.0
    private const val DEFAULT_BORDER_HEIGHT = 2
    private val WALL_HEIGHT = Bound.between(1.0, 10.0)

    fun read(fields: YamlFields): ArenaDef {
        fields.allowOnly(listOf("id", "size", "floorY", "floorBlock", "border", "deployZones", "places", "terrain"))
        val id = fields.required("id").string(ID)
        val size = fields.required("size").fields()
        size.allowOnly(listOf("x", "z"))
        val sizeX = size.required("x").int(Bound.between(MIN_SIZE, MAX_SIZE.toDouble()))
        val sizeZ = size.required("z").int(Bound.between(MIN_SIZE, MAX_SIZE.toDouble()))
        val floorY = fields.required("floorY").int(Bound.between(MIN_FLOOR_Y, MAX_FLOOR_Y))
        val floorBlock = fields.required("floorBlock").string(BLOCK, BLOCK_TEXT)
        val border = fields.required("border").fields()
        border.allowOnly(listOf("block", "height"))
        val borderBlock = border.required("block").string(BLOCK, BLOCK_TEXT)
        val borderHeight =
            border.optional("height")?.int(WALL_HEIGHT) ?: DEFAULT_BORDER_HEIGHT
        val zones = fields.required("deployZones").fields()
        zones.allowOnly(Team.entries.map { it.name.lowercase() })
        val red = readDeployZone(zones.required("red").fields(), sizeX, sizeZ)
        val blue = readDeployZone(zones.required("blue").fields(), sizeX, sizeZ)
        if (overlap(red, blue)) fields.fail(fields.keyPath("deployZones"), "the red and blue zones overlap")
        return ArenaDef(
            id = id,
            sizeX = sizeX,
            sizeZ = sizeZ,
            floorY = floorY,
            floorBlock = floorBlock,
            borderBlock = borderBlock,
            borderHeight = borderHeight,
            deployZones = mapOf(Team.RED to red, Team.BLUE to blue),
            places = readPlaces(fields),
            terrain = readTerrain(fields, sizeX, sizeZ),
        )
    }

    private fun readPlaces(fields: YamlFields): Map<String, PlaceDef> {
        val places = fields.optional("places")?.fields() ?: return emptyMap()
        return places.keys.associateWith { name ->
            val keyPath = places.keyPath(name)
            if (!PLACE.matches(name)) places.fail(keyPath, "'$name' does not match $PLACE")
            if (name == Place.OWN_BASE || name == Place.ENEMY_BASE) {
                places.fail(keyPath, "reserved: the centre of a deploy zone")
            }
            val at = places.required(name).items()
            if (at.size != 2) places.fail(keyPath, "expected [x, z]")
            PlaceDef(at[0].double(), at[1].double())
        }
    }

    /** The terrain of a ruin is read without its arena: RuinsStayInsideTheBorderRule then checks that it fits. */
    fun readTerrain(fields: YamlFields, sizeX: Int = MAX_SIZE, sizeZ: Int = MAX_SIZE): List<TerrainZone> =
        fields.optional("terrain")?.items().orEmpty().map { item ->
            val zone = item.fields()
            zone.allowOnly(CELL_KEYS + listOf("type", "height"))
            val terrain = zone.required("type").enumValue(Terrain.entries, "terrain")
            if (terrain != Terrain.WALL && zone.contains("height")) {
                zone.fail(zone.keyPath("height"), "only allowed for a wall")
            }
            TerrainZone(terrain, readCells(zone, sizeX, sizeZ), zone.optional("height")?.int(WALL_HEIGHT))
        }

    private fun readDeployZone(zone: YamlFields, sizeX: Int, sizeZ: Int): CellRect {
        zone.allowOnly(CELL_KEYS)
        return readCells(zone, sizeX, sizeZ)
    }

    /** `1 ≤ min ≤ max ≤ size − 2`: the zone stays off the border ring. */
    private fun readCells(zone: YamlFields, sizeX: Int, sizeZ: Int): CellRect {
        val maxCellX = (sizeX - 2).toDouble()
        val maxCellZ = (sizeZ - 2).toDouble()
        val minX = zone.required("minX").int(Bound.between(1.0, maxCellX))
        val maxX = zone.required("maxX").int(Bound.between(minX.toDouble(), maxCellX))
        val minZ = zone.required("minZ").int(Bound.between(1.0, maxCellZ))
        val maxZ = zone.required("maxZ").int(Bound.between(minZ.toDouble(), maxCellZ))
        return CellRect(minX = minX, maxX = maxX, minZ = minZ, maxZ = maxZ)
    }

    /** Bounds are inclusive cells. */
    private fun overlap(a: CellRect, b: CellRect): Boolean {
        val acrossX = a.minX <= b.maxX && b.minX <= a.maxX
        val acrossZ = a.minZ <= b.maxZ && b.minZ <= a.maxZ
        return acrossX && acrossZ
    }
}
