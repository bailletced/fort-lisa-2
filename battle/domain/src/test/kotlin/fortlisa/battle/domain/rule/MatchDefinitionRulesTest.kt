package fortlisa.battle.domain.rule

import fortlisa.battle.domain.api.InvalidMatchDefinition
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.combat.entry
import fortlisa.battle.domain.def.ArmyEntry
import fortlisa.battle.domain.def.BehaviorDef
import fortlisa.battle.domain.def.BlazeParams
import fortlisa.battle.domain.def.CellRect
import fortlisa.battle.domain.def.DwellingDef
import fortlisa.battle.domain.def.KnockbackDef
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.def.PlaceDef
import fortlisa.battle.domain.def.RuinDef
import fortlisa.battle.domain.def.Terrain
import fortlisa.battle.domain.def.TerrainZone
import fortlisa.battle.domain.def.WaveDef
import fortlisa.battle.domain.def.WeaponDef
import fortlisa.battle.domain.fixtures.TestDefinitions
import fortlisa.battle.domain.nav.Navigation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class MatchDefinitionRulesTest {
    // flat-small: red zone x ∈ [2, 19), z ∈ [2, 38) (bounds of the cells included).
    private fun redFootmanAt(x: Double, z: Double, blue: List<ArmyEntry> = emptyList()): MatchDefinition =
        TestDefinitions.definition(
            "zone",
            100,
            red = listOf(ArmyEntry("footman", atX = x, atZ = z, count = 1, rows = 1, spacing = 1.0)),
            blue = blue,
        )

    private fun violation(definition: MatchDefinition): String? = try {
        MatchDefinitionRules.checkAll(definition, Navigation.of(definition.arena))
        null
    } catch (e: InvalidMatchDefinition) {
        e.rule
    }

    @Test
    fun `the zone includes its min bound and the far edge of its max cell, nothing beyond`() {
        assertEquals(null, violation(redFootmanAt(2.0, 2.0)))
        assertEquals(null, violation(redFootmanAt(18.99, 37.99)))
        for ((x, z) in listOf(1.99 to 10.0, 19.0 to 10.0, 10.0 to 1.99, 10.0 to 38.0)) {
            assertEquals("UnitsDeployInsideTheirZoneRule", violation(redFootmanAt(x, z)), "($x, $z)")
        }
    }

    @Test
    fun `a unit outside its zone and on the ring is reported by the zone rule, second in engine md 4`() {
        assertEquals("UnitsDeployInsideTheirZoneRule", violation(redFootmanAt(0.5, 10.0)))
    }

    @Test
    fun `blue is checked against its own zone`() {
        val blueInRedZone = listOf(ArmyEntry("footman", atX = 10.0, atZ = 10.0, count = 1, rows = 1, spacing = 1.0))

        assertEquals("UnitsDeployInsideTheirZoneRule", violation(redFootmanAt(10.0, 10.0, blue = blueInRedZone)))
    }

    @Test
    fun `an army without zone is refused, an empty army needs none`() {
        val base = redFootmanAt(10.0, 10.0)
        val noZones = base.copy(arena = base.arena.copy(deployZones = emptyMap()))

        val error = assertFailsWith<InvalidMatchDefinition> {
            MatchDefinitionRules.checkAll(
                noZones,
                Navigation.of(noZones.arena),
            )
        }
        assertEquals("no deploy zone for the red army", error.message)
        val redZoneOnly = base.arena.copy(deployZones = base.arena.deployZones - Team.BLUE)
        assertEquals(null, violation(base.copy(arena = redZoneOnly)))
    }

    @Test
    fun `a unit that advances to a place unknown in the arena, or where it cannot stand, is refused`() {
        val base = redFootmanAt(10.0, 10.0)
        val scout = TestDefinitions.footman.copy(behaviors = listOf(BehaviorDef.Advance("mill")))
        val definition = base.copy(unitTypes = listOf(scout))

        assertEquals("BehaviorsLeadToAPlaceRule", violation(definition))
        val guide = scout.copy(behaviors = listOf(BehaviorDef.Lead("mill")))
        assertEquals("BehaviorsLeadToAPlaceRule", violation(base.copy(unitTypes = listOf(guide))))
        val onTheRing = PlaceDef(0.5, 10.0)
        val onTheFloor = PlaceDef(32.0, 20.0)
        for ((mill, expected) in listOf(onTheRing to "BehaviorsLeadToAPlaceRule", onTheFloor to null)) {
            val arena = base.arena.copy(places = mapOf("mill" to mill))
            assertEquals(expected, violation(definition.copy(arena = arena)), "$mill")
        }
    }

    @Test
    fun `a unit is deployed or sent into the water only if it swims`() {
        val lake = TerrainZone(Terrain.WATER, CellRect(minX = 8, maxX = 12, minZ = 8, maxZ = 12))
        val inWater = redFootmanAt(10.0, 10.0)
        val sentThere = redFootmanAt(15.0, 10.0)
        val sent = TestDefinitions.footman.copy(behaviors = listOf(BehaviorDef.Advance("lake")))
        val cases = listOf(
            Triple(inWater, TestDefinitions.footman, "UnitsStartOnValidPositionsRule"),
            Triple(sentThere, sent, "BehaviorsLeadToAPlaceRule"),
        )
        for ((base, unit, rule) in cases) {
            val arena = base.arena.copy(terrain = listOf(lake), places = mapOf("lake" to PlaceDef(10.0, 10.0)))
            val swimmer = unit.copy(traversal = mapOf(Terrain.WATER to 2.0))

            assertEquals(rule, violation(base.copy(arena = arena, unitTypes = listOf(unit))))
            assertEquals(null, violation(base.copy(arena = arena, unitTypes = listOf(swimmer))))
        }
    }

    @Test
    fun `a flying unit is deployed only if it passes above the walls`() {
        val base = redFootmanAt(10.0, 10.0) // walls of 2 blocks
        for ((altitude, rule) in listOf(1.9 to "UnitsFlyAboveTheWallsRule", 2.0 to null)) {
            val flyer = TestDefinitions.footman.copy(altitude = altitude)

            assertEquals(rule, violation(base.copy(unitTypes = listOf(flyer))), "altitude $altitude")
        }
        val highWall = TerrainZone(Terrain.WALL, CellRect(minX = 30, maxX = 30, minZ = 5, maxZ = 5), height = 5)
        val higher = base.copy(arena = base.arena.copy(terrain = listOf(highWall)))
        for ((altitude, rule) in listOf(4.9 to "UnitsFlyAboveTheWallsRule", 5.0 to null)) {
            val flyer = TestDefinitions.footman.copy(altitude = altitude)

            assertEquals(rule, violation(higher.copy(unitTypes = listOf(flyer))), "altitude $altitude, high wall")
        }
        val grounded = TestDefinitions.troll.copy(altitude = 1.0)
        assertEquals(null, violation(base.copy(unitTypes = listOf(TestDefinitions.footman, grounded))), "not deployed")
    }

    @Test
    fun `a unit that advances to two places is refused`() {
        for (other in listOf(BehaviorDef.Advance("enemy_base"), BehaviorDef.Lead("enemy_base"), BehaviorDef.Obey)) {
            val behaviors = listOf(BehaviorDef.Advance("own_base"), other)
            val definition = redFootmanAt(10.0, 10.0)
                .copy(unitTypes = listOf(TestDefinitions.footman.copy(behaviors = behaviors)))

            assertEquals("UnitsAdvanceToOnePlaceRule", violation(definition))
        }
    }

    @Test
    fun `a unit that is not the hero of a siege cannot launch a fire`() {
        val fire = TestDefinitions.footman.abilities.first().copy(
            kind = "blaze",
            params = BlazeParams(speed = 10.0, width = 2.0, KnockbackDef(distance = 2.0, height = 0.5, ticks = 6)),
        )
        val base = redFootmanAt(10.0, 10.0)
        val definition = base.copy(unitTypes = listOf(TestDefinitions.footman.copy(abilities = listOf(fire))))

        assertEquals("OnlyHeroesLaunchBlazesRule", violation(definition))
    }

    @Test
    fun `the type of the hero may launch fires, but not among the soldiers too`() {
        val base = TestDefinitions.dwelling(listOf(WaveDef(0, listOf(entry("footman", 10.0)))))
        val siege = checkNotNull(base.scenario.siege)
        val fire = BlazeParams(speed = 10.0, width = 2.0, KnockbackDef(distance = 2.0, height = 0.5, ticks = 6))
        val burning = base.copy(
            unitTypes = base.unitTypes.map { unit ->
                val skill = unit.abilities.last().copy(kind = "blaze", params = fire)
                if (unit.id == siege.hero.unit) unit.copy(abilities = unit.abilities.dropLast(1) + skill) else unit
            },
        )
        val blue = burning.scenario.armies.getValue(Team.BLUE) + entry(siege.hero.unit, 50.0)
        val soldiers = burning.scenario.copy(armies = burning.scenario.armies + (Team.BLUE to blue))

        assertEquals(null, violation(burning))
        assertEquals("OnlyHeroesLaunchBlazesRule", violation(burning.copy(scenario = soldiers)))
    }

    @Test
    fun `a chain that leads to no ability of the unit is refused`() {
        val slash = TestDefinitions.footman.abilities.first()
        val base = redFootmanAt(10.0, 10.0)
        fun chained(next: String): String? {
            val footman = TestDefinitions.footman.copy(abilities = listOf(slash.copy(next = next)))
            return violation(base.copy(unitTypes = listOf(footman)))
        }

        assertEquals("ChainsLeadToAnAbilityOfTheUnitRule", chained("troll_smash"))
        assertEquals(null, chained(slash.id))
    }

    @Test
    fun `an unknown unit in the blue army is refused`() {
        val ghost = listOf(ArmyEntry("ghost", atX = 50.0, atZ = 10.0, count = 1, rows = 1, spacing = 1.0))

        val error = assertFailsWith<InvalidMatchDefinition> {
            val definition = redFootmanAt(10.0, 10.0, blue = ghost)
            MatchDefinitionRules.checkAll(definition, Navigation.of(definition.arena))
        }
        assertEquals("ScenarioUnitsExistRule", error.rule)
        assertEquals("unknown unit 'ghost' in the blue army", error.message)
    }

    @Test
    fun `a unit too close to the border for its radius is refused`() {
        // A troll (radius 1.2) at x = 2.1 is 1.1 from the ring square [0, 1).
        val definition = TestDefinitions.definition(
            "border",
            100,
            red = listOf(ArmyEntry("troll", atX = 2.1, atZ = 10.0, count = 1, rows = 1, spacing = 1.0)),
            blue = emptyList(),
        )

        assertEquals("UnitsStartOnValidPositionsRule", violation(definition))
    }

    @Test
    fun `a ladder leans on a wall beside it, on any side but not at a corner`() {
        val ladder = zone(Terrain.LADDER, 30, 20)

        assertEquals("LaddersLeanOnAWallRule", ruleFor(ladder))
        assertEquals("LaddersLeanOnAWallRule", ruleFor(ladder, zone(Terrain.WALL, 31, 21)))
        for ((i, j) in listOf(29 to 20, 31 to 20, 30 to 19, 30 to 21)) {
            assertEquals(null, ruleFor(ladder, zone(Terrain.WALL, i, j)), "wall at ($i, $j)")
        }
        assertEquals(null, ruleFor(ladder, zone(Terrain.GROUND, 30, 20)), "a later zone removes the ladder")
    }

    @Test
    fun `every cell of a ladder zone leans on a wall, along x as along z`() {
        val alongX = TerrainZone(Terrain.LADDER, CellRect(minX = 30, maxX = 32, minZ = 20, maxZ = 20))
        val alongZ = TerrainZone(Terrain.LADDER, CellRect(minX = 30, maxX = 30, minZ = 20, maxZ = 22))
        val wallAlongX = TerrainZone(Terrain.WALL, CellRect(minX = 30, maxX = 31, minZ = 19, maxZ = 19))
        val wallAlongZ = TerrainZone(Terrain.WALL, CellRect(minX = 29, maxX = 29, minZ = 20, maxZ = 21))
        assertEquals("LaddersLeanOnAWallRule", ruleFor(alongX, wallAlongX))
        assertEquals("LaddersLeanOnAWallRule", ruleFor(alongZ, wallAlongZ))
        assertEquals(null, ruleFor(alongX, wallAlongX, zone(Terrain.WALL, 32, 19)))
        assertEquals(null, ruleFor(alongZ, wallAlongZ, zone(Terrain.WALL, 29, 22)))
    }

    @Test
    fun `the walls beside a ladder have one height`() {
        val ladder = zone(Terrain.LADDER, 30, 20)
        val low = zone(Terrain.WALL, 31, 20).copy(height = 1)

        assertEquals("LaddersLeadToOneHeightRule", ruleFor(ladder, zone(Terrain.WALL, 29, 20), low))
        assertEquals(null, ruleFor(ladder, zone(Terrain.WALL, 29, 20).copy(height = 1), low))
    }

    private fun zone(terrain: Terrain, i: Int, j: Int) = TerrainZone(terrain, CellRect(i, i, j, j))

    private fun ruleFor(vararg terrain: TerrainZone): String? {
        val base = redFootmanAt(10.0, 10.0)
        return violation(base.copy(arena = base.arena.copy(terrain = terrain.toList())))
    }

    private fun dwellingViolation(change: (DwellingDef) -> DwellingDef): String? {
        val waves = listOf(WaveDef(restTicks = 0, army = listOf(ArmyEntry("footman", 10.0, 20.0, 1, 1, 1.0))))
        return violation(TestDefinitions.dwelling(waves, change(TestDefinitions.quietDwelling)))
    }

    private fun ruin(cells: CellRect, terrain: Terrain = Terrain.WALL) = RuinDef(
        id = "ruin",
        at = PlaceDef(32.0, 20.0),
        terrain = listOf(TerrainZone(terrain, cells)),
        garrison = emptyList(),
    )

    @Test
    fun `a dwelling needs a hearth, a next door, two altars and six ruins at most`() {
        assertEquals("DwellingsAreCompleteRule", dwellingViolation { it.copy(hearth = "nowhere") })
        val doorless = TestDefinitions.dwelling(emptyList()).let {
            it.copy(arena = it.arena.copy(places = it.arena.places - "door"))
        }
        assertEquals("DwellingsAreCompleteRule", violation(doorless))
        val many = List(7) { ruin(CellRect(34, 34, 3 + 4 * it, 3 + 4 * it)) }
        assertEquals("DwellingsAreCompleteRule", dwellingViolation { it.copy(ruins = many) })
        assertEquals(null, dwellingViolation { it.copy(ruins = many.drop(1)) })
        assertEquals("DwellingsAreCompleteRule", dwellingViolation { it.copy(altars = listOf(PlaceDef(50.0, 20.0))) })
    }

    @Test
    fun `a ruin stays off the border`() {
        fun raisedOn(cells: CellRect) = dwellingViolation { it.copy(ruins = listOf(ruin(cells))) }

        assertEquals("RuinsStayInsideTheBorderRule", raisedOn(CellRect(30, 30, 0, 9)))
        assertEquals("RuinsStayInsideTheBorderRule", raisedOn(CellRect(60, 63, 9, 9)))
        assertEquals("RuinsStayInsideTheBorderRule", raisedOn(CellRect(60, 60, 38, 39)))
        assertEquals("RuinsStayInsideTheBorderRule", raisedOn(CellRect(0, 1, 1, 1)))
        assertEquals(null, raisedOn(CellRect(1, 1, 1, 1)))
        assertEquals(null, raisedOn(CellRect(60, 62, 1, 1)))
        assertEquals(null, raisedOn(CellRect(60, 62, 38, 38)))
    }

    @Test
    fun `a weapon is an ability of the hero after its first two`() {
        fun finding(ability: String) =
            dwellingViolation { it.copy(weapons = listOf(WeaponDef(ability, PlaceDef(50.0, 20.0)))) }

        assertEquals("WeaponsAreAbilitiesOfTheHeroRule", finding("quake")) // already its skill
        assertEquals("WeaponsAreAbilitiesOfTheHeroRule", finding("unknown"))
        assertEquals(null, finding("lunge"))
    }

    @Test
    fun `a ruin may not close the last way, even if another would open one`() {
        fun wall(minZ: Int, maxZ: Int) = CellRect(minX = 30, maxX = 30, minZ = minZ, maxZ = maxZ)
        val base = TestDefinitions.dwelling(listOf(WaveDef(0, listOf(entry("footman", 10.0)))))
        fun raising(vararg ruins: RuinDef): String? {
            val siege = checkNotNull(base.scenario.siege)
            val dwelling = checkNotNull(siege.dwelling).copy(ruins = ruins.toList())
            return violation(
                base.copy(
                    arena = base.arena.copy(terrain = listOf(TerrainZone(Terrain.WALL, wall(1, 30), height = 3))),
                    scenario = base.scenario.copy(siege = siege.copy(dwelling = dwelling)),
                ),
            )
        }
        val gate = ruin(wall(31, 38))
        val breach = ruin(wall(5, 10), Terrain.GROUND)

        assertEquals(null, raising(breach))
        assertEquals("RuinsKeepTheWaysOpenRule", raising(gate, breach))
    }

    @Test
    fun `ruins may narrow the ways to the hearth, not close them`() {
        fun raising(terrain: Terrain, minZ: Int): (DwellingDef) -> DwellingDef = { dwelling ->
            dwelling.copy(ruins = listOf(ruin(CellRect(minX = 30, maxX = 30, minZ = minZ, maxZ = 38), terrain)))
        }

        assertEquals(null, dwellingViolation(raising(Terrain.WALL, minZ = 3)))
        assertEquals("RuinsKeepTheWaysOpenRule", dwellingViolation(raising(Terrain.WALL, minZ = 1)))
        assertEquals("LaddersLeanOnAWallRule", dwellingViolation(raising(Terrain.LADDER, minZ = 3)))
        val overTheWave = ruin(CellRect(9, 10, 19, 20)) // the footman arrives at (10, 20)
        assertEquals("RuinsKeepTheWaysOpenRule", dwellingViolation { it.copy(ruins = listOf(overTheWave)) })
    }
}
