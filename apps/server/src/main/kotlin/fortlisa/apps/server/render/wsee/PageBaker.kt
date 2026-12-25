package fortlisa.apps.server.render.wsee

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import net.minestom.server.coordinate.Vec
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.math.abs

/**
 * Bakes poses of a converted model into one item model each: every cube of every bone, put where the client would draw
 * it with one display per bone. The faces nobody sees go: a client pays for each one. [bonesDir] holds the item models
 * WSEE wrote for the bones, [boneNames] their names in the order of the poses.
 */
internal class PageBaker(bonesDir: Path, boneNames: List<String>) {
    private val bones = boneNames.map { name -> Json.parseToJsonElement(bonesDir.resolve("$name.json").readText()) }
        .map { BakedBone(it.jsonObject) }

    fun bake(pose: Pose): JsonObject {
        check(pose is BonesPose) { "only a pose of bones can be baked, not $pose" }
        val cubes = bones.zip(pose.bones).flatMap { (bone, bonePose) -> bone.cubesIn(bonePose) }
        return buildJsonObject {
            put("textures", bones.first().textures)
            put("elements", JsonArray(cubes.map { it.toJson(others = cubes - it) }))
            put("display", FULL_SIZE)
        }
    }

    private companion object {
        /** A display turns its item by half a turn: the negative scales undo it. */
        val FULL_SIZE = Json.parseToJsonElement("""{"fixed": {"scale": [-$ENLARGED, $ENLARGED, -$ENLARGED]}}""")
    }
}

/** One bone of the item model [model]: its cubes, and the shift by which WSEE has them turn around its pivot. */
private class BakedBone(model: JsonObject) {
    val textures = model.getValue("textures")
    private val cubes = model.getValue("elements").jsonArray.map { cubeOf(it.jsonObject) }
    private val translation = model.getValue("display").jsonObject.getValue("fixed").jsonObject
        .getValue("translation").vec()

    /** In blocks; the half turn a display gives its item flips x and z. */
    private val shift = Vec(-translation.x(), translation.y(), -translation.z()).div(PIXELS)

    fun cubesIn(pose: BonePose): List<Cube> {
        val turn = Turn.ofQuaternion(pose.rotation)
        val scale = pose.scale.x() // the same on the three axes (assets/models/build-models.mjs)
        return cubes.map { cube ->
            val inBone = shift.add(toBlocks(cube.centre))
            val centre = toPixels(turn.apply(inBone).mul(scale).add(pose.translation))
            Cube(centre, cube.half.mul(scale), turn.after(cube.turn), cube.faces)
        }
    }

    private fun cubeOf(element: JsonObject): Cube {
        val from = element.getValue("from").vec()
        val to = element.getValue("to").vec()
        val rotation = element.getValue("rotation").jsonObject
        val origin = rotation.getValue("origin").vec()
        val (x, y, z) = listOf("x", "y", "z").map { rotation.getValue(it).jsonPrimitive.double }
        val turn = Turn.ofEuler(x, y, z)
        val centre = origin.add(turn.apply(from.add(to).div(2.0).sub(origin)))
        return Cube(centre, to.sub(from).div(2.0), turn, element.getValue("faces").jsonObject)
    }
}

/** A cube turned by [turn] around its [centre], in pixels; [half] is half its size, before the turn. */
private class Cube(val centre: Vec, val half: Vec, val turn: Turn, val faces: JsonObject) {
    fun toJson(others: List<Cube>): JsonObject = buildJsonObject {
        val euler = turn.toEuler()
        val (from, to) = centre.sub(half) to centre.add(half)
        check(fits(from) && fits(to)) { "a cube is more than 6 blocks away from the feet of its unit: $from to $to" }
        put("from", from.json())
        put("to", to.json())
        putJsonObject("rotation") {
            put("x", euler.x())
            put("y", euler.y())
            put("z", euler.z())
            put("origin", centre.json())
        }
        put("faces", JsonObject(faces.filterKeys { isSeen(NORMALS.getValue(it), others) }))
    }

    private fun isSeen(normal: Vec, others: List<Cube>): Boolean {
        if (turn.apply(normal).y() < DOWN) return false
        val corners = pointsOf(normal)
        return others.none { other -> corners.all(other::contains) }
    }

    /** The corners of the face on the side of [normal]: a cube, convex, that holds them holds the face. */
    private fun pointsOf(normal: Vec): List<Vec> {
        val sides = listOf(normal.x(), normal.y(), normal.z()).map { if (it == 0.0) listOf(-1.0, 1.0) else listOf(it) }
        val (xs, ys, zs) = sides
        return xs.flatMap { x -> ys.flatMap { y -> zs.map { z -> centre.add(turn.apply(half.mul(x, y, z))) } } }
    }

    private fun contains(point: Vec): Boolean {
        val inside = turn.applyInverse(point.sub(centre))
        return abs(inside.x()) < half.x() && abs(inside.y()) < half.y() && abs(inside.z()) < half.z()
    }

    private companion object {
        /** Pixels. A client refuses an item model beyond them: once enlarged, 6 blocks around the feet. */
        val ELEMENT_BOUNDS = -16.0..32.0

        fun fits(corner: Vec): Boolean = listOf(corner.x(), corner.y(), corner.z()).all { it in ELEMENT_BOUNDS }

        /** Within about 18° of straight down: from afar, such a face shows only under a raised club or a tall head. */
        const val DOWN = -0.95

        val NORMALS = mapOf(
            "east" to Vec(1.0, 0.0, 0.0),
            "west" to Vec(-1.0, 0.0, 0.0),
            "up" to Vec(0.0, 1.0, 0.0),
            "down" to Vec(0.0, -1.0, 0.0),
            "south" to Vec(0.0, 0.0, 1.0),
            "north" to Vec(0.0, 0.0, -1.0),
        )
    }
}

private const val PIXELS = 16.0

/** Blocks per 16 pixels: the most an item model can be enlarged, so the most room around the unit. */
private const val ENLARGED = 4.0
private val CENTRE = Vec(PIXELS / 2)

private fun toBlocks(pixels: Vec): Vec = pixels.sub(CENTRE).mul(ENLARGED / PIXELS)

private fun toPixels(blocks: Vec): Vec = blocks.mul(PIXELS / ENLARGED).add(CENTRE)

private fun JsonElement.vec(): Vec = jsonArray.map { it.jsonPrimitive.double }.let { (x, y, z) -> Vec(x, y, z) }

private fun Vec.json() = JsonArray(listOf(x(), y(), z()).map(::JsonPrimitive))

/** Writes [json] at `<this>/<name>.json`, folders included. */
internal fun Path.writeJson(name: String, json: JsonObject) {
    val file = resolve("$name.json")
    file.parent.createDirectories()
    file.writeText(json.toString())
}
