package fortlisa.battle.domain.core

import fortlisa.battle.domain.api.InvalidMatchDefinition
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.def.ArmyEntry
import fortlisa.battle.domain.def.PlaceDef
import fortlisa.battle.domain.fixtures.TestDefinitions
import fortlisa.battle.domain.math.EngineMath
import fortlisa.battle.domain.nav.NavCell
import fortlisa.battle.domain.nav.NavGrid
import fortlisa.battle.domain.nav.Navigation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WorldFactoryTest {
    @Test
    fun `ids start at 1, red entries first in file order, then blue`() {
        val world = WorldFactory.create(TestDefinitions.mixed(), seed = 1, debug = false)

        assertEquals((1..20).toList(), world.units.map { it.id })
        assertEquals(List(10) { Team.RED } + List(10) { Team.BLUE }, world.units.map { it.team })
        assertEquals(
            List(4) { "footman" } + List(3) { "archer" } + List(2) { "pikeman" } + "troll",
            world.units.take(10).map { it.def.id },
        )
    }

    @Test
    fun `a flying unit counts only if it is deployed`() {
        val duel = TestDefinitions.duel()
        val deployed = duel.scenario.armies.values.flatten().map { it.unit }
        fun withAltitude(flies: (String) -> Boolean) = WorldFactory.create(
            duel.copy(unitTypes = TestDefinitions.allUnits.map { if (flies(it.id)) it.copy(altitude = 4.0) else it }),
            seed = 1,
            debug = false,
        )

        assertEquals(false, withAltitude { it !in deployed }.hasFlyingUnits)
        assertEquals(true, withAltitude { it in deployed }.hasFlyingUnits)
    }

    @Test
    fun `units start idle, facing the enemy, feet on the floor, full health`() {
        val world = WorldFactory.create(TestDefinitions.duel(), seed = 1, debug = false)
        val (red, blue) = world.units

        assertEquals(0.0, red.yaw)
        assertEquals(EngineMath.PI, blue.yaw)
        for (u in world.units) {
            assertEquals(65.0, u.y)
            assertEquals(UnitStateKind.IDLE, u.state)
            assertEquals(0, u.stateTicks)
            assertEquals(120.0, u.hp)
            assertEquals(0, u.cooldowns.single())
            assertEquals(MovementIntent.Mode.HOLD, u.intent.mode)
            assertEquals("idle", u.animation)
            assertEquals(0, u.animationStartTick)
            assertEquals(0.0, u.vx)
            assertEquals(0.0, u.vz)
            assertNull(u.targetId)
            assertNull(u.pendingAbility)
            assertNull(u.knockback)
            assertNull(u.killerId)
        }
        assertEquals(10.5 to 20.5, red.x to red.z)
    }

    @Test
    fun `a new world is in DEPLOY before its first tick`() {
        val world = WorldFactory.create(TestDefinitions.duel(), seed = 1, debug = true)

        assertEquals(-1, world.tick)
        assertEquals(MatchPhase.DEPLOY, world.phase)
        assertNull(world.battleStartTick)
        assertNull(world.result)
        assertTrue(world.projectiles.isEmpty())
        assertTrue(world.events.isEmpty())
        assertNotNull(world.debug)
        assertNull(WorldFactory.create(TestDefinitions.duel(), seed = 1, debug = false).debug)
    }

    @Test
    fun `the spatial query sees the units of the world`() {
        val world = WorldFactory.create(TestDefinitions.duel(), seed = 1, debug = false)

        assertEquals(listOf(1), world.spatial.near(10.5, 20.5, 1.0).map { it.id })
    }

    @Test
    fun `a team without entries deploys nobody`() {
        val definition = TestDefinitions.duel().let {
            it.copy(
                scenario = it.scenario.copy(armies = it.scenario.armies - Team.BLUE),
            )
        }

        assertEquals(listOf(Team.RED), WorldFactory.create(definition, seed = 1, debug = false).units.map { it.team })
    }

    @Test
    fun `validation uses the given grid`() {
        val definition = TestDefinitions.duel()
        val flat = NavGrid.of(definition.arena)
        val walled = NavGrid(flat.sizeX, flat.sizeZ, Array(flat.sizeX * flat.sizeZ) { NavCell(false, 64.0, 10) })

        val error = assertFailsWith<InvalidMatchDefinition> {
            WorldFactory.create(
                definition,
                seed = 1,
                debug = false,
                nav = Navigation { walled },
            )
        }
        assertEquals("UnitsStartOnValidPositionsRule", error.rule)
    }

    @Test
    fun `an advancing unit is given the place its team understands`() {
        fun raiderAt(x: Double) = listOf(ArmyEntry("raider", atX = x, atZ = 20.5, count = 1, rows = 1, spacing = 1.0))
        val definition = TestDefinitions.definition("bases", 100, red = raiderAt(10.5), blue = raiderAt(53.5))
            .copy(unitTypes = listOf(TestDefinitions.raider))

        val world = WorldFactory.create(definition, seed = 1, debug = false)

        // The enemy base: the centre of the blue zone for red, of the red one for blue.
        assertEquals(listOf(PlaceDef(53.5, 20.0), PlaceDef(10.5, 20.0)), world.units.map { it.destination })
    }
}
