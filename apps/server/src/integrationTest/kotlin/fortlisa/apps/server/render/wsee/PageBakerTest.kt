package fortlisa.apps.server.render.wsee

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import net.minestom.server.coordinate.Vec
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.writeText
import kotlin.math.sqrt
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** The item model of a pose holds each cube where a display per bone would have shown it (ADR 0026). */
internal class PageBakerTest {
    @TempDir
    lateinit var bonesDir: Path

    @Test
    fun `a cube is moved, turned and enlarged as its bone is`() {
        writeBone("arm", cube(from = "[8, 8, 8]", to = "[10, 12, 8.5]"))

        val element = bake(BonePose(Vec(0.0, 1.0, 0.0), Vec(0.5), quarterTurnAroundY)).single()

        // Its centre is (1, 2, 0.25) pixels from that of the item, 4 times as many sixteenths of a block; the bone
        // halves this, turns +X to -Z and +Z to +X, then lifts it by a block, 4 pixels of the baked model.
        assertVec(Vec(8.0 + 0.125, 8.0 + 1.0 + 4.0, 8.0 - 0.5), element.centre())
        assertVec(Vec(1.0, 2.0, 0.25), element.vec("to").sub(element.vec("from")))
        val yDegrees = element.getValue("rotation").jsonObject.getValue("y").jsonPrimitive.double
        assertEquals(90.0, yDegrees, DEGREES_TOLERANCE)
    }

    @Test
    fun `a cube turned in its bone turns with it, around the pivot of the bone`() {
        val upright = """{"x": 0, "y": 0, "z": 90, "origin": [8, 8, 8]}"""
        writeBone("arm", cube(from = "[8, 8, 7]", to = "[12, 10, 9]", upright), translation = "[16, 16, 16]")

        val element = bake(BonePose(Vec.ZERO, Vec.ONE, quarterTurnAroundY)).single()

        // In blocks: its centre (0.5, 0.25, 0) from the origin turns to (-0.25, 0.5, 0), and the pivot shifts it by
        // (-1, 1, -1) to (-1.25, 1.5, -1); the bone turns this to (-1, 1.5, 1.25). A block is 4 pixels.
        assertVec(Vec(8.0 - 4.0, 8.0 + 6.0, 8.0 + 5.0), element.centre())
        // Its X now points up, its Y to +Z: a quarter turn around x, then around z.
        val rotation = element.getValue("rotation").jsonObject
        val degrees = listOf("x", "y", "z").map { rotation.getValue(it).jsonPrimitive.double }
        listOf(90.0, 0.0, 90.0).zip(degrees).forEach { (expected, actual) ->
            assertEquals(expected, actual, DEGREES_TOLERANCE)
        }
    }

    @Test
    fun `the face under a cube goes, since only the ground sees it`() {
        writeBone("arm", cube(from = "[7, 7, 7]", to = "[9, 9, 9]"))

        assertEquals(setOf("north", "south", "east", "west", "up"), bake(REST).single().faces())
    }

    @Test
    fun `a cube wholly inside another shows no face`() {
        writeBone("arm", cube(from = "[4, 4, 4]", to = "[12, 12, 12]"), cube(from = "[6, 6, 6]", to = "[7, 7, 7]"))

        assertEquals(emptySet(), bake(REST).last().faces())
    }

    @Test
    fun `a face that comes out of another cube stays`() {
        writeBone("arm", cube(from = "[4, 4, 4]", to = "[12, 12, 12]"), cube(from = "[6, 6, 6]", to = "[7, 14, 7]"))

        val (body, post) = bake(REST)

        assertEquals(setOf("north", "south", "east", "west", "up"), body.faces())
        assertEquals(setOf("north", "south", "east", "west", "up"), post.faces())
    }

    @Test
    fun `a cube too far from the unit for an item model is refused`() {
        writeBone("arm", cube(from = "[4, 4, 4]", to = "[12, 12, 12]"))
        fun raisedBy(blocks: Double) = BonePose(Vec(0.0, blocks, 0.0), Vec.ONE, noTurn)

        bake(raisedBy(5.0)) // its top is 1 block above its centre: the 6 blocks a client accepts
        assertFailsWith<IllegalStateException> { bake(raisedBy(5.1)) }
    }

