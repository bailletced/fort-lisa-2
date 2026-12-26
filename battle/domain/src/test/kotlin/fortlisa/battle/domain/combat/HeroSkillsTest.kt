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
import fortlisa.battle.domain.def.HeroDef
import fortlisa.battle.domain.def.KnockbackDef
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.def.PlaceDef
import fortlisa.battle.domain.def.Terrain
import fortlisa.battle.domain.def.TerrainZone
import fortlisa.battle.domain.def.UnitDef
import fortlisa.battle.domain.def.WaveDef
import fortlisa.battle.domain.def.WeaponDef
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

    /** Strikes back at who strikes it. */
    private val hermit = TestDefinitions.hermit.copy(hp = 5000.0)

    /** A still enemy at (45, 20), 5 blocks ahead of the hero, who looks at it. */
    private fun definition(
        enemyX: Double = 45.0,
        enemyZ: Double = 20.0,
        enemy: UnitDef = hermit,
        hero: UnitDef = swordsman,
    ): MatchDefinition {
        val waves = listOf(WaveDef(restTicks = 5000, army = listOf(entry("footman", 10.0))))
        val lurkers = TestDefinitions.quietDwelling.copy(lurkers = listOf(entry("hermit", enemyX, enemyZ)))
        val base = TestDefinitions.dwelling(waves, lurkers, units = listOf(enemy))
        return base.copy(unitTypes = base.unitTypes.map { if (it.id == "wayfarer") hero else it })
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

    /** The same battle, whose hero and dwelling are changed. */
    private fun MatchDefinition.with(hero: HeroDef.() -> HeroDef = { this }, weapons: List<WeaponDef> = emptyList()) =
        checkNotNull(scenario.siege).let { siege ->
            val dwelling = checkNotNull(siege.dwelling).copy(weapons = weapons)
            copy(scenario = scenario.copy(siege = siege.copy(hero = siege.hero.hero(), dwelling = dwelling)))
        }

    @Test
    fun `a chain goes on until CHAIN_TICKS after the end of the blow`() {
        val first = swordsman.abilities[0]
        val window = first.windupTicks + first.recoverTicks + 14
        for ((wait, next) in listOf(window to "second", window + 1 to "sweep")) {
            val match = soloEscort(definition(enemyX = 30.0))
            match.look()
            match.strikes(HeroStrike.BLOW, ticks = 1)
            match.play(wait - 1)

            assertEquals(listOf(next), match.strikes(HeroStrike.BLOW, ticks = 1).blows(), "$wait ticks later")
        }
    }

    @Test
    fun `a weapon found breaks the chain`() {
        val lance = swordsman.abilities[3].copy(id = "lunge")
        val hero = swordsman.copy(abilities = swordsman.abilities + lance)
        val match = soloEscort(
            definition(enemyX = 30.0, hero = hero).with(weapons = listOf(WeaponDef("lunge", PlaceDef(50.0, 20.0)))),
        )
        match.look()
        match.strikes(HeroStrike.BLOW, ticks = 1)
        match.play(5)

        match.useHands()

        assertEquals("lunge", match.strikes(HeroStrike.BLOW, ticks = 20).blows().first())
    }

    @Test
    fun `a fall breaks the chain`() {
        // One blow of the hermit is enough for this hero, who comes back at once.
        val base = definition(enemyX = 48.0, hero = swordsman.copy(hp = 1.0))
        val match = soloEscort(base.with(hero = { copy(respawnTicks = 0) }))
        match.look()
        val fallenId = match.strikes(HeroStrike.BLOW, ticks = 1).last().heroView().unitId

        match.playUntil { it.heroView().unitId != fallenId }

        assertEquals("sweep", (match.strikes(HeroStrike.BLOW, ticks = 20).blows() - "sword_slash").first())
    }

    @Test
    fun `a fire launched from the top of a wall stays there, and spares who is at its foot`() {
        // A wall of 2 blocks across, 4 high; the hermit stands against its side, within the width of the fire.
        val wall = TerrainZone(Terrain.WALL, CellRect(44, 52, 19, 20), height = 4)
        val climber = swordsman.copy(traversal = mapOf(Terrain.LADDER to 1.0))
        val base = definition(enemyX = 48.0, enemyZ = 21.05 + hermit.radius, hero = climber)
        val high = base.copy(arena = base.arena.copy(terrain = listOf(wall)))
            .with(hero = { copy(at = PlaceDef(50.0, 20.5)) })
        val match = soloEscort(high)
        match.submit(MoveHero(7, 50.0, 20.5, elevation = 4.0, yaw = PI))
        match.step()

        val outputs = match.strikes(HeroStrike.SKILL, ticks = 1) + match.play(30)

        val fires = outputs.mapNotNull { it.siege?.blazes?.singleOrNull() }
        assertEquals(setOf(high.arena.floorY + 5.0), fires.map { it.y }.toSet())
        assertTrue(fires.minOf { it.x } in 44.0..45.5, "${fires.map { it.x }}")
        assertTrue(outputs.flatMap { it.events }.none { it is Damaged })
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
    fun `a fire strikes who stands against the wall that stops it, wherever its steps fall`() {
        val wall = TerrainZone(Terrain.WALL, CellRect(42, 43, 15, 25))
        // Its back to the wall: 0.05 block between them.
        val base = definition(enemyX = 44.05 + hermit.radius)
            .let { it.copy(arena = it.arena.copy(terrain = listOf(wall))) }
        for (step in 0..9) { // a fire runs half a block per tick
            val match = soloEscort(base)
            match.submit(MoveHero(7, 50.0 + step * 0.05, 20.0, elevation = 0.0, yaw = PI))
            match.play(5)

            val outputs = match.strikes(HeroStrike.SKILL, ticks = 1) + match.play(20)

            assertEquals(1, outputs.flatMap { it.events }.count { it is Damaged }, "from ${50.0 + step * 0.05}")
        }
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
    fun `a fire strikes as wide as its front, on both sides, and nobody behind`() {
        val reach = 1.0 + hermit.radius // half of the front, and the body it touches
        val struckByOffset = mapOf(
            (5.0 to 0.0) to true,
            (5.0 to reach - 0.05) to true,
            (5.0 to -reach + 0.05) to true,
            (5.0 to reach + 0.05) to false,
            (5.0 to -reach - 0.05) to false,
            (-1.5 to 0.0) to false,
        )
        for ((offset, isStruck) in struckByOffset) {
            val (ahead, aside) = offset
            // From (50, 20), along (−0.6, 0.8).
            val match = soloEscort(definition(50.0 - 0.6 * ahead - 0.8 * aside, 20.0 + 0.8 * ahead - 0.6 * aside))
            match.submit(MoveHero(7, 50.0, 20.0, elevation = 0.0, yaw = atan2(0.8, -0.6)))
            match.step()

            val outputs = match.strikes(HeroStrike.SKILL, ticks = 1) + match.play(30)

            assertEquals(isStruck, outputs.flatMap { it.events }.any { it is Damaged }, "$offset")
        }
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
    fun `a wall stops the fire of a hero that climbs, wherever its steps fall`() {
        val climber = swordsman.let { hero ->
            val abilities = hero.abilities.map { ability ->
                val params = ability.params
                if (params is BlazeParams) ability.copy(params = params.copy(speed = 22.0)) else ability
            }
            hero.copy(abilities = abilities, traversal = mapOf(Terrain.LADDER to 1.0))
        }
        val wall = TerrainZone(Terrain.WALL, CellRect(47, 47, 15, 25))
        val base = definition(hero = climber).let { it.copy(arena = it.arena.copy(terrain = listOf(wall))) }
        for (step in 0..10) { // a fire runs 1.1 blocks per tick
            val match = soloEscort(base)
            match.submit(MoveHero(7, 50.0 + step * 0.1, 20.0, elevation = 0.0, yaw = PI))
            match.play(5)

            val outputs = match.strikes(HeroStrike.SKILL, ticks = 1) + match.play(20)

            assertTrue(outputs.any { it.siege?.blazes?.size == 1 })
            assertTrue(outputs.flatMap { it.events }.none { it is Damaged }, "from ${50.0 + step * 0.1}")
        }
    }

    @Test
    fun `a fire throws along its way, even who stands aside of it`() {
        val match = soloEscort(definition(enemyZ = 21.0))
        match.look()

        val outputs = match.strikes(HeroStrike.SKILL, ticks = 1) + match.play(20)

        val thrown = outputs.flatMap { it.events }.filterIsInstance<KnockedBack>().single()
        assertEquals(-1.0, thrown.dirX, absoluteTolerance = 1e-9)
        assertEquals(0.0, thrown.dirZ, absoluteTolerance = 1e-9)
    }

    @Test
    fun `a fire passes under who flies`() {
        val match = soloEscort(definition(enemy = hermit.copy(altitude = 3.0)))
        match.look()

        val outputs = match.strikes(HeroStrike.SKILL, ticks = 1) + match.play(40)

        assertTrue(outputs.any { out -> out.siege?.blazes.orEmpty().any { it.x < 44.0 } })
        assertTrue(outputs.flatMap { it.events }.none { it is Damaged })
    }

    @Test
    fun `nothing throws nor interrupts a steady unit`() {
        val match = soloEscort(definition(enemyX = 48.0, enemy = hermit.copy(isSteady = true)))
        match.look()

        val outputs = match.strikes(HeroStrike.BLOW, ticks = 60) + match.strikes(HeroStrike.SKILL, ticks = 20)

        val events = outputs.flatMap { it.events }
        assertTrue(events.none { it is KnockedBack })
        // Struck without a pause, it lands every blow that it starts.
        val hero = outputs.first().heroView().unitId
        val started = events.count { it is AttackStarted && it.abilityId == "sword_slash" }
        val landed = events.count { it is Damaged && it.targetId == hero }
        assertTrue(started >= 2 && landed >= started - 1, "$landed of $started") // the last may not have landed yet
    }

    /** Hero 7 as if it had received [gift]: the light offers its gifts, until the one wanted is there. */
    private fun gifted(gift: Gift, enemyX: Double, enemy: UnitDef = hermit): Match {
        for (seed in 1L..20L) {
            val definition = definition(enemyX, enemy = enemy)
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
        val third = chain.first { out -> out.events.any { it is AttackStarted && it.abilityId == "third" } }.tick
        assertTrue(chain.first { it.siege?.blazes?.size == 1 }.tick > third)
        match.play(40)
        val skill = match.strikes(HeroStrike.SKILL, ticks = 1) + match.play(20)

        val fan = skill.map { it.siege?.blazes.orEmpty() }.first { it.size == 3 }.map { atan2(it.dirZ, -it.dirX) }
        // The hero looks along −x; 0.45 radian on each side.
        listOf(-0.45, 0.0, 0.45).zip(fan.sorted()).forEach { (expected, angle) ->
            assertEquals(expected, angle, absoluteTolerance = 1e-6)
        }
    }

    @Test
    fun `with patience, only the last blow freezes, on the ground`() {
        val match = gifted(Gift.PATIENCE, enemyX = 48.0)

        val outputs = match.strikes(HeroStrike.BLOW, ticks = 40)

        val third = outputs.first { out -> out.events.any { it is AttackStarted && it.abilityId == "third" } }.tick
        val freezing = outputs.first { out ->
            out.events.any { it is Afflicted && it.affliction == Affliction.FROZEN && it.ticks == 36 }
        }.tick
        assertTrue(freezing > third)
        assertEquals(1, outputs.flatMap { out -> out.type("hermit").map { it.y } }.distinct().size)
    }

    @Test
    fun `with patience, a frozen enemy thaws before it freezes again, and a steady one is only slowed`() {
        fun chains(enemy: UnitDef) = gifted(Gift.PATIENCE, enemyX = 48.0, enemy).strikes(HeroStrike.BLOW, ticks = 200)
        fun List<TickOutput>.afflictions(affliction: Affliction) =
            filter { out -> out.events.any { it is Afflicted && it.affliction == affliction } }.map { it.tick }

        val frozen = chains(hermit).afflictions(Affliction.FROZEN)
        assertTrue(frozen.size >= 2 && frozen.zipWithNext().all { (one, next) -> next - one > 36 }, "$frozen")

        val steady = chains(hermit.copy(isSteady = true))
        assertTrue(steady.afflictions(Affliction.SLOWED).isNotEmpty())
        assertEquals(emptyList(), steady.afflictions(Affliction.FROZEN))
        assertTrue(steady.flatMap { it.events }.none { it is KnockedBack })
    }

    @Test
    fun `with patience, a fire freezes who it reaches`() {
        val match = gifted(Gift.PATIENCE, enemyX = 45.0)

        val outputs = match.strikes(HeroStrike.SKILL, ticks = 1) + match.play(20)

        val frozen = outputs.flatMap { it.events }.filterIsInstance<Afflicted>()
            .filter { it.affliction == Affliction.FROZEN }
        assertEquals(listOf(36), frozen.map { it.ticks })
        assertEquals(listOf(36), outputs.flatMap { it.events }.filterIsInstance<KnockedBack>().map { it.ticks })
    }
}
