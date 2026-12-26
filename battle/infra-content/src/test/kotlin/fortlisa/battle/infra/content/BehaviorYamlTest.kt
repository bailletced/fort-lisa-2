package fortlisa.battle.infra.content

import fortlisa.battle.application.reader.ContentException
import fortlisa.battle.domain.def.BehaviorDef
import fortlisa.battle.domain.def.EnemyCondition
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.def.PerceptionDef
import fortlisa.battle.domain.def.PlaceDef
import fortlisa.battle.domain.def.UnitDef
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** data-formats.md §Comportements: the keys `perception` and `behaviors` of a unit, and `places` of an arena. */
class BehaviorYamlTest {
    @TempDir
    lateinit var root: Path

    private fun resolve(vararg overrides: Pair<String, String>): MatchDefinition {
        ContentFiles.write(root, *overrides)
        val modelValidator = ModelValidator(root.resolve("models"), requireModels = false, warn = {})
        return YamlContentCatalog(root, modelValidator).resolve("duel").definition
    }

    private fun footmanWith(yaml: String): UnitDef =
        resolve("units/footman.yaml" to ContentFiles.FOOTMAN + "\n" + yaml).unitTypes.first { it.id == "footman" }

    private fun arenaWith(yaml: String): MatchDefinition =
        resolve("arenas/flat-small.yaml" to ContentFiles.FLAT_SMALL + "\n" + yaml)

    @Test
    fun `a unit without these keys perceives the whole arena and only engages`() {
        val footman = footmanWith("")

        assertNull(footman.perception)
        assertEquals(listOf(BehaviorDef.Engage(EnemyCondition.ENEMY_PERCEIVED)), footman.behaviors)
    }

    @Test
    fun `every behavior is read, in the order of the file`() {
        val footman = footmanWith(
            """
            perception: { radius: 8, leash: 12.5, alarm: 6 }
            behaviors:
              - { do: engage, when: attacked }
              - { do: engage, when: banner }
              - { do: avoid, when: enemy_perceived }
              - { do: advance, to: enemy_base }
              - { do: hold }
            """.trimIndent(),
        )

        assertEquals(PerceptionDef(radius = 8.0, leash = 12.5, alarm = 6.0), footman.perception)
        assertEquals(
            listOf(
                BehaviorDef.Engage(EnemyCondition.ATTACKED),
                BehaviorDef.Engage(EnemyCondition.BANNER),
                BehaviorDef.Avoid(EnemyCondition.ENEMY_PERCEIVED),
                BehaviorDef.Advance("enemy_base"),
                BehaviorDef.Hold,
            ),
            footman.behaviors,
        )
    }

    @Test
    fun `a guide and a steady unit are read`() {
        val footman = footmanWith("steady: true\nbehaviors: [{ do: lead, to: own_base }]")

        assertTrue(footman.isSteady)
        assertEquals(listOf<BehaviorDef>(BehaviorDef.Lead("own_base")), footman.behaviors)
        assertFalse(footmanWith("").isSteady)
    }

    @Test
    fun `a wrong perception or list names its key`() {
        val wrong = mapOf(
            "perception: { radius: 0, leash: 5 }" to "perception.radius",
            "perception: { radius: 8, leash: 7.9 }" to "perception.leash",
            "perception: { radius: 8, leash: 9, alarm: -1 }" to "perception.alarm",
            "steady: maybe" to "steady",
            "behaviors: [{ do: lead }]" to "behaviors[0].to",
            "perception: { radius: 8, leash: 9, angle: 90 }" to "perception.angle",
            "behaviors: []" to "behaviors",
            "behaviors: [{ do: dance }]" to "behaviors[0].do",
            "behaviors: [{ do: flee, when: attacked }]" to "behaviors[0].do", // forced by fear, never chosen
            "behaviors: [{ do: engage }]" to "behaviors[0].when",
            "behaviors: [{ do: avoid, when: bored }]" to "behaviors[0].when",
            "behaviors: [{ do: engage, when: attacked, to: own_base }]" to "behaviors[0].to",
            "behaviors: [{ do: advance }]" to "behaviors[0].to",
            "behaviors: [{ do: hold, when: attacked }]" to "behaviors[0].when",
            "behaviors: [{ do: advance, to: own_base }, { do: advance, to: enemy_base }]" to "behaviors[1]",
            "behaviors: [{ do: obey }, { do: advance, to: own_base }]" to "behaviors[1]",
            "behaviors: [{ do: advance, to: own_base }, { do: lead, to: enemy_base }]" to "behaviors[1]",
            "behaviors: [{ do: obey, to: own_base }]" to "behaviors[0].to",
            "behaviors: [{ do: hold }, { do: engage, when: attacked }]" to "behaviors[1]",
            "behaviors: [{ do: avoid, when: attacked }, { do: engage, when: attacked }]" to "behaviors[1]",
        )
        for ((yaml, key) in wrong) {
            assertEquals(key, assertFailsWith<ContentException>(yaml) { footmanWith(yaml) }.key, yaml)
        }
    }

    @Test
    fun `an arena names its places`() {
        assertEquals(emptyMap(), arenaWith("").arena.places)

        val arena = arenaWith("places: { old_mill: [32, 6.5] }").arena
        assertEquals(mapOf("old_mill" to PlaceDef(32.0, 6.5)), arena.places)
    }

    @Test
    fun `a wrong place names its key`() {
        val wrong = mapOf(
            "places: { enemy_base: [32, 6] }" to "places.enemy_base",
            "places: { own_base: [32, 6] }" to "places.own_base",
            "places: { Mill: [32, 6] }" to "places.Mill",
            "places: { mill: [32] }" to "places.mill",
            "places: { mill: [32, north] }" to "places.mill[1]",
        )
        for ((yaml, key) in wrong) {
            assertEquals(key, assertFailsWith<ContentException>(yaml) { arenaWith(yaml) }.key, yaml)
        }
    }
}
