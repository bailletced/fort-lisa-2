package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.Afflicted
import fortlisa.battle.domain.api.Affliction
import fortlisa.battle.domain.api.AttackStarted
import fortlisa.battle.domain.api.Damaged
import fortlisa.battle.domain.api.Gift
import fortlisa.battle.domain.api.HeroStrike
import fortlisa.battle.domain.api.JoinSiege
import fortlisa.battle.domain.api.KnockedBack
import fortlisa.battle.domain.api.Match
import fortlisa.battle.domain.api.MoveHero
import fortlisa.battle.domain.api.StartBattle
import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.def.ArmyEntry
import fortlisa.battle.domain.def.BlazeParams
import fortlisa.battle.domain.def.CellRect
import fortlisa.battle.domain.def.CleaveParams
import fortlisa.battle.domain.def.KnockbackDef
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.def.Terrain
import fortlisa.battle.domain.def.TerrainZone
import fortlisa.battle.domain.def.UnitDef
import fortlisa.battle.domain.def.WaveDef
import fortlisa.battle.domain.fixtures.TestDefinitions
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** engine.md §11 (chains) and §6.6 (blaze): what a hero does with a sword, and what the gifts make of it. */
class HeroSkillsTest {
    /** Two light blows, then a third that throws; the skill is a fire of 10 blocks, half a block per tick. */
    private val swordsman: UnitDef = TestDefinitions.wayfarer.let { hero ->
        val (first, skill) = hero.abilities
        val light = first.copy(
            cooldownTicks = 6,
            next = "second",
            params = (first.params as CleaveParams).copy(knockback = null),
        )
        val throwing = KnockbackDef(distance = 2.0, height = 0.5, ticks = 6)
        val fire = skill.copy(id = "fire", kind = "blaze", range = 10.0, params = BlazeParams(10.0, 2.0, throwing))
        val last = first.copy(id = "third", params = first.params.copy(knockback = throwing))
        hero.copy(abilities = listOf(light, fire, light.copy(id = "second", next = "third"), last))
    }

    /** A still enemy at (45, 20), 5 blocks ahead of the hero, who looks at it. */
    private fun definition(enemyX: Double = 45.0, isSteady: Boolean = false): MatchDefinition {
        val waves = listOf(WaveDef(restTicks = 5000, army = listOf(entry("footman", 10.0))))
        val hermit = TestDefinitions.hermit.copy(hp = 5000.0, isSteady = isSteady)
        val lurkers = TestDefinitions.quietDwelling.copy(lurkers = listOf(entry("hermit", enemyX)))
        val base = TestDefinitions.dwelling(waves, lurkers, units = listOf(hermit))
        return base.copy(unitTypes = base.unitTypes.map { if (it.id == "wayfarer") swordsman else it })
    }

    private fun Match.strikes(ability: Int, ticks: Int): List<TickOutput> = List(ticks) {
        submit(HeroStrike(7, ability))
        step()
    }

    private fun List<TickOutput>.blows() = flatMap { it.events }.filterIsInstance<AttackStarted>().map { it.abilityId }

    @Test
    fun `blows follow each other in a chain, and only the last one throws`() {
        val match = soloEscort(definition(enemyX = 48.0))
        match.look()

        val outputs = match.strikes(HeroStrike.BLOW, ticks = 70)

        val blows = outputs.blows() - "sword_slash" // its enemy strikes back: nothing threw it yet
        assertEquals(listOf("sweep", "second", "third", "sweep"), blows.take(4))
        val thirdTick = outputs.first { out -> out.events.any { it is AttackStarted && it.abilityId == "third" } }.tick
        val thrown = outputs.first { out -> out.events.any { it is KnockedBack } }.tick
        assertTrue(thrown > thirdTick)
    }

    @Test
    fun `a chain left alone starts again from its first blow`() {
        val match = soloEscort(definition(enemyX = 48.0))
        match.look()
        match.submit(HeroStrike(7, HeroStrike.BLOW))
        match.play(60)

        assertEquals(listOf("sweep"), match.strikes(HeroStrike.BLOW, ticks = 2).blows())
    }

    @Test
    fun `a fire runs ahead, strikes once who it reaches, and stops at its range`() {
        val match = soloEscort(definition())
        match.look()

        val outputs = match.strikes(HeroStrike.SKILL, ticks = 1) + match.play(40)

        val fires = outputs.mapNotNull { it.siege?.blazes?.singleOrNull() }
        assertEquals(20, fires.size) // 10 blocks, half a block per tick
        assertEquals(-0.5, fires[1].x - fires[0].x, absoluteTolerance = 1e-9)
        assertEquals(1, outputs.flatMap { it.events }.count { it is Damaged })
        assertEquals(1, outputs.flatMap { it.events }.count { it is KnockedBack })
    }

