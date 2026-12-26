package fortlisa.apps.server.siege

import fortlisa.battle.domain.api.AttackStarted
import fortlisa.battle.domain.api.BattleEvent
import fortlisa.battle.domain.api.Damaged
import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.def.UnitDef
import net.kyori.adventure.sound.Sound
import net.minestom.server.coordinate.Vec
import net.minestom.server.entity.Player
import net.minestom.server.instance.Instance
import net.minestom.server.network.packet.server.play.HitAnimationPacket
import net.minestom.server.network.packet.server.play.ParticlePacket
import net.minestom.server.particle.Particle
import net.minestom.server.sound.SoundEvent
import kotlin.math.cos
import kotlin.math.sin

/**
 * How the blows of a hero, given and taken, are seen and heard: its model is hidden (PlayedHeroRenderer), and with it
 * the clips of its attacks.
 */
internal class HeroBlows(private val instance: Instance) {
    fun show(output: TickOutput, heroDef: UnitDef, heroPlayers: Collection<HeroPlayer>) {
        for (heroPlayer in heroPlayers) {
            val unitId = heroPlayer.hero?.unitId ?: continue
            val player = heroPlayer.player
            val shockwave = heroDef.abilities[HeroAbilities.SHOCKWAVE].id
            output.events.filterIsInstance<AttackStarted>()
                .filter { it.unitId == unitId }
                .forEach { startBlow(player, isShockwave = it.abilityId == shockwave) }
            // One sound for a blow, however many it hits.
            if (output.events.anyDamage { it.sourceId == unitId }) play(player, SoundEvent.ENTITY_PLAYER_ATTACK_STRONG)
            if (output.events.anyDamage { it.targetId == unitId }) suffer(player)
        }
    }

    private fun startBlow(player: Player, isShockwave: Boolean) {
        val position = player.position
        if (isShockwave) {
            val feet = Vec(position.x(), position.y() + SHOCK_HEIGHT, position.z())
            instance.sendGroupedPacket(ParticlePacket(Particle.EXPLOSION, feet, SHOCK_SPREAD, 0f, SHOCK_PARTICLES))
            play(player, SoundEvent.ENTITY_GENERIC_EXPLODE)
        } else {
            val yaw = Math.toRadians(position.yaw().toDouble())
            val ahead = Vec(position.x() - sin(yaw) * REACH, position.y() + CHEST, position.z() + cos(yaw) * REACH)
            instance.sendGroupedPacket(ParticlePacket(Particle.SWEEP_ATTACK, ahead, Vec.ZERO, 0f, 1))
            play(player, SoundEvent.ENTITY_PLAYER_ATTACK_SWEEP)
        }
    }

    private fun suffer(player: Player) {
        player.sendPacket(HitAnimationPacket(player.entityId, 0f))
        play(player, SoundEvent.ENTITY_PLAYER_HURT)
    }

    private fun play(player: Player, event: SoundEvent) =
        player.playSound(Sound.sound(event, Sound.Source.PLAYER, VOLUME, 1f))

    private inline fun List<BattleEvent>.anyDamage(matches: (Damaged) -> Boolean): Boolean =
        any { it is Damaged && matches(it) }

    private companion object {
        const val VOLUME = 0.7f
        const val SHOCK_PARTICLES = 14

        // Blocks.
        const val REACH = 1.6
        const val CHEST = 1.1
        const val SHOCK_HEIGHT = 0.4
        val SHOCK_SPREAD = Vec(2.0, 0.1, 2.0)
    }
}
