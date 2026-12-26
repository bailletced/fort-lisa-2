package fortlisa.apps.server.siege

import fortlisa.battle.domain.api.AttackStarted
import fortlisa.battle.domain.api.BattleEvent
import fortlisa.battle.domain.api.Damaged
import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.def.UnitDef
import net.kyori.adventure.sound.Sound
import net.minestom.server.coordinate.Pos
import net.minestom.server.coordinate.Vec
import net.minestom.server.entity.Player
import net.minestom.server.instance.Instance
import net.minestom.server.network.packet.server.play.HitAnimationPacket
import net.minestom.server.network.packet.server.play.ParticlePacket
import net.minestom.server.network.packet.server.play.SetCooldownPacket
import net.minestom.server.particle.Particle
import net.minestom.server.sound.SoundEvent
import kotlin.math.cos
import kotlin.math.sin

/**
 * How the blows of a hero, given and taken, are seen and heard: its model is hidden (PlayedHeroRenderer), and with it
 * the clips of its attacks.
 */
internal class HeroBlows(private val instance: Instance) {
    private val shockRings = mutableListOf<ShockRing>()

    fun show(output: TickOutput, heroDef: UnitDef, heroPlayers: Collection<HeroPlayer>) {
        shockRings.removeIf { !it.grow(instance) }
        for (heroPlayer in heroPlayers) {
            val unitId = heroPlayer.hero?.unitId ?: continue
            val player = heroPlayer.player
            output.events.filterIsInstance<AttackStarted>()
                .filter { it.unitId == unitId }
                .forEach { event ->
                    startBlow(
                        player,
                        heroDef,
                        heroDef.abilities.indexOfFirst { it.id == event.abilityId },
                    )
                }
            strikeThrough(output, unitId)
            // One sound for a blow, however many it hits.
            if (output.events.anyDamage { it.sourceId == unitId }) play(player, SoundEvent.ENTITY_PLAYER_ATTACK_STRONG)
            if (output.events.anyDamage { it.targetId == unitId }) suffer(player)
        }
    }

    /** Each enemy hit bursts, away from the crumbs of its wounds: the player sees whom they hit. */
    private fun strikeThrough(output: TickOutput, unitId: Int) {
        val hitIds = output.events.filterIsInstance<Damaged>().filter { it.sourceId == unitId }.map { it.targetId }
        for (target in output.units.filter { it.id in hitIds }) {
            val chest = Vec(target.x, target.y + CHEST, target.z)
            instance.sendGroupedPacket(ParticlePacket(Particle.CRIT, chest, HIT_SPREAD, HIT_SPEED, HIT_PARTICLES))
            if (target.hp <= 0.0) {
                instance.sendGroupedPacket(
                    ParticlePacket(Particle.POOF, chest, HIT_SPREAD, 0f, POOFS),
                )
            }
        }
    }

    private fun startBlow(player: Player, heroDef: UnitDef, ability: Int) {
        val position = player.position
        if (ability == HeroAbilities.SHOCKWAVE) {
            shockRings += ShockRing(position)
            // The item in hand greys out, and clears as the skill comes back.
            val held = player.itemInMainHand.material().name()
            player.sendPacket(SetCooldownPacket(held, heroDef.abilities[ability].cooldownTicks))
            val feet = Vec(position.x(), position.y() + SHOCK_HEIGHT, position.z())
            instance.sendGroupedPacket(ParticlePacket(Particle.EXPLOSION, feet, SHOCK_SPREAD, 0f, SHOCK_PARTICLES))
            play(player, SoundEvent.ENTITY_GENERIC_EXPLODE)
        } else {
            val yaw = Math.toRadians(position.yaw().toDouble())
            val ahead = Vec(position.x() - sin(yaw) * REACH, position.y() + CHEST, position.z() + cos(yaw) * REACH)
            if (ability == HeroAbilities.BLOW) {
                instance.sendGroupedPacket(ParticlePacket(Particle.SWEEP_ATTACK, ahead, Vec.ZERO, 0f, 1))
            } else {
                showThrust(player.position)
            }
            play(player, SoundEvent.ENTITY_PLAYER_ATTACK_SWEEP)
        }
    }

    /** A weapon found reaches further, straight ahead. */
    private fun showThrust(from: Pos) {
        val direction = from.withPitch(0f).direction()
        for (step in 1..THRUST_STEPS) {
            val at = from.asVec().add(0.0, CHEST, 0.0).add(direction.mul(step * THRUST_STEP))
            instance.sendGroupedPacket(ParticlePacket(Particle.ENCHANTED_HIT, at, THRUST_SPREAD, 0f, THRUST_PARTICLES))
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
        const val HIT_PARTICLES = 14
        const val HIT_SPEED = 0.5f
        const val POOFS = 12
        const val THRUST_STEPS = 9
        const val THRUST_PARTICLES = 3

        // Blocks.
        const val REACH = 1.6
        const val THRUST_STEP = 0.55
        val THRUST_SPREAD = Vec(0.05, 0.05, 0.05)
        val HIT_SPREAD = Vec(0.3, 0.3, 0.3)
        const val CHEST = 1.1
        const val SHOCK_HEIGHT = 0.4
        val SHOCK_SPREAD = Vec(2.0, 0.1, 2.0)
    }
}
