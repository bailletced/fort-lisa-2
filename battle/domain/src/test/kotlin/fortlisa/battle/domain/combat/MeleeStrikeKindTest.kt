package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.BattleEvent
import fortlisa.battle.domain.api.DamageType
import fortlisa.battle.domain.api.Damaged
import fortlisa.battle.domain.combat.kinds.MeleeStrikeKind
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.def.HeightRange
import fortlisa.battle.domain.fixtures.TestDefinitions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MeleeStrikeKindTest {
    /** Radius 0.5 and range 0.5: the strike reaches an edge of range + MELEE_TOLERANCE = 1.0, a distance of 2.0. */
    private val duelist = TestDefinitions.footman.copy(
        id = "duelist",
        radius = 0.5,
        abilities = listOf(TestDefinitions.footman.abilities[0].copy(range = 0.5)),
    )

    @Test
    fun `a strike reaches a target that stepped back up to MELEE_TOLERANCE beyond range`() {
        val world = duel(targetX = 12.0)

        MeleeStrikeKind().impact(world, world.units[0], abilityIndex = 0)

        // footman armor: 16 × (1 − 0.2)
        assertEquals<List<BattleEvent>>(listOf(Damaged(1, 2, 12.8, DamageType.HACK, 120.0 - 12.8)), world.events)
    }

    @Test
    fun `a strike beyond the tolerance misses silently`() {
        val world = duel(targetX = 12.0625)

        MeleeStrikeKind().impact(world, world.units[0], abilityIndex = 0)

        assertTrue(world.events.isEmpty())
        assertEquals(120.0, world.units[1].hp)
    }

    @Test
    fun `a strike at a dead, removed or missing target misses silently`() {
        val dead = duel(targetX = 11.0).apply { units[1].hp = 0.0 }
        val removed = duel(targetX = 11.0).apply { units.removeAt(1) }
        val missing = duel(targetX = 11.0).apply { units[0].targetId = null }

        for (world in listOf(dead, removed, missing)) {
            MeleeStrikeKind().impact(world, world.units[0], abilityIndex = 0)
            assertTrue(world.events.isEmpty())
        }
    }

    @Test
    fun `a strike misses a target that has climbed out of reach`() {
        // HeightRange.ARMS_LENGTH: BODY_HEIGHT, 1.8
        for ((elevation, hits) in listOf(1.8 to 1, 1.9 to 0)) {
            val world = duel(targetX = 11.0).apply { units[1].elevation = elevation }

            MeleeStrikeKind().impact(world, world.units[0], abilityIndex = 0)

            assertEquals(hits, world.events.size, "elevation $elevation")
        }
    }

    @Test
    fun `a strike goes up and down as far as its height range, on the ground, on a wall or in the air`() {
        val claws = duelist.abilities[0].copy(heightRange = HeightRange(up = 1.0, down = 6.0))
        val walker = duelist.copy(abilities = listOf(claws))
        val flyer = walker.copy(id = "flyer", altitude = 6.0)
        for ((striker, struck, hits) in listOf(
            Triple(flyer to 0.0, walker to 0.0, 1), // 6 below
            Triple(flyer to 0.0, walker to 4.0, 1), // on a wall, 2 below
            Triple(walker to 6.5, walker to 0.0, 0), // 6.5 below
            Triple(walker to 0.0, walker to 1.0, 1), // 1 above
            Triple(walker to 0.0, walker to 1.1, 0),
            Triple(walker to 6.0, flyer to 0.0, 1), // from a wall, as high
            Triple(walker to 0.0, flyer to 0.0, 0), // 6 above
            Triple(flyer to 0.0, flyer to 0.0, 1),
        )) {
            val world = CombatWorlds.world(
                red(striker.first.id, 10.0, 10.0),
                blue(struck.first.id, 11.0, 10.0),
                unitTypes = listOf(walker, flyer),
            )
            world.units[0].targetId = 2
            world.units[0].elevation = striker.second
            world.units[1].elevation = struck.second

            MeleeStrikeKind().impact(world, world.units[0], abilityIndex = 0)

            assertEquals(hits, world.events.size, "$striker strikes $struck")
        }
    }

    private fun duel(targetX: Double): World = CombatWorlds.world(
        red("duelist", 10.0, 10.0),
        blue("duelist", targetX, 10.0),
        unitTypes = TestDefinitions.allUnits + duelist,
    ).apply { units[0].targetId = 2 }
}
