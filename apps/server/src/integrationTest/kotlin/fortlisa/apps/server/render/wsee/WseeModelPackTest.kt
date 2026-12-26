package fortlisa.apps.server.render.wsee

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import net.minestom.server.component.DataComponents
import net.minestom.server.coordinate.Pos
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.assertTrue

@EnvTest
internal class WseeModelPackTest {
    /** ConvertedModels' output is WseeModelPack.load's: converting assets/models once more would only cost ~10 s. */
    @Test
    fun `the converted resource pack carries the pack mcmeta the 26_4_1 client needs`() {
        val packMcmeta = Files.readString(ConvertedModels.dir.resolve("resourcepack/pack.mcmeta"))

        assertTrue(""""min_format": [104, 0]""" in packMcmeta && """"max_format": [104, 0]""" in packMcmeta, packMcmeta)
    }

    @Test
    fun `every page a far unit can show is in the resource pack, within the bounds of an item model`(env: Env) {
        ConvertedModels.ensureLoaded()
        val assets = ConvertedModels.dir.resolve("resourcepack/assets/fortlisa")
        val looks = listOf("archer", "footman", "pikeman", "troll")
            .map { looksOf(it, env.createFlatInstance(), Pos.ZERO).far }

        for (clip in looks.flatMap { it.clips.values }) {
            for (tick in 0..clip.lengthTicks) {
                val page = (clip.at(tick) as Page).item.get(DataComponents.ITEM_MODEL).orEmpty()
                    .removePrefix("fortlisa:")
                assertTrue(""""model":"fortlisa:$page"""" in Files.readString(assets.resolve("items/$page.json")))
                val cubes = Json.parseToJsonElement(Files.readString(assets.resolve("models/$page.json")))
                    .jsonObject.getValue("elements").jsonArray.map { it.jsonObject }
                val bounds = cubes.flatMap { it.getValue("from").jsonArray + it.getValue("to").jsonArray }
                assertTrue(bounds.all { it.jsonPrimitive.double in -16.0..32.0 }, page)
            }
        }
    }

    @Test
    fun `the bones named after a glow shine by themselves, the others do not`() {
        val light = ConvertedModels.dir.resolve("resourcepack/assets/worldseed/models/mobs/light.bbmodel/normal")

        assertTrue(emissionsOf(light.resolve("glow_core_0.json")).all { it == 15 })
        assertTrue(emissionsOf(light.resolve("puff_0.json")).all { it == null })
    }

    private fun emissionsOf(bone: Path): List<Int?> =
        Json.parseToJsonElement(Files.readString(bone)).jsonObject.getValue("elements").jsonArray
            .map { it.jsonObject["light_emission"]?.jsonPrimitive?.int }
}