    @Test
    fun `a fire launched askew strikes who is on its way, and not who is beside it`() {
        val base = definition()
        val siege = checkNotNull(base.scenario.siege)
        // Along (−0.8, 0.6) from the hero at (50, 20): one 5 blocks ahead, one 3 blocks aside of it.
        val lurkers = listOf(ArmyEntry("hermit", 46.0, 23.0, 1, 1, 1.0), ArmyEntry("hermit", 47.8, 25.4, 1, 1, 1.0))
        val dwelling = checkNotNull(siege.dwelling).copy(lurkers = lurkers)
        val match = soloEscort(base.copy(scenario = base.scenario.copy(siege = siege.copy(dwelling = dwelling))))
        match.submit(MoveHero(7, 50.0, 20.0, elevation = 0.0, yaw = atan2(0.6, -0.8)))

        val events = (match.strikes(HeroStrike.SKILL, ticks = 1) + match.play(40)).flatMap { it.events }

        val struck = events.filterIsInstance<KnockedBack>().single()
        assertEquals(-0.8, struck.dirX, absoluteTolerance = 1e-6)
        assertEquals(0.6, struck.dirZ, absoluteTolerance = 1e-6)
        assertEquals(listOf(struck.unitId), events.filterIsInstance<Damaged>().map { it.targetId })
    }

    @Test
    fun `a wall stops a fire`() {
        val wall = TerrainZone(Terrain.WALL, CellRect(47, 47, 15, 25))
        val match = soloEscort(definition().let { it.copy(arena = it.arena.copy(terrain = listOf(wall))) })
        match.look()

        val outputs = match.strikes(HeroStrike.SKILL, ticks = 1) + match.play(40)

        assertTrue(outputs.flatMap { it.events }.none { it is Damaged })
        assertTrue(outputs.mapNotNull { it.siege?.blazes?.singleOrNull() }.all { it.x > 48.0 })
    }

    @Test
    fun `nothing throws nor interrupts a steady unit`() {
        val match = soloEscort(definition(enemyX = 48.0, isSteady = true))
        match.look()

        val outputs = match.strikes(HeroStrike.BLOW, ticks = 60) + match.strikes(HeroStrike.SKILL, ticks = 20)

        assertTrue(outputs.flatMap { it.events }.count { it is Damaged } >= 4)
        assertTrue(outputs.flatMap { it.events }.none { it is KnockedBack })
    }

    /** Hero 7 as if it had received [gift]: the light offers its gifts, until the one wanted is there. */
    private fun gifted(gift: Gift, enemyX: Double): Match {
        for (seed in 1L..20L) {
            val definition = definition(enemyX)
            val match = Match(definition, seed)
            match.submit(JoinSiege(7))
            match.submit(StartBattle(7))
            match.step()
            val altar = match.setTheLight().heroView().offer.indexOf(gift)
            if (altar < 0) continue
            match.walk(56.0, if (altar == 0) 4.0 else 12.0)
            match.useHands()
            match.walk(50.0, 20.0)
            match.look()
            return match
        }
        error("$gift is never offered")
    }

    private fun Match.look() {
        submit(MoveHero(7, 50.0, 20.0, elevation = 0.0, yaw = PI))
        step()
    }

    @Test
    fun `with courage, the last blow launches a fire, and the skill three`() {
        val match = gifted(Gift.COURAGE, enemyX = 30.0)

        val chain = match.strikes(HeroStrike.BLOW, ticks = 60)
        assertTrue(chain.any { it.siege?.blazes?.size == 1 })
        match.play(40)
        val skill = match.strikes(HeroStrike.SKILL, ticks = 1) + match.play(20)

        assertEquals(3, skill.maxOf { it.siege?.blazes.orEmpty().size })
    }

    @Test
    fun `with patience, a fire freezes who it reaches`() {
        val match = gifted(Gift.PATIENCE, enemyX = 45.0)

        val outputs = match.strikes(HeroStrike.SKILL, ticks = 1) + match.play(20)

        val frozen = outputs.flatMap { it.events }.filterIsInstance<Afflicted>()
            .filter { it.affliction == Affliction.FROZEN }
        assertEquals(listOf(45), frozen.map { it.ticks })
        assertEquals(listOf(45), outputs.flatMap { it.events }.filterIsInstance<KnockedBack>().map { it.ticks })
    }
}
