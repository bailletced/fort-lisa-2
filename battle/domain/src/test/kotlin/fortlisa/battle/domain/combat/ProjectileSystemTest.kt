package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.BattleEvent
import fortlisa.battle.domain.api.DamageType
import fortlisa.battle.domain.api.Damaged
import fortlisa.battle.domain.api.ProjectileExpired
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.core.Projectile
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.fixtures.TestDefinitions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ProjectileSystemTest {
    private val projectiles = ProjectileSystem()

    @Test
    fun `a projectile covers one ticksRemaining-th of the way to the target's chest each tick`() {
        val world = CombatWorlds.world(red("archer", 10.0, 10.0), blue("footman", 16.0, 12.0))
        world.projectiles += arrow(id = 1, x = 10.0, y = 66.2, ticksRemaining = 4)

        projectiles.run(world)

        val arrow = world.projectiles.single()
        // aim: (16, 65 + HIT_HEIGHT, 12)
        assertEquals(10.0 + (16.0 - 10.0) / 4, arrow.x)
        assertEquals(66.2 + (66.0 - 66.2) / 4, arrow.y)
        assertEquals(10.0 + (12.0 - 10.0) / 4, arrow.z)
        assertEquals(3, arrow.ticksRemaining)
        assertTrue(world.events.isEmpty())
    }

    @Test
    fun `on arrival the projectile deals the owner's damage and disappears`() {
        val world = archerAndFootman()
        world.projectiles += arrow(id = 1, x = 15.0, y = 66.0, ticksRemaining = 1)

        projectiles.run(world)

        // bow_shot against footman: 14 × (1 − 0.2)
        assertEquals<List<BattleEvent>>(
            listOf(Damaged(1, 2, 14.0 * (1 - 0.2), DamageType.PIERCE, 120.0 - 14.0 * (1 - 0.2))),
            world.events,
        )
        assertTrue(world.projectiles.isEmpty())
    }

    @Test
    fun `a projectile whose target died or was removed expires`() {
        val dead = archerAndFootman().apply { units[1].hp = 0.0 }
        val removed = archerAndFootman().apply { units.removeAt(1) }

        for (world in listOf(dead, removed)) {
            world.projectiles += arrow(id = 3, x = 12.0, y = 66.0, ticksRemaining = 2)
            projectiles.run(world)
            assertEquals<List<BattleEvent>>(listOf(ProjectileExpired(3)), world.events)
            assertTrue(world.projectiles.isEmpty())
        }
    }

    @Test
    fun `a projectile outlives its removed shooter and credits it with the kill`() {
        val world = archerAndFootman()
        world.units[1].hp = 1.0
        world.projectiles += arrow(id = 1, x = 15.0, y = 66.0, ticksRemaining = 1)
        world.units.removeAt(0)

        projectiles.run(world)

        assertEquals(1, world.units[0].killerId)
        assertEquals(Damaged(1, 2, 14.0 * (1 - 0.2), DamageType.PIERCE, 1.0 - 14.0 * (1 - 0.2)), world.events.single())
    }

    @Test
    fun `projectiles go by id and the survivors stay sorted`() {
        val world = CombatWorlds.world(
            red("archer", 10.0, 10.0),
            blue("footman", 16.0, 10.0),
            blue("footman", 20.0, 10.0),
        )
        world.units[1].hp = 5.0
        world.projectiles += arrow(id = 1, x = 15.0, y = 66.0, ticksRemaining = 1) // kills unit 2
        world.projectiles += arrow(id = 2, x = 12.0, y = 66.0, ticksRemaining = 3) // then expires
        world.projectiles += arrow(id = 3, x = 12.0, y = 66.0, ticksRemaining = 3, targetId = 3)
        world.projectiles += arrow(id = 4, x = 12.0, y = 66.0, ticksRemaining = 3, targetId = 3)

        projectiles.run(world)

        assertEquals(listOf(3, 4), world.projectiles.map { it.id })
        assertEquals(listOf(Damaged::class, ProjectileExpired::class), world.events.map { it::class })
    }

    private fun archerAndFootman(): World = CombatWorlds.world(red("archer", 10.0, 10.0), blue("footman", 16.0, 10.0))

    /** Shot by the red archer, id 1. */
    private fun arrow(id: Int, x: Double, y: Double, ticksRemaining: Int, targetId: Int = 2) = Projectile(
        id = id, ownerId = 1, ownerTeam = Team.RED, ownerDef = TestDefinitions.archer, targetId = targetId,
        abilityIndex = 0, x = x, y = y, z = 10.0, ticksRemaining = ticksRemaining,
    )
}
