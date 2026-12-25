package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.ArmyOrder
import fortlisa.battle.domain.api.BehaviorKind
import fortlisa.battle.domain.api.JoinSiege
import fortlisa.battle.domain.api.LeaveSiege
import fortlisa.battle.domain.api.Match
import fortlisa.battle.domain.api.MoveHero
import fortlisa.battle.domain.api.OrderArmy
import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.def.ArmyEntry
import fortlisa.battle.domain.def.BehaviorDef
import fortlisa.battle.domain.def.EnemyCondition
import fortlisa.battle.domain.def.PerceptionDef
import fortlisa.battle.domain.def.WaveDef
import fortlisa.battle.domain.fixtures.TestDefinitions
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** engine.md §11: the orders of a hero, and who obeys them. */
class ArmyOrderTest {
    private val guard = TestDefinitions.footman.copy(
        id = "guard",
        perception = PerceptionDef(radius = 8.0, leash = 12.0),
        behaviors = listOf(BehaviorDef.Obey, BehaviorDef.Engage(EnemyCondition.ENEMY_PERCEIVED), BehaviorDef.Hold),
    )

    /** Guards and hermits at x = 58, a hero at (50, 20), and a first wave after [restTicks]. */
    private fun match(restTicks: Int = 5000, attacker: ArmyEntry = entry("footman", 10.0)): Match = siegeMatch(
        TestDefinitions.siege(
            waves = listOf(WaveDef(restTicks, army = listOf(attacker))),
            blue = listOf(entry("guard", 58.0, z = 25.0), entry("hermit", 58.0, z = 10.0)),
            units = listOf(guard, TestDefinitions.hermit),
        ),
        JoinSiege(7),
    )

    private fun TickOutput.guard() = type("guard").single()

    private fun TickOutput.guardTo(x: Double, z: Double) = guard().let { hypot(it.x - x, it.z - z) }

    /** Within ORDER_ARRIVED (5) of the place; a decision every 5 ticks lets it go up to 1 block further. */
    private fun assertHasObeyed(distance: Double) = assertTrue(distance in 4.0..5.0, "$distance")

    @Test
    fun `without an order nobody leaves its post, and only units that obey follow one`() {
        val match = match()
        assertEquals(58.0, match.play(40).last().guard().x)
        assertNull(match.step().siege?.order)

        match.submit(OrderArmy(7, ArmyOrder.STAND))
        val output = match.play(200).last()

        assertEquals(ArmyOrder.STAND, output.siege?.order)
        assertHasObeyed(output.guardTo(50.0, 20.0))
        assertEquals(BehaviorKind.HOLD, output.guard().behavior)
        assertEquals(58.0, output.type("hermit").single().x)
    }

    @Test
    fun `an army that rallies follows its hero, one that stands does not`() {
        fun guardAfter(order: ArmyOrder): TickOutput {
            val match = match()
            match.step()
            match.submit(OrderArmy(7, order))
            match.play(150)
            match.submit(MoveHero(7, 25.0, 20.0, elevation = 0.0, yaw = 0.0))
            return match.play(300).last()
        }

        assertHasObeyed(guardAfter(ArmyOrder.RALLY).guardTo(25.0, 20.0))
        assertHasObeyed(guardAfter(ArmyOrder.STAND).guardTo(50.0, 20.0))
    }

    @Test
    fun `a rally pulls a unit out of its fight, an assault attacks who it meets on the way to the enemy base`() {
        fun behaviors(order: ArmyOrder): List<BehaviorKind> {
            val match = match(restTicks = 0, attacker = entry("troll", 17.0, z = 30.0))
            match.step()
            match.submit(MoveHero(7, 58.0, 5.0, elevation = 0.0, yaw = 0.0)) // out of the way of the troll
            // The troll comes to the banner, and the guard beside it joins the fight.
            while (match.step().guard().behavior != BehaviorKind.ENGAGE) check(match.tick < 1000)
            match.submit(OrderArmy(7, order))
            // Its blow, up to 14 ticks, ends first; then it decides within 5.
            return match.play(20).map { it.guard().behavior }
        }

        assertEquals(BehaviorKind.ADVANCE, behaviors(ArmyOrder.RALLY).last())
        assertEquals(setOf(BehaviorKind.ENGAGE), behaviors(ArmyOrder.ASSAULT).toSet())

        val calm = match()
        calm.step()
        calm.submit(OrderArmy(7, ArmyOrder.ASSAULT))
        // The centre of the red zone: x in [2, 19), z in [2, 38).
        assertHasObeyed(calm.play(400).last().guardTo(10.5, 20.0))
    }

    @Test
    fun `a player without a living hero gives no order`() {
        val match = match()
        match.submit(OrderArmy(8, ArmyOrder.ASSAULT)) // never joined
        assertNull(match.play(2).last().siege?.order)

        match.submit(LeaveSiege(7))
        match.submit(OrderArmy(7, ArmyOrder.ASSAULT))
        assertTrue(match.play(2).all { it.siege?.order == null })
    }
}
