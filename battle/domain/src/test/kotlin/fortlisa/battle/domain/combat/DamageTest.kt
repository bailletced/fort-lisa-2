package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.BattleEvent
import fortlisa.battle.domain.api.DamageType
import fortlisa.battle.domain.api.Damaged
import fortlisa.battle.domain.api.UnitTag
import fortlisa.battle.domain.fixtures.TestDefinitions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DamageTest {
    private val swordSlash = TestDefinitions.footman.abilities[0]
    private val pikeThrust = TestDefinitions.pikeman.abilities[0]
    private val bowShot = TestDefinitions.archer.abilities[0]

    @Test
    fun `armor of the damage type absorbs its fraction`() {
        // 16 × (1 − 0.2) = 12.8
        assertEquals(16.0 * (1 - 0.2), Damage.amount(swordSlash, TestDefinitions.footman))
    }

    @Test
    fun `an armor type the target lacks absorbs nothing`() {
        // the archer has pierce armor only: 16 × (1 − 0) = 16
        assertEquals(16.0, Damage.amount(swordSlash, TestDefinitions.archer))
    }

    @Test
    fun `a bonus multiplies the damage against its tag`() {
        // 14 × (1 − 0.7) × 5 = 21, in the order of engine.md §7
        assertEquals(14.0 * (1 - 0.7) * 5.0, Damage.amount(pikeThrust, TestDefinitions.troll))
    }

    @Test
    fun `bonuses of several tags multiply in the declaration order of UnitTag`() {
        val volley = bowShot.copy(bonus = mapOf(UnitTag.RANGED to 1.5, UnitTag.INFANTRY to 2.0))

        // archer: infantry then ranged; 14 × (1 − 0.1) × 2.0 × 1.5
        assertEquals(14.0 * (1 - 0.1) * 2.0 * 1.5, Damage.amount(volley, TestDefinitions.archer))
    }

    @Test
    fun `a bonus against a tag the target lacks changes nothing`() {
        // the footman is not large: 14 × (1 − 0.2), no ×5
        assertEquals(14.0 * (1 - 0.2), Damage.amount(pikeThrust, TestDefinitions.footman))
    }

    @Test
    fun `dealing damage lowers hp and reports the hp left`() {
        val world = CombatWorlds.world(red("footman", 10.0, 10.0), blue("footman", 20.0, 10.0))
        val target = world.units[1]

        Damage.deal(world, sourceId = 1, ability = swordSlash, target = target)

        assertEquals(120.0 - 12.8, target.hp)
        assertEquals<List<BattleEvent>>(listOf(Damaged(1, 2, 12.8, DamageType.HACK, 120.0 - 12.8)), world.events)
        assertNull(target.killerId)
    }

    @Test
    fun `the blow that takes hp to zero or below names the killer, overkill included`() {
        val world = CombatWorlds.world(red("footman", 10.0, 10.0), blue("footman", 20.0, 10.0))
        val target = world.units[1].apply { hp = 5.0 }

        Damage.deal(world, sourceId = 1, ability = swordSlash, target = target)

        assertEquals(5.0 - 12.8, target.hp)
        assertEquals(1, target.killerId)
        assertEquals<List<BattleEvent>>(listOf(Damaged(1, 2, 12.8, DamageType.HACK, 5.0 - 12.8)), world.events)
    }

    @Test
    fun `a blow that leaves exactly zero hp kills`() {
        val world = CombatWorlds.world(red("footman", 10.0, 10.0), blue("archer", 20.0, 10.0))
        val target = world.units[1].apply { hp = 16.0 }

        Damage.deal(world, sourceId = 1, ability = swordSlash, target = target)

        assertEquals(0.0, target.hp)
        assertEquals(1, target.killerId)
    }

    @Test
    fun `a dead target receives no more damage`() {
        val world = CombatWorlds.world(red("footman", 10.0, 10.0), blue("footman", 20.0, 10.0))
        val target = world.units[1].apply {
            hp = 0.0
            killerId = 7
        }

        Damage.deal(world, sourceId = 1, ability = swordSlash, target = target)

        assertEquals(0.0, target.hp)
        assertEquals(7, target.killerId)
        assertTrue(world.events.isEmpty())
    }
}
