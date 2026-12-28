package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.AttackStarted
import fortlisa.battle.domain.api.EndReason
import fortlisa.battle.domain.api.InvalidMatchDefinition
import fortlisa.battle.domain.api.Match
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.MatchResult
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.api.UnitSpawned
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.def.WaveDef
import fortlisa.battle.domain.fixtures.TestDefinitions
import kotlin.math.PI
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** engine.md §11: waves of attackers, and the banner whose loss ends the siege. */
class WaveTest {
    private fun Match.playToTheEnd(): List<TickOutput> = buildList {
        while (phase != MatchPhase.ENDED) add(step())
    }

    private fun List<TickOutput>.arrivals(): Map<Int, List<Int>> = associate { output ->
        output.tick to output.events.filterIsInstance<UnitSpawned>().map { it.unitId }
    }.filterValues { it.isNotEmpty() }

    @Test
    fun `a wave arrives once its rest is over, with the ids that follow`() {
        val wave = WaveDef(restTicks = 3, army = listOf(entry("footman", 10.0, count = 2)))
        val match = siegeMatch(TestDefinitions.siege(listOf(wave)))

        val outputs = List(6) { match.step() }

        assertEquals(mapOf(0 to listOf(1), 3 to listOf(2, 3)), outputs.arrivals())
        assertEquals(listOf(Team.BLUE, Team.RED, Team.RED), outputs.last().units.map { it.team })
    }

    @Test
    fun `the next rest starts when the last attacker is dead, and the last wave beaten wins the siege`() {
        // The lone footman dies to the troll beside the banner; the second wave is a footman too.
        val waves = List(2) { WaveDef(restTicks = 10, army = listOf(entry("footman", 18.0))) }
        val outputs = siegeMatch(TestDefinitions.siege(waves, blue = listOf(entry("troll", 46.0)))).run {
            playToTheEnd().also { assertEquals(MatchResult(Team.BLUE, tick, EndReason.ELIMINATION), result) }
        }

        val firstDeath = outputs.first { out -> out.tick > 10 && out.units.none { it.team == Team.RED && it.hp > 0.0 } }
        // Dead at the end of tick t: the rest covers the ticks t + 1 to t + 10.
        assertEquals(listOf(0, 10, firstDeath.tick + 11), outputs.arrivals().keys.toList())
    }

    @Test
    fun `the fall of the banner loses the siege, whoever else still defends it`() {
        val fragile = TestDefinitions.banner.copy(hp = 1.0)
        val definition = TestDefinitions.siege(
            waves = listOf(WaveDef(restTicks = 0, army = listOf(entry("archer", 18.0)))),
            blue = listOf(entry("hermit", 60.0, z = 4.0)), // fights only who strikes it
            units = listOf(TestDefinitions.hermit),
        ).let { siege -> siege.copy(unitTypes = siege.unitTypes.map { if (it.id == "banner") fragile else it }) }
        val match = siegeMatch(definition)

        match.playToTheEnd()

        assertEquals(MatchResult(Team.RED, match.tick, EndReason.OBJECTIVE), match.result)
    }

    @Test
    fun `nothing moves the banner, neither a crowd, a blow that throws nor terror`() {
        val rider = TestDefinitions.rider.copy(id = "shouter", abilities = TestDefinitions.rider.abilities.takeLast(1))
        val army = listOf(entry("troll", 17.0), entry("shouter", 12.0), entry("footman", 14.0, count = 6))
        val siege = TestDefinitions.siege(listOf(WaveDef(0, army)), maxTicks = 700, units = listOf(rider))

        val outputs = siegeMatch(siege).playToTheEnd()

        val banners = outputs.flatMap { it.type("banner") }.filter { it.hp > 0.0 }
        val stands = banners.map { Triple(it.x, it.z, it.state) }.toSet()
        assertEquals(setOf(Triple(55.0, 20.0, UnitStateKind.IDLE)), stands)
        val blows = outputs.flatMap { it.events }.filterIsInstance<AttackStarted>().map { it.abilityId }.toSet()
        assertEquals(setOf("sword_slash", "terror", "troll_smash"), blows)
    }

    @Test
    fun `its own army does not push the banner either`() {
        // 1.2 blocks from its centre, nearer than the two radii: 1.0 + 0.4.
        val around = listOf(entry("hermit", 56.2), entry("hermit", 53.8), entry("hermit", 55.0, 21.2))
        val calm = listOf(WaveDef(restTicks = 5000, army = listOf(entry("footman", 10.0))))
        val siege = TestDefinitions.siege(calm, blue = around, units = listOf(TestDefinitions.hermit))

        val outputs = siegeMatch(siege).play(100)

        val stands = outputs.map { it.type("banner").single() }.map { Triple(it.x, it.z, it.yaw) }.toSet()
        assertEquals(setOf(Triple(55.0, 20.0, PI)), stands)
    }

    @Test
    fun `attackers who are there from the start delay the first rest until their death`() {
        val waves = listOf(WaveDef(restTicks = 10, army = listOf(entry("footman", 18.0))))
        val siege = TestDefinitions.siege(waves, blue = listOf(entry("troll", 46.0)))
        val armies = siege.scenario.armies + (Team.RED to listOf(entry("footman", 18.0)))
        val match = siegeMatch(siege.copy(scenario = siege.scenario.copy(armies = armies)))

        val outputs = match.playToTheEnd()

        val death = outputs.first { out -> out.units.none { it.team == Team.RED && it.hp > 0.0 } }
        assertTrue(outputs.filter { it.tick <= death.tick }.all { it.siege?.restTicks == null })
        assertEquals(listOf(0, death.tick + 11), outputs.arrivals().keys.toList())
    }

    @Test
    fun `a wave may bring the first units that fly`() {
        // The arena has walls: the top of a tower is closed to who flies, which the grid must know from the start.
        val bird = TestDefinitions.footman.copy(id = "bird", altitude = 4.0, traversal = emptyMap())
        val waves = listOf(WaveDef(restTicks = 5, army = listOf(entry("bird", 18.0))))

        val output = siegeMatch(TestDefinitions.siege(waves, units = listOf(bird))).play(10).last()

        assertEquals(69.0, output.type("bird").single().y, 1e-9)
    }

    @Test
    fun `a wave is checked like an army, and a siege needs exactly one banner`() {
        fun violation(definition: MatchDefinition) =
            assertFailsWith<InvalidMatchDefinition> { Match(definition, seed = 1) }.rule

        val outside = listOf(WaveDef(restTicks = 0, army = listOf(entry("footman", 30.0))))
        assertEquals("UnitsDeployInsideTheirZoneRule", violation(TestDefinitions.siege(outside)))
        val unknown = listOf(WaveDef(restTicks = 0, army = listOf(entry("ogre", 10.0))))
        assertEquals("ScenarioUnitsExistRule", violation(TestDefinitions.siege(unknown)))
        val twoBanners = TestDefinitions.siege(emptyList(), blue = listOf(entry("banner", 50.0)))
        assertEquals("SiegesDefendOneBannerRule", violation(twoBanners))
    }

    @Test
    fun `a hero needs the two abilities that its player asks for`() {
        val siege = TestDefinitions.siege(emptyList())
        val oneBlow = TestDefinitions.champion.let { it.copy(abilities = it.abilities.take(1)) }
        val definition = siege.copy(unitTypes = siege.unitTypes.map { if (it.id == "champion") oneBlow else it })

        val error = assertFailsWith<InvalidMatchDefinition> { Match(definition, seed = 1) }

        assertEquals("HeroesHaveTwoAbilitiesRule", error.rule)
    }
}
