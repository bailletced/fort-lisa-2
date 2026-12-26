package fortlisa.apps.server.dwelling

import fortlisa.apps.server.ServerTestData.arenaInstance
import fortlisa.apps.server.ServerTestData.output
import fortlisa.apps.server.ServerTestData.view
import fortlisa.battle.domain.api.Afflicted
import fortlisa.battle.domain.api.Affliction
import net.minestom.server.coordinate.Pos
import net.minestom.server.network.packet.server.play.ParticlePacket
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
}
