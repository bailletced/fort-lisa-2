package fortlisa.battle.domain.hash

import fortlisa.battle.domain.api.ArmyOrder
import fortlisa.battle.domain.api.BehaviorKind
import fortlisa.battle.domain.api.Gift
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.core.Blaze
import fortlisa.battle.domain.core.ChargeMotion
import fortlisa.battle.domain.core.DwellingState
import fortlisa.battle.domain.core.Fear
import fortlisa.battle.domain.core.Hero
import fortlisa.battle.domain.core.KnockbackMotion
import fortlisa.battle.domain.core.Projectile
import fortlisa.battle.domain.core.SiegeState
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.def.PlaceDef
import fortlisa.battle.domain.def.RuinDef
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
    fun `a siege adds its waves, its order and its heroes, in the frozen layout`() {
        // The same independent implementation, going on from the hash of the world above.
        assertEquals("d0460f3ffa7f3921", StateHash.toHex(StateHash.of(handBuiltSiege())))
    }

    @Test
    fun `every part of a siege is part of the hash`() {
        val changes: List<SiegeState.() -> Unit> = listOf(
            { wavesSent = 1 },
            { restTicks = null },
            { order = ArmyOrder.RALLY },
            { orderPlace = PlaceDef(30.5, 12.5) },
            { orderPlace = PlaceDef(31.5, 12.25) },
            { heroes += Hero(playerId = 8) },
            { heroes[0].unitId = null },
            { heroes[0].respawnTicks = 3 },
            { heroes[0].x = 41.0 },
            { heroes[0].z = 21.0 },
            { heroes[0].elevation = 0.0 },
            { heroes[0].yaw = 0.75 },
            { heroes[0].strike = null },
        )

        val hashes = changes.map { change ->
            StateHash.of(handBuiltSiege().apply { checkNotNull(siege).change() })
        }

        assertEquals(changes.size + 1, (hashes + StateHash.of(handBuiltSiege())).toSet().size)
    }

    @Test
    fun `an alert, a chain and a fire are part of the hash of any siege`() {
        fun World.burn(x: Double = 50.0, z: Double = 20.0, dirX: Double = 1.0, dirZ: Double = 0.0): Blaze =
            Blaze(units[1], ability = 0, x, z, dirX, dirZ).also { blazes += it }
        val changes: List<World.() -> Unit> = listOf(
            { units[0].isAlerted = true },
            { units[1].isAlerted = true },
            { siege?.heroes?.get(0)?.chained = 0 },
            { siege?.heroes?.get(0)?.chained = 2 },
            {
                siege?.heroes?.get(0)?.apply {
                    chained = 0
                    chainTicks = 1
                }
            },
            { burn() },
            { burn(x = 51.0) },
            { burn(z = 21.0) },
            { burn(dirX = 0.0) },
            { burn(dirZ = 1.0) },
            { burn().run = 0.5 },
            { burn().hitIds += 1 },
        )

        val hashes = changes.map { change -> StateHash.of(handBuiltSiege().apply(change)) }

        assertEquals(changes.size + 1, (hashes + StateHash.of(handBuiltSiege())).toSet().size)
    }

    @Test
    fun `every part of an escort is part of the hash`() {
        val changes: List<World.(DwellingState) -> Unit> = listOf(
            { it.isLightSet = true },
            { it.shards = 1 },
            { it.shardsLeft.clear() },
            { it.raisedRuins += "post" },
            { it.raisedRuins += "fence" },
            { siege?.heroes?.first()?.usesHands = true },
            { siege?.heroes?.first()?.weapon = 2 },
            { siege?.heroes?.first()?.let { hero -> hero.gifts += Gift.JUSTICE } },
            { siege?.heroes?.first()?.let { hero -> hero.gifts += Gift.COURAGE } },
            { siege?.heroes?.first()?.offer = listOf(Gift.JUSTICE) },
            { units[1].markedTicks = 1 },
            { units[1].slowedTicks = 1 },
        )

        val hashes = changes.map { change ->
            StateHash.of(handBuiltEscort().apply { change(checkNotNull(siege?.dwelling)) })
        }

        assertEquals(changes.size + 1, (hashes + StateHash.of(handBuiltEscort())).toSet().size)
    }

    @Test
    fun `the text form is 16 lowercase hex digits, zero-padded and unsigned`() {
        assertEquals("000000000000000f", StateHash.toHex(15))
        assertEquals("ffffffffffffffff", StateHash.toHex(-1))
    }

    private fun handBuiltEscort(): World {
        fun ruin(id: String) = RuinDef(id, at = PlaceDef(50.0, 20.0), terrain = emptyList(), garrison = emptyList())
        val dwelling = TestDefinitions.quietDwelling
            .copy(hiddenShards = listOf(PlaceDef(40.0, 34.0)), ruins = listOf(ruin("fence"), ruin("post")))
        return handBuiltWorld(vz = 0.0, TestDefinitions.dwelling(emptyList(), dwelling)).apply {
            checkNotNull(siege).heroes += Hero(playerId = 7)
        }
    }

    private fun handBuiltSiege(): World = handBuiltWorld(vz = 0.0, TestDefinitions.siege(emptyList())).apply {
        checkNotNull(siege).apply {
            wavesSent = 2
            restTicks = 120
            order = ArmyOrder.STAND
            orderPlace = PlaceDef(30.5, 12.25)
            heroes += Hero(playerId = 7).apply {
                unitId = 2
                x = 40.5
                z = 20.25
                elevation = 1.5
                yaw = -0.75
                strike = 1
            }
        }
    }

    private fun handBuiltWorld(vz: Double, def: MatchDefinition = TestDefinitions.duel()): World {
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
