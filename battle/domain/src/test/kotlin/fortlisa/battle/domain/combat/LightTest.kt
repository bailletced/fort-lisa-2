package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.BehaviorKind
import fortlisa.battle.domain.api.EndReason
import fortlisa.battle.domain.api.HeroStrike
import fortlisa.battle.domain.api.Match
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.MoveHero
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.api.UnitSpawned
import fortlisa.battle.domain.def.ArmyEntry
import fortlisa.battle.domain.def.DwellingDef
import fortlisa.battle.domain.def.WaveDef
import fortlisa.battle.domain.fixtures.TestDefinitions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** engine.md §12: the light leads its heroes to the hearth, waits for them, and starts the waves once it is there. */
class LightTest {
    private val waves = listOf(WaveDef(restTicks = 30, army = listOf(entry("footman", 10.0))))

    private fun Match.isLeading(): Boolean = step().light.behavior == BehaviorKind.ADVANCE

    @Test
    fun `the light goes to the hearth, and waits whenever its hero is too far behind`() {
        val match = soloEscort(TestDefinitions.dwelling(waves))
        assertTrue(match.play(20).last().light.z < 20.0) // the hero appears 5 blocks away

        match.walk(30.0, 34.0)
        val left = match.play(10).last().light
        val waiting = match.play(100).last().light
        assertEquals(left.x to left.z, waiting.x to waiting.z)
        assertTrue(!match.step().escort.isLightFollowed)

        match.walk(50.0, 14.0)
        assertTrue(match.step().escort.isLightFollowed)
        match.playUntil { it.escort.isLightSet }
    }

    @Test
    fun `no crowd holds back nor deflects the light on its way`() {
        fun pathOf(garrison: List<ArmyEntry>): List<Pair<Double, Double>> {
            val dwelling = TestDefinitions.quietDwelling.copy(garrison = garrison)
            return soloEscort(TestDefinitions.dwelling(waves, dwelling)).play(20).map { it.light.x to it.light.z }
        }
        val start = soloEscort(TestDefinitions.dwelling(waves)).play(1).last().light

        val alone = pathOf(emptyList())

        assertEquals(alone, pathOf(List(3) { entry("footman", start.x - 0.6 + 0.6 * it, start.z - 0.9) }))
    }

    @Test
    fun `one hero near is enough, and nobody at all does not hold it back`() {
        val duo = duoEscort(TestDefinitions.dwelling(waves))
        duo.submit(MoveHero(7, 30.0, 34.0, elevation = 0.0, yaw = 0.0))
        duo.walk(50.0, 12.0, playerId = 8)
        duo.playUntil { it.escort.isLightSet }

        siegeMatch(TestDefinitions.dwelling(waves)).playUntil { it.escort.isLightSet }
    }

    @Test
    fun `the light stops while an enemy is near, and goes on once it is dead`() {
        val hermit = TestDefinitions.hermit.copy(hp = 1.0)
        val dwelling = TestDefinitions.quietDwelling.copy(lurkers = listOf(entry("hermit", 52.0, 15.0)))
        val match = duoEscort(TestDefinitions.dwelling(waves, dwelling, units = listOf(hermit)))
        val stopped = match.play(60).last().light
        val later = match.play(60).last().light

        assertEquals(stopped.x to stopped.z, later.x to later.z)
        assertTrue(!match.isLeading())

        match.walk(52.0, 17.0)
        match.submit(HeroStrike(7, HeroStrike.SKILL)) // all around, for more than the hermit has left
        match.playUntil { it.escort.isLightSet }
    }

    @Test
    fun `its enemies can strike the light on its way, and its loss loses the siege`() {
        val brutes: DwellingDef = TestDefinitions.quietDwelling
            .copy(lurkers = List(3) { entry("troll", 52.0, 13.0 + 3 * it) })
        val match = soloEscort(TestDefinitions.dwelling(waves, brutes))
        match.walk(30.0, 34.0)

        while (match.phase != MatchPhase.ENDED) match.step()

        assertEquals(Team.RED to EndReason.OBJECTIVE, match.result?.run { winner to reason })
    }

    @Test
    fun `once in the hearth, the light wakes the garrison, gives its shards and starts the first rest`() {
        val dwelling = TestDefinitions.quietDwelling.copy(garrison = listOf(entry("pikeman", 60.0, 8.0)))
        val match = duoEscort(TestDefinitions.dwelling(waves, dwelling))
        match.walk(30.0, 35.0)
        assertNull(match.play(100).last().siege?.restTicks)

        val set = match.setTheLight()

        assertEquals(listOf(50.0, 8.0), listOf(set.light.x, set.light.z))
        assertEquals(1, set.type("pikeman").size)
        assertEquals(2, set.escort.shards)
        assertEquals(30, set.siege?.restTicks) // until the gifts are chosen
        val chosen = match.chooseGifts(7, 8)
        val wave = match.playUntil { it.type("footman").isNotEmpty() }
        assertEquals(chosen.tick + 30, wave.tick)
        assertTrue(wave.events.any { it is UnitSpawned })
        assertEquals(50.0 to 8.0, wave.light.x to wave.light.z) // it stays there
    }

    @Test
    fun `lurkers there from the start neither hold back the waves nor the victory`() {
        val idle = TestDefinitions.hermit
        val definition = TestDefinitions.dwelling(
            waves = listOf(WaveDef(restTicks = 0, army = listOf(entry("footman", 10.0)))),
            dwelling = TestDefinitions.quietDwelling
                .copy(garrison = listOf(entry("troll", 46.0, 14.0)), lurkers = listOf(entry("hermit", 60.0, 35.0))),
            units = listOf(idle),
        )
        val match = duoEscort(definition)
        assertEquals(0, match.step().siege?.enemies)
        match.setTheLight()
        assertEquals(1, match.chooseGifts(7, 8).siege?.enemies) // the first wave, without rest

        while (match.phase != MatchPhase.ENDED) match.step()

        assertEquals(Team.BLUE, match.result?.winner)
    }
}
