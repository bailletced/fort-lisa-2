package fortlisa.apps.server.siege

import fortlisa.apps.server.ServerTestData.arenaInstance
import fortlisa.apps.server.ServerTestData.output
import fortlisa.apps.server.ServerTestData.view
import fortlisa.battle.domain.api.AttackStarted
import fortlisa.battle.domain.api.BattleEvent
import fortlisa.battle.domain.api.DamageType
import fortlisa.battle.domain.api.Damaged
import fortlisa.battle.domain.api.HeroView
import fortlisa.battle.domain.def.UnitDef
import fortlisa.battle.infra.content.YamlContentCatalog
import net.minestom.server.coordinate.Pos
import net.minestom.server.network.packet.server.play.ParticlePacket
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import org.junit.jupiter.api.Test
import java.nio.file.Path
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** docs/battle/features/siege.md: a blow is seen without the sound. */
@EnvTest
internal class HeroBlowsTest {
    private val wayfarer = heroOf("first-dwelling")

    private fun heroOf(scenarioId: String): UnitDef {
        val definition = YamlContentCatalog(Path.of("data")).resolve(scenarioId).definition
        return definition.unitTypes.first { it.id == definition.scenario.siege?.hero?.unit }
    }

    /** What the hero 5, at (10.5, 10.5) and looking to +Z, sees on each of [ticks] ticks; [event] is on the first. */
    private fun seen(
        env: Env,
        event: BattleEvent,
        ticks: Int = 1,
        heroDef: UnitDef = wayfarer,
    ): List<List<ParticlePacket>> {
        val instance = arenaInstance(env)
        val connection = env.createConnection()
        val player = connection.connect(instance, Pos(10.5, 65.0, 10.5))
        val heroPlayer = HeroPlayer(player, playerId = 1)
        heroPlayer.hero = HeroView(playerId = 1, unitId = 5, respawnTicks = 0, cooldowns = emptyList())
        val heroBlows = HeroBlows(instance)
        val units = listOf(view(id = 1, x = 10.5, z = 12.5), view(id = 2, x = 14.5, z = 12.5))
        return List(ticks) { tick ->
            val particles = connection.trackIncoming(ParticlePacket::class.java)
            heroBlows.show(output(tick, units, listOf(event).filter { tick == 0 }), heroDef, listOf(heroPlayer))
            particles.collect()
        }
    }

    @Test
    fun `an enemy hit bursts, and only that one`(env: Env) {
        val bursts = seen(env, Damaged(sourceId = 5, targetId = 1, 10.0, DamageType.HACK, hpAfter = 90.0)).single()

        assertEquals(listOf("minecraft:crit"), bursts.map { it.particle().name() })
        assertEquals(10.5 to 12.5, bursts.single().run { x() to z() })
    }

    @Test
    fun `the thrust of a lance draws a line ahead, as long as its reach`(env: Env) {
        val line = seen(env, AttackStarted(unitId = 5, targetId = null, abilityId = "lance_thrust")).single()

        assertTrue(line.all { it.particle().name() == "minecraft:enchanted_hit" && it.x() in 10.49..10.51 })
        val reach = wayfarer.abilities.first { it.id == "lance_thrust" }.range
        assertEquals(reach, line.maxOf { it.z() } - 10.5, absoluteTolerance = 0.5)
    }

    @Test
    fun `the ring of a shockwave runs to its reach`(env: Env) {
        val shockwave = AttackStarted(unitId = 5, targetId = null, abilityId = "shockwave")
        val ticks = seen(env, shockwave, ticks = 6, heroDef = heroOf("last-keep"))

        val radii = ticks.map { tick ->
            tick.filter { it.particle().name() == "minecraft:small_gust" }
                .maxOfOrNull { (hypot(it.x() - 10.5, it.z() - 10.5) * 100).roundToInt() / 100.0 }
        }
        // It starts on the next tick: 1 block, then 4 steps to the 5 blocks of the skill.
        assertEquals(listOf(null, 2.0, 3.0, 4.0, 5.0, null), radii)
    }
}
