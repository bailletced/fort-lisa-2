package fortlisa.apps.server.siege

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import net.minestom.server.component.DataComponents
import net.minestom.server.coordinate.Pos
import net.minestom.server.entity.attribute.Attribute
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@EnvTest
internal class HeldWeaponTest {
    @Test
    fun `a clip shows one frame per tick, then the weapon at rest`() {
        val sword = HeldWeapon(WeaponShape.SWORD, BladeLook.COURAGE)

        val shown = listOf(0, 9, 10, 500).map { sword.at(HeldClip.SLASH_RIGHT, it) }

        assertEquals(
            listOf("slash_right/0", "slash_right/9", "idle/0", "idle/0"),
            shown.map { it.get(DataComponents.ITEM_MODEL)?.removePrefix("fortlisa:held/sword/courage/") },
        )
        assertEquals(sword.idle, shown.last())
    }

    @Test
    fun `a weapon refuses the clip of another shape, and a tick before the start`() {
        val lance = HeldWeapon(WeaponShape.LANCE, BladeLook.BARE)

        assertThrows<IllegalArgumentException> { lance.at(HeldClip.SLASH_LEFT, 0) }
        assertThrows<IllegalArgumentException> { lance.at(HeldClip.THRUST, -1) }
    }

    /** The client lowers a weapon for `20 / attack speed` ticks after a click, and a clip starts with one. */
    @Test
    fun `a held weapon leaves the client no time to lower it after a blow`(env: Env) {
        val player = env.createPlayer(env.createFlatInstance(), Pos(0.0, 42.0, 0.0))

        player.itemInMainHand = HeldWeapon(WeaponShape.SWORD, BladeLook.BARE).idle

        assertTrue(player.getAttributeValue(Attribute.ATTACK_SPEED) >= 20.0)
    }

    @Test
    fun `every frame of every weapon is in the resource pack, down to its texture`(@TempDir packDir: Path) {
        HeldWeaponPack.write(HELD_DIR, packDir)

        val pack = packDir.resolve("assets/fortlisa")
        for (weapon in allWeapons()) {
            for (clip in weapon.shape.clips) {
                for (tick in 0 until clip.ticks) {
                    val frame = checkNotNull(weapon.at(clip, tick).get(DataComponents.ITEM_MODEL))
                    val definition = pack.read("items", frame)
                    // Else the client plays the change of item at each tick.
                    assertEquals(JsonPrimitive(false), definition["hand_animation_on_swap"], frame)
                    assertEquals(frame, definition.getValue("model").jsonObject.getValue("model").jsonPrimitive.content)
                    val model = pack.read("models", frame)
                    assertTrue("firstperson_righthand" in model.getValue("display").jsonObject, frame)
                    val body = pack.read("models", model.getValue("parent").jsonPrimitive.content)
                    val texture = body.getValue("textures").jsonObject.getValue("0").jsonPrimitive.content
                    assertTrue(pack.resolve("textures/${texture.removePrefix("fortlisa:")}.png").exists(), texture)
                }
            }
        }
    }

    @Test
    fun `a clip that has not as many frames as ticks is refused`(@TempDir dir: Path) {
        val heldDir = dir.resolve("held")
        HELD_DIR.toFile().copyRecursively(heldDir.toFile())
        val clips = heldDir.resolve("clips.json")
        clips.writeText(clips.readText().replaceFirst(""""idle":[""", """"idle":[{"display":{}},"""))

        val refusal = assertThrows<IllegalStateException> { HeldWeaponPack.write(heldDir, dir.resolve("pack")) }

        assertEquals("sword idle: 2 frames, not 1", refusal.message)
    }

    private fun allWeapons(): List<HeldWeapon> =
        WeaponShape.entries.flatMap { shape -> BladeLook.entries.map { HeldWeapon(shape, it) } }

    private fun Path.read(kind: String, id: String): JsonObject =
        Json.parseToJsonElement(resolve("$kind/${id.removePrefix("fortlisa:")}.json").readText()).jsonObject

    private companion object {
        val HELD_DIR: Path = Path.of("assets", "held")
    }
}
