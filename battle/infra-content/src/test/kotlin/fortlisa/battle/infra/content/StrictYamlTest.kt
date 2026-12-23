package fortlisa.battle.infra.content

import fortlisa.battle.application.reader.ContentException
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** docs/test-strategy.md §Tests nommés: every strict case (data-formats.md §Règles communes) names file and key. */
class StrictYamlTest {
    @TempDir
    lateinit var root: Path

    private fun resolveDuel(vararg overrides: Pair<String, String>): ContentException {
        ContentFiles.write(root, *overrides)
        val catalog = YamlContentCatalog(root, ModelValidator(root.resolve("models"), requireModels = false, warn = {}))
        return assertFailsWith<ContentException> { catalog.resolve("duel") }
    }

    @Test
    fun `an unknown key names the unit file and the key`() {
        val error = resolveDuel("units/footman.yaml" to ContentFiles.FOOTMAN + "\nmorale: 3")

        assertEquals("units/footman.yaml", error.file)
        assertEquals("morale", error.key)
    }

    @Test
    fun `an unknown key inside an ability names its path`() {
        val footman = ContentFiles.FOOTMAN.replace("animation: slash", "animation: slash, stun: 2")

        val error = resolveDuel("units/footman.yaml" to footman)

        assertEquals("units/footman.yaml", error.file)
        assertEquals("abilities[0].stun", error.key)
    }

    @Test
    fun `an unknown tag names the tag in the list`() {
        val error = resolveDuel(
            "units/troll.yaml" to ContentFiles.TROLL.replace("tags: [large]", "tags: [large, flying]"),
        )

        assertEquals("units/troll.yaml", error.file)
        assertEquals("tags[1]", error.key)
        assertTrue("flying" in error.message.orEmpty())
    }

    @Test
    fun `an unknown kind names the kind of the ability`() {
        val footman = ContentFiles.FOOTMAN.replace("kind: melee_strike", "kind: fireball")

        val error = resolveDuel("units/footman.yaml" to footman)

        assertEquals("units/footman.yaml", error.file)
        assertEquals("abilities[0].kind", error.key)
    }

    @Test
    fun `an unknown damage type is outside the closed set`() {
        val footman = ContentFiles.FOOTMAN.replace("type: hack", "type: fire")

        val error = resolveDuel("units/footman.yaml" to footman)

        assertEquals("abilities[0].damage.type", error.key)
    }

    @Test
    fun `a broken unit reference names the scenario entry`() {
        val error = resolveDuel("scenarios/duel.yaml" to ContentFiles.DUEL.replace("unit: troll", "unit: dragon"))

        assertEquals("scenarios/duel.yaml", error.file)
        assertEquals("armies.blue[0].unit", error.key)
    }

    @Test
    fun `a broken arena reference names the arena key of the scenario`() {
        val error = resolveDuel("scenarios/duel.yaml" to ContentFiles.DUEL.replace("arena: flat-small", "arena: swamp"))

        assertEquals("scenarios/duel.yaml", error.file)
        assertEquals("arena", error.key)
    }

    @Test
    fun `a value out of bounds names the key and the bound`() {
        val error = resolveDuel("units/troll.yaml" to ContentFiles.TROLL.replace("radius: 1.2", "radius: 3.5"))

        assertEquals("units/troll.yaml", error.file)
        assertEquals("radius", error.key)
        assertTrue("]0, 3]" in error.message.orEmpty(), error.message)
    }

    @Test
    fun `a unit deployed outside its zone fails the scenario with the engine rule`() {
        // flat-small's red zone covers x in [2, 19): x = 30 is in the neutral strip.
        val error = resolveDuel(
            "scenarios/duel.yaml" to ContentFiles.DUEL.replace("at: [12.0, 20.0]", "at: [30.0, 20.0]"),
        )

        assertEquals("scenarios/duel.yaml", error.file)
        assertEquals(null, error.key)
        assertTrue("UnitsDeployInsideTheirZoneRule" in error.message.orEmpty(), error.message)
    }
}
