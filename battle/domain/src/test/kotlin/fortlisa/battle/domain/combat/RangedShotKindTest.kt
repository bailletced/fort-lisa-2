package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.BattleEvent
import fortlisa.battle.domain.api.ProjectileLaunched
import fortlisa.battle.domain.combat.kinds.RangedShotKind
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.def.HeightRange
import fortlisa.battle.domain.def.RangedParams
import fortlisa.battle.domain.def.UnitDef
import fortlisa.battle.domain.fixtures.TestDefinitions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

class RangedShotKindTest {
    /** Radius 0.5 and 20 blocks/s: the flight lasts ceil(edge) ticks. */
    private val bowman = TestDefinitions.archer.copy(
        id = "bowman",
        radius = 0.5,
        abilities = listOf(TestDefinitions.archer.abilities[0].copy(params = RangedParams(projectileSpeed = 20.0))),
    )

    @Test
    fun `a shot launches a projectile from shoulder height, flying ceil of edge over speed ticks`() {
        // footman radius 0.4: edge = 6.4 − 0.5 − 0.4 = 5.5, 5.5 / 20 × 20 → 6 ticks
        val world = shot(targetX = 16.4)

        RangedShotKind().impact(world, world.units[0], abilityIndex = 0)

        val projectile = world.projectiles.single()
        assertEquals(
            listOf(1, 1, 2, 0),
            listOf(projectile.id, projectile.ownerId, projectile.targetId, projectile.abilityIndex),
        )
        assertEquals(listOf(10.0, 65.0 + 1.2, 10.0), listOf(projectile.x, projectile.y, projectile.z))
        assertEquals(6, projectile.ticksRemaining)
        assertSame(bowman, projectile.ownerDef)
        assertEquals<List<BattleEvent>>(listOf(ProjectileLaunched(1, 1, 2)), world.events)
    }

    @Test
    fun `an edge of a whole number of flight ticks is not rounded up`() {
        val world = shot(targetX = 16.9) // edge 6.0

        RangedShotKind().impact(world, world.units[0], abilityIndex = 0)

        assertEquals(6, world.projectiles.single().ticksRemaining)
    }

    @Test
    fun `a shot at a target in contact flies at least one tick`() {
        val world = shot(targetX = 10.5) // edge −0.4

        RangedShotKind().impact(world, world.units[0], abilityIndex = 0)

        assertEquals(1, world.projectiles.single().ticksRemaining)
    }

    @Test
    fun `a shot already started leaves, even if its target is now out of its height range`() {
        val low = bowman.copy(abilities = bowman.abilities.map { it.copy(heightRange = HeightRange(1.0, 1.0)) })
        val world = shot(targetX = 16.4, shooter = low).apply { units[1].elevation = 4.0 }

        RangedShotKind().impact(world, world.units[0], abilityIndex = 0)

        assertEquals(1, world.projectiles.size)
    }

    @Test
    fun `successive shots get successive projectile ids`() {
        val world = shot(targetX = 16.4)

        repeat(2) { RangedShotKind().impact(world, world.units[0], abilityIndex = 0) }

        assertEquals(listOf(1, 2), world.projectiles.map { it.id })
    }

    @Test
    fun `no projectile is launched at a dead, removed or missing target`() {
        val dead = shot(targetX = 16.4).apply { units[1].hp = 0.0 }
        val removed = shot(targetX = 16.4).apply { units.removeAt(1) }
        val missing = shot(targetX = 16.4).apply { units[0].targetId = null }

        for (world in listOf(dead, removed, missing)) {
            RangedShotKind().impact(world, world.units[0], abilityIndex = 0)
            assertTrue(world.projectiles.isEmpty())
            assertTrue(world.events.isEmpty())
        }
    }

    private fun shot(targetX: Double, shooter: UnitDef = bowman): World = CombatWorlds.world(
        red("bowman", 10.0, 10.0),
        blue("footman", targetX, 10.0),
        unitTypes = TestDefinitions.allUnits + shooter,
    ).apply { units[0].targetId = 2 }
}
