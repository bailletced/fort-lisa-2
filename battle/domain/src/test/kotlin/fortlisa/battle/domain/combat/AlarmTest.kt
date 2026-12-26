package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.BehaviorKind
import fortlisa.battle.domain.api.HeroStrike
import fortlisa.battle.domain.api.UnitView
import fortlisa.battle.domain.def.BehaviorDef
import fortlisa.battle.domain.def.EnemyCondition
import fortlisa.battle.domain.def.PerceptionDef
import fortlisa.battle.domain.def.WaveDef
import fortlisa.battle.domain.fixtures.TestDefinitions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** engine.md §5.2: a blow alerts those around; and some enemies want nothing but the banner. */
class AlarmTest {
    private val waves = listOf(WaveDef(restTicks = 5000, army = listOf(entry("footman", 10.0))))

    /** Notices who comes within 3 blocks, and alerts its allies within 8. */
    private val watcher = TestDefinitions.footman.copy(
        id = "watcher",
        perception = PerceptionDef(radius = 3.0, leash = 5.0, alarm = 8.0),
        behaviors = listOf(BehaviorDef.Engage(EnemyCondition.ENEMY_PERCEIVED), BehaviorDef.Hold),
    )

    @Test
    fun `one struck brings all those near, and leaves the others where they are`() {
        val lurkers = listOf(entry("watcher", 47.0), entry("watcher", 40.0), entry("watcher", 30.0))
        val dwelling = TestDefinitions.quietDwelling.copy(lurkers = lurkers)
        val match = soloEscort(TestDefinitions.dwelling(waves, dwelling, units = listOf(watcher)))
        match.submit(HeroStrike(7, HeroStrike.SKILL))

        val watchers: List<UnitView> = match.play(12).last().type("watcher")

        assertEquals(
            listOf(BehaviorKind.ENGAGE, BehaviorKind.ENGAGE, BehaviorKind.HOLD),
            watchers.sortedByDescending { it.x }.map { it.behavior },
        )
    }

    @Test
    fun `one that attacks brings the others, before anybody strikes back`() {
        // The first notices the hero at once, the second is too far to notice anybody.
        val lurkers = listOf(entry("watcher", 48.5), entry("watcher", 42.0))
        val dwelling = TestDefinitions.quietDwelling.copy(lurkers = lurkers)
        val match = soloEscort(TestDefinitions.dwelling(waves, dwelling, units = listOf(watcher)))

        val far = match.play(20).map { out -> out.type("watcher").minBy { it.x } }

        assertEquals(BehaviorKind.HOLD, far.first().behavior)
        assertEquals(BehaviorKind.ENGAGE, far.last().behavior)
    }

    @Test
    fun `an alerted unit pursues whoever flees, one without alarm gives up`() {
        for ((alarm, expected) in listOf(8.0 to BehaviorKind.ENGAGE, 0.0 to BehaviorKind.HOLD)) {
            val unit = watcher.copy(perception = PerceptionDef(radius = 3.0, leash = 5.0, alarm = alarm))
            val dwelling = TestDefinitions.quietDwelling.copy(lurkers = listOf(entry("watcher", 47.0)))
            val match = soloEscort(TestDefinitions.dwelling(waves, dwelling, units = listOf(unit)))
            match.submit(HeroStrike(7, HeroStrike.SKILL))
            match.play(12)

            match.walk(60.0, 36.0)

            assertEquals(expected, match.play(10).last().type("watcher").single().behavior, "alarm $alarm")
        }
    }

    @Test
    fun `who hunts the light goes past the hero who stands on its way`() {
        val hunter = TestDefinitions.footman
            .copy(id = "hunter", behaviors = listOf(BehaviorDef.Engage(EnemyCondition.BANNER), BehaviorDef.Hold))
        val dwelling = TestDefinitions.quietDwelling.copy(lurkers = listOf(entry("hunter", 40.0)))
        val match = soloEscort(TestDefinitions.dwelling(waves, dwelling, units = listOf(hunter)))

        val outputs = match.play(150)

        assertTrue(outputs.all { out -> out.type("hunter").all { it.targetId == null || it.targetId == out.light.id } })
        assertTrue(outputs.last().light.hp < outputs.first().light.hp)
    }
}
