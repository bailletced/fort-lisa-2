package fortlisa.battle.domain.hash

import fortlisa.battle.domain.api.BehaviorKind
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.core.ChargeMotion
import fortlisa.battle.domain.core.Fear
import fortlisa.battle.domain.core.KnockbackMotion
import fortlisa.battle.domain.core.Projectile
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.fixtures.TestDefinitions
import fortlisa.battle.domain.math.EngineMath
import fortlisa.battle.domain.nav.Navigation
import fortlisa.battle.domain.random.Rng
import fortlisa.battle.domain.spatial.BruteForceSpatialQuery
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class HashTest {
    @Test
    fun `the FNV-1a 64 constants are those of engine md 3_4`() {
        assertEquals(0xcbf29ce484222325uL.toLong(), StateHash.OFFSET_BASIS)
        assertEquals(0x100000001b3L, StateHash.PRIME)
    }

    @Test
    fun `a hand-built world hashes to the frozen value`() {
        // Frozen with an independent Python implementation of the engine.md §3.4 layout.
        assertEquals("9c2181be392c0fa9", StateHash.toHex(StateHash.of(handBuiltWorld(vz = -0.0))))
    }

    @Test
    fun `minus zero and zero hash equally`() {
        assertEquals(StateHash.of(handBuiltWorld(vz = -0.0)), StateHash.of(handBuiltWorld(vz = 0.0)))
    }

    @Test
    fun `velocity, knockback, charge, fear, behaviors and attacker are part of the hash`() {
        val reference = StateHash.of(handBuiltWorld(vz = 0.0))
        assertNotEquals(reference, StateHash.of(handBuiltWorld(vz = 0.25)))
        assertNotEquals(reference, StateHash.of(handBuiltWorld(vz = 0.0).apply { units[1].knockback = null }))
        val charge = ChargeMotion(1.0, 0.0, perTick = 0.7, totalTicks = 9)
        assertNotEquals(reference, StateHash.of(handBuiltWorld(vz = 0.0).apply { units[1].charge = charge }))
        val fear = Fear(sourceId = 1, x = 0.0, z = 0.0, ticksRemaining = 5)
        assertNotEquals(reference, StateHash.of(handBuiltWorld(vz = 0.0).apply { units[1].fear = fear }))
        val fleeing = handBuiltWorld(vz = 0.0).apply { units[1].behavior = BehaviorKind.FLEE }
        assertNotEquals(reference, StateHash.of(fleeing))
        val advancing = handBuiltWorld(vz = 0.0).apply { units[1].chosenBehavior = BehaviorKind.ADVANCE }
        assertNotEquals(reference, StateHash.of(advancing))
        assertNotEquals(reference, StateHash.of(handBuiltWorld(vz = 0.0).apply { units[1].attackerId = 1 }))
    }

    @Test
    fun `the text form is 16 lowercase hex digits, zero-padded and unsigned`() {
        assertEquals("000000000000000f", StateHash.toHex(15))
        assertEquals("ffffffffffffffff", StateHash.toHex(-1))
    }

    private fun handBuiltWorld(vz: Double): World {
        val def = TestDefinitions.duel()
        val footman = TestDefinitions.footman
        val red = UnitState(1, Team.RED, footman).apply {
            x = 10.5
            z = 20.25
            y = 65.0
            yaw = 0.5
            vx = 0.1
            this.vz = vz
            hp = 99.5
            state = UnitStateKind.WINDUP
            stateTicks = 3
            targetId = 2
            pendingAbility = 0
            cooldowns[0] = 17
        }
        val blue = UnitState(2, Team.BLUE, footman).apply {
            x = 53.5
            z = 20.5
            y = 65.75
            yaw = EngineMath.PI
            hp = 120.0
            state = UnitStateKind.KNOCKED_BACK
            stateTicks = 1
            knockback = KnockbackMotion(
                dirX = 1.0,
                dirZ = 0.0,
                perTick = 0.375,
                height = 1.5,
                totalTicks = 8,
                elapsed = 2,
            )
        }
        val units = mutableListOf(red, blue)
        return World(
            definition = def,
            units = units,
            projectiles = mutableListOf(
                Projectile(1, 1, Team.RED, footman, 2, 0, x = 11.0, y = 66.2, z = 20.5, ticksRemaining = 9),
            ),
            nav = Navigation.of(def.arena),
            spatial = BruteForceSpatialQuery(units),
            rng = Rng(42),
            events = mutableListOf(),
            debug = null,
            tick = 7,
            phase = MatchPhase.BATTLE,
            battleStartTick = 3,
            result = null,
        )
    }
}
