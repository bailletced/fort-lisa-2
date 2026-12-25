package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.BattleEvent
import fortlisa.battle.domain.api.DamageType
import fortlisa.battle.domain.api.Damaged
import fortlisa.battle.domain.api.KnockedBack
import fortlisa.battle.domain.api.StateChanged
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.combat.kinds.CleaveKnockbackKind
import fortlisa.battle.domain.core.KnockbackMotion
import fortlisa.battle.domain.core.MovementIntent
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.def.CleaveParams
import fortlisa.battle.domain.def.UnitDef
import fortlisa.battle.domain.fixtures.TestDefinitions
import fortlisa.battle.domain.math.EngineMath
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CleaveKnockbackKindTest {
    /** The troll's smash with radius 0.5 and range 1.0: duelists (radius 0.5) are in reach up to a distance of 2.0. */
    private val smasher = smasherWith(arcDegrees = 120.0, maxTargets = 5)
    private val duelist = TestDefinitions.footman.copy(id = "duelist", radius = 0.5)

    // smash against a duelist (footman armor, crush 0.1): 30 × (1 − 0.1) = 27
    private val smash = 30.0 * (1 - 0.1)

    private val flyer = TestDefinitions.footman.copy(id = "flyer", altitude = 4.0)

    @Test
    fun `a cleave hits living enemies within range and arc, nearest first`() {
        val world = world(
            red("smasher", 10.0, 10.0),
            red("duelist", 11.0, 9.5), // ally: never hit
            blue("duelist", 12.0, 10.0), // primary target, exactly at range
            blue("duelist", 10.0, 12.0), // 90° off the strike: outside the 120° arc
            blue("duelist", 11.0, 11.0), // 45°, edge 0.41
            blue("duelist", 12.25, 10.5), // out of range
            blue("duelist", 11.5, 9.0), // dead
            blue("duelist", 11.5, 9.25), // 27°, edge 0.68
        )
        world.units[0].targetId = 3
        world.units[6].hp = 0.0

        CleaveKnockbackKind().impact(world, world.units[0], abilityIndex = 0)

        assertEquals(listOf(5, 8, 3), damagedIds(world))
    }

    @Test
    fun `a cleave spares the enemies above it, on a wall or in the air`() {
        val world = world(
            red("smasher", 10.0, 10.0),
            blue("duelist", 11.5, 10.0),
            blue("duelist", 11.5, 10.5), // on a wall
            blue("flyer", 11.5, 9.5),
        )
        world.units[0].targetId = 2
        world.units[2].elevation = 4.0

        CleaveKnockbackKind().impact(world, world.units[0], abilityIndex = 0)

        assertEquals(listOf(2), damagedIds(world))
    }

    @Test
    fun `the arc is centred on the direction to the target, whatever that direction`() {
        // strike towards (0.9, 1.2) / 1.5, at 53.1°; a 60° arc keeps 23.1° to 83.1°
        val world = world(
            red("smasher", 10.0, 10.0),
            blue("duelist", 10.9, 11.2), // primary target
            blue("duelist", 11.4, 10.65), // at 24.9°: inside
            blue("duelist", 11.5, 10.5), // at 18.4°: outside
            blue("duelist", 10.0, 11.5), // at 90°: outside
            smasher = smasherWith(arcDegrees = 60.0, maxTargets = 5),
        )

        CleaveKnockbackKind().impact(world, world.units[0], abilityIndex = 0)

        assertEquals(listOf(2, 3), damagedIds(world))
        val knockedBack = world.events.filterIsInstance<KnockedBack>().last()
        // normalize((1.4, 0.65))
        assertEquals(0.907, knockedBack.dirX, 1e-3)
        assertEquals(0.421, knockedBack.dirZ, 1e-3)
    }

    @Test
    fun `a cleave keeps the maxTargets nearest, the lowest id first on equal edges`() {
        val world = world(
            red("smasher", 10.0, 10.0),
            blue("duelist", 11.5, 10.0),
            blue("duelist", 11.0, 11.0),
            blue("duelist", 11.0, 9.0),
            blue("duelist", 11.5, 10.5), // comes last, farther than the two kept
            smasher = smasherWith(arcDegrees = 120.0, maxTargets = 2),
        )

        CleaveKnockbackKind().impact(world, world.units[0], abilityIndex = 0)

        assertEquals(listOf(3, 4), damagedIds(world))
    }

    @Test
    fun `survivors are knocked back away from the attacker, the slain are not`() {
        val world = world(red("smasher", 10.0, 10.0), blue("duelist", 11.5, 10.0), blue("duelist", 11.0, 11.0))
        world.units[1].intent.approach(10.0, 10.0, 0.5, 0.45)
        world.units[2].hp = 10.0

        CleaveKnockbackKind().impact(world, world.units[0], abilityIndex = 0)

        assertEquals<List<BattleEvent>>(
            listOf(
                Damaged(1, 3, smash, DamageType.CRUSH, 10.0 - smash),
                Damaged(1, 2, smash, DamageType.CRUSH, 120.0 - smash),
                KnockedBack(2, 1, 1.0, 0.0, 3.0, 8),
                StateChanged(2, UnitStateKind.IDLE, UnitStateKind.KNOCKED_BACK),
            ),
            world.events,
        )
        val survivor = world.units[1]
        assertEquals(
            KnockbackMotion(1.0, 0.0, perTick = 3.0 / 8, height = 1.5, totalTicks = 8, elapsed = 0),
            survivor.knockback,
        )
        assertEquals(MovementIntent.Mode.HOLD, survivor.intent.mode)
        assertEquals("idle", survivor.animation)
        assertNull(world.units[2].knockback)
        assertEquals(UnitStateKind.IDLE, world.units[2].state)
    }

    @Test
    fun `without a living primary target the cleave strikes along the yaw`() {
        val world = world(
            red("smasher", 10.0, 10.0),
            blue("duelist", 11.5, 10.0), // dead primary target, in front of the smasher's original facing
            blue("duelist", 8.5, 10.0), // behind it, in front of the yaw
            blue("duelist", 11.5, 10.25),
        )
        world.units[0].yaw = EngineMath.PI
        world.units[1].hp = 0.0

        CleaveKnockbackKind().impact(world, world.units[0], abilityIndex = 0)

        assertEquals(listOf(3), damagedIds(world))
        assertEquals(KnockedBack(3, 1, -1.0, 0.0, 3.0, 8), world.events[1])
    }

    @Test
    fun `without any target the cleave strikes along the yaw`() {
        val world = world(red("smasher", 10.0, 10.0), blue("duelist", 10.0, 11.5), blue("duelist", 11.5, 10.0))
        world.units[0].apply {
            targetId = null
            yaw = EngineMath.PI / 2
        }

        CleaveKnockbackKind().impact(world, world.units[0], abilityIndex = 0)

        assertEquals(listOf(2), damagedIds(world))
    }

    @Test
    fun `an enemy on the attacker's centre is hit and knocked along the strike direction`() {
        val world = world(red("smasher", 10.0, 10.0), blue("duelist", 11.5, 10.0), blue("duelist", 10.0, 10.0))
        world.units[0].yaw = EngineMath.PI // ignored: the primary target is alive

        CleaveKnockbackKind().impact(world, world.units[0], abilityIndex = 0)

        assertEquals(listOf(3, 2), damagedIds(world))
        assertEquals(KnockedBack(3, 1, 1.0, 0.0, 3.0, 8), world.events[1])
    }

    @Test
    fun `a primary target on the attacker's centre leaves the strike along the yaw`() {
        val world = world(red("smasher", 10.0, 10.0), blue("duelist", 10.0, 10.0), blue("duelist", 8.5, 10.0))
        world.units[0].yaw = EngineMath.PI

        CleaveKnockbackKind().impact(world, world.units[0], abilityIndex = 0)

        assertEquals(listOf(2, 3), damagedIds(world))
        assertEquals(
            KnockedBack(2, 1, EngineMath.cos(EngineMath.PI), EngineMath.sin(EngineMath.PI), 3.0, 8),
            world.events[1],
        )
    }

    @Test
    fun `a full circle arc reaches an enemy right behind`() {
        val world = world(
            red("smasher", 10.0, 10.0),
            blue("duelist", 11.5, 10.0),
            blue("duelist", 8.5, 10.0),
            smasher = smasherWith(arcDegrees = 360.0, maxTargets = 5),
        )

        CleaveKnockbackKind().impact(world, world.units[0], abilityIndex = 0)

        assertEquals(listOf(2, 3), damagedIds(world))
    }

    @Test
    fun `successive impacts of one kind start each from an empty selection`() {
        val world = world(red("smasher", 10.0, 10.0), blue("duelist", 11.5, 10.0))
        val kind = CleaveKnockbackKind()

        kind.impact(world, world.units[0], abilityIndex = 0)
        kind.impact(world, world.units[0], abilityIndex = 0)

        assertEquals(listOf(2, 2), damagedIds(world))
    }

    @Test
    fun `a new knockback restarts the current one`() {
        val world = world(red("smasher", 10.0, 10.0), blue("duelist", 11.5, 10.0))
        world.units[1].apply {
            state = UnitStateKind.KNOCKED_BACK
            knockback = KnockbackMotion(0.0, 1.0, 0.5, 1.0, totalTicks = 6, elapsed = 5)
        }

        CleaveKnockbackKind().impact(world, world.units[0], abilityIndex = 0)

        assertEquals(KnockbackMotion(1.0, 0.0, 3.0 / 8, 1.5, 8, elapsed = 0), world.units[1].knockback)
        assertEquals(StateChanged(2, UnitStateKind.KNOCKED_BACK, UnitStateKind.KNOCKED_BACK), world.events.last())
    }

    @Test
    fun `extra targets count the other enemies the cleave would hit, capped at maxTargets minus one`() {
        val placements = arrayOf(
            red("smasher", 10.0, 10.0),
            red("duelist", 11.0, 9.0), // ally
            blue("duelist", 11.5, 10.0), // the target itself
            blue("duelist", 11.0, 11.0),
            blue("duelist", 10.0, 12.0), // outside the arc
            blue("duelist", 11.0, 9.5),
        )
        val world = world(*placements)
        val narrow = world(*placements, smasher = smasherWith(arcDegrees = 120.0, maxTargets = 2))

        val wide = CleaveKnockbackKind().extraTargets(world, world.units[0], world.units[2], smasher.abilities[0])
        val capped = CleaveKnockbackKind().extraTargets(
            narrow,
            narrow.units[0],
            narrow.units[2],
            narrow.units[0].def.abilities[0],
        )

        assertEquals(2, wide)
        assertEquals(1, capped)
    }

    private fun smasherWith(arcDegrees: Double, maxTargets: Int): UnitDef {
        val smash = TestDefinitions.troll.abilities[0]
        val params = smash.params as CleaveParams
        return TestDefinitions.troll.copy(
            id = "smasher",
            radius = 0.5,
            abilities = listOf(
                smash.copy(range = 1.0, params = params.copy(arcDegrees = arcDegrees, maxTargets = maxTargets)),
            ),
        )
    }

    /** The smasher (id 1) targets id 2 unless the test says otherwise. */
    private fun world(vararg placements: Placement, smasher: UnitDef = this.smasher): World =
        CombatWorlds.world(*placements, unitTypes = TestDefinitions.allUnits + smasher + duelist + flyer).apply {
            units[0].targetId = 2
        }

    private fun damagedIds(world: World): List<Int> = world.events.filterIsInstance<Damaged>().map { it.targetId }
}