    @Test
    fun `a turn goes around x first, then around y`() {
        assertVec(Vec(1.0, 0.0, 0.0), Turn.ofEuler(90.0, 90.0, 0.0).apply(Vec(0.0, 1.0, 0.0))) // +Y to +Z, to +X
    }

    @Test
    fun `the angles of a turn give the same turn back`() {
        val turn = Turn.ofEuler(20.0, -50.0, 130.0)

        val (x, y, z) = turn.toEuler().let { listOf(it.x(), it.y(), it.z()) }

        assertVec(turn.apply(Vec(1.0, 2.0, 3.0)), Turn.ofEuler(x, y, z).apply(Vec(1.0, 2.0, 3.0)))
        assertVec(Vec(1.0, 2.0, 3.0), turn.applyInverse(turn.apply(Vec(1.0, 2.0, 3.0))))
    }

    @Test
    fun `the angles of a quarter turn around y keep the turn around x`() {
        val turn = Turn.ofEuler(30.0, 90.0, 0.0)

        val (x, y, z) = turn.toEuler().let { listOf(it.x(), it.y(), it.z()) }

        assertVec(turn.apply(Vec(1.0, 2.0, 3.0)), Turn.ofEuler(x, y, z).apply(Vec(1.0, 2.0, 3.0)))
    }

    @Test
    fun `a clip of an odd length ends in its last pose`() {
        val poses = List(4) { tick -> BonesPose(listOf(BonePose(Vec(tick.toDouble()), Vec.ONE, noTurn))) }

        val pages = FlipBook("ogre_far.bbmodel", ClipPoses("death", poses)).poses

        assertEquals(mapOf("ogre_far/death/0" to poses[0], "ogre_far/death/1" to poses[3]), pages)
    }

    private fun bake(pose: BonePose): List<JsonObject> =
        PageBaker(bonesDir, listOf("arm")).bake(BonesPose(listOf(pose))).getValue("elements").jsonArray
            .map { it.jsonObject }

    private fun writeBone(name: String, vararg cubes: String, translation: String = "[0, 0, 0]") =
        bonesDir.resolve("$name.json").writeText(
            """{"textures": {"0": "t"}, "elements": [${cubes.joinToString()}],
                "display": {"fixed": {"translation": $translation, "scale": [-4, 4, -4]}}}""",
        )

    private fun cube(from: String, to: String, rotation: String = STRAIGHT): String {
        val faces = listOf("north", "south", "east", "west", "up", "down").joinToString { """"$it": {}""" }
        return """{"from": $from, "to": $to, "faces": {$faces}, "rotation": $rotation}"""
    }

    private fun JsonObject.faces() = getValue("faces").jsonObject.keys

    private fun JsonObject.centre() = vec("from").add(vec("to")).div(2.0)

    private fun JsonObject.vec(name: String): Vec =
        getValue(name).jsonArray.map { it.jsonPrimitive.double }.let { (x, y, z) -> Vec(x, y, z) }

    private fun assertVec(expected: Vec, actual: Vec) =
        assertEquals(0.0, expected.distance(actual), TOLERANCE, "expected $expected, got $actual")

    private companion object {
        const val TOLERANCE = 1e-5
        const val STRAIGHT = """{"x": 0, "y": 0, "z": 0, "origin": [8, 8, 8]}"""

        /** An arc sine near 1 magnifies the rounding of the quaternion, given in floats. */
        const val DEGREES_TOLERANCE = 0.05
        val noTurn = floatArrayOf(0f, 0f, 0f, 1f)
        val REST = BonePose(Vec.ZERO, Vec.ONE, noTurn)
        val quarterTurnAroundY = floatArrayOf(0f, sqrt(0.5f), 0f, sqrt(0.5f))
    }
}
