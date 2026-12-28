package fortlisa.apps.server.dwelling

import fortlisa.apps.server.ServerTestData.arenaInstance
import fortlisa.apps.server.ServerTestData.output
import fortlisa.apps.server.ServerTestData.view
import fortlisa.battle.domain.api.Afflicted
import fortlisa.battle.domain.api.Affliction
import fortlisa.battle.domain.api.BlazeView
import fortlisa.battle.domain.api.Gift
import fortlisa.battle.domain.api.HeroView
import fortlisa.battle.domain.api.SiegeView
import net.minestom.server.coordinate.Pos
import net.minestom.server.entity.EntityType
import net.minestom.server.instance.Instance
import net.minestom.server.network.packet.server.play.ParticlePacket
import net.minestom.server.particle.Particle
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

/** docs/battle/features/dwelling.md: a marked enemy wears gold, a slowed one frost, as long as it lasts. */
@EnvTest
internal class AfflictionsTest {
    private val enemy = view(id = 1)

    /** The particles sent on each of the ticks 1 to 20, for a unit afflicted on tick 1 for [ticks]. */
    private fun shown(env: Env, affliction: Affliction, ticks: Int, diesAt: Int? = null): Map<Int, String> {
        val instance = arenaInstance(env)
        val connection = env.createConnection()
        connection.connect(instance, Pos(10.5, 70.0, 5.0))
        val afflictions = Afflictions(instance)
        return (1..20).associateWith { tick ->
            val particles = connection.trackIncoming(ParticlePacket::class.java)
            val isDead = diesAt != null && tick >= diesAt
            val event = Afflicted(enemy.id, sourceId = 9, affliction, ticks).takeIf { tick == 1 }
            afflictions.show(output(tick, listOf(if (isDead) enemy.copy(hp = 0.0) else enemy), listOfNotNull(event)))
            particles.collect().joinToString { it.particle().name() }
        }.filterValues { it.isNotEmpty() }
    }

    @Test
    fun `gold for a mark and frost for a slow, until they wear off`(env: Env) {
        // Every 4 ticks, until tick 1 + 10.
        val gold = "minecraft:dust"
        assertEquals(mapOf(4 to gold, 8 to gold), shown(env, Affliction.MARKED, ticks = 10))
        assertEquals(mapOf(4 to "minecraft:snowflake"), shown(env, Affliction.SLOWED, ticks = 7))
    }

    @Test
    fun `nothing over a dead enemy`(env: Env) {
        assertEquals(setOf(4), shown(env, Affliction.MARKED, ticks = 40, diesAt = 7).keys)
    }

    private fun Instance.ice(): List<Pos> =
        entities.filter { it.entityType == EntityType.BLOCK_DISPLAY }.map { it.position }

    @Test
    fun `a frozen enemy is held in ice, which follows it and goes with the frost, with it or with the scene`(env: Env) {
        val instance = arenaInstance(env)
        val afflictions = Afflictions(instance)
        val frozen = Afflicted(enemy.id, sourceId = 9, Affliction.FROZEN, ticks = 5)

        afflictions.show(output(1, listOf(enemy), listOf(frozen)))
        assertEquals(1, instance.ice().size)
        afflictions.show(output(2, listOf(enemy.copy(x = 12.0))))
        assertEquals(listOf(12.0), instance.ice().map { it.x() })
        afflictions.show(output(6, listOf(enemy)))
        assertEquals(emptyList(), instance.ice())

        afflictions.show(output(7, listOf(enemy), listOf(frozen)))
        afflictions.show(output(8, listOf(enemy.copy(hp = 0.0))))
        assertEquals(emptyList(), instance.ice())

        afflictions.show(output(9, listOf(enemy), listOf(frozen)))
        afflictions.remove()
        assertEquals(emptyList(), instance.ice())
    }

    @Test
    fun `lightning joins the enemy struck to the one it leaps to, even dead of it`(env: Env) {
        val instance = arenaInstance(env)
        val connection = env.createConnection()
        connection.connect(instance, Pos(10.5, 70.0, 5.0))
        val particles = connection.trackIncoming(ParticlePacket::class.java)
        val other = view(id = 2, x = 13.5).copy(hp = 0.0)
        val leap = Afflicted(other.id, sourceId = enemy.id, Affliction.SHOCKED, ticks = 0)

        Afflictions(instance).show(output(1, listOf(enemy, other), listOf(leap, leap)))

        val bolt = particles.collect().filter { it.particle() == Particle.ELECTRIC_SPARK }.map { it.x() }
        assertEquals(bolt.distinct(), bolt) // one bolt, however many leap to the same enemy
        assertEquals(enemy.x to other.x, bolt.min() to bolt.max())
    }

    @Test
    fun `a fire has the colour of the last gift of who sent it`(env: Env) {
        val instance = arenaInstance(env)
        val connection = env.createConnection()
        connection.connect(instance, Pos(10.5, 70.0, 5.0))
        val flames = mapOf(
            emptyList<Gift>() to Particle.FLAME,
            listOf(Gift.PATIENCE, Gift.JUSTICE) to Particle.ELECTRIC_SPARK,
            listOf(Gift.JUSTICE, Gift.PATIENCE) to Particle.SOUL_FIRE_FLAME,
        )
        for ((gifts, flame) in flames) {
            val particles = connection.trackIncoming(ParticlePacket::class.java)
            val hero = HeroView(7, unitId = 5, respawnTicks = 0, cooldowns = emptyList(), gifts = gifts)
            val blaze = BlazeView(ownerId = 5, x = 10.5, y = 65.0, z = 10.5, dirX = 1.0, dirZ = 0.0, width = 3.0)

            Fires(instance).show(SiegeView(1, 1, 0, null, null, listOf(hero), null, listOf(blaze)))

            val shown = particles.collect().map { it.particle() }.toSet()
            assertEquals(setOf(flame), shown - setOf(Particle.LAVA, Particle.LARGE_SMOKE))
        }
    }
}
