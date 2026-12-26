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
import net.minestom.server.network.packet.server.play.SetCooldownPacket
import net.minestom.server.particle.Particle
import net.minestom.server.sound.SoundEvent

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
                .forEach { startBlow(player, heroDef, heroDef.indexOf(it.abilityId)) }
            strikeThrough(output, unitId)
            // One sound for a blow, however many it hits.
            if (output.events.anyDamage { it.sourceId == unitId }) play(player, SoundEvent.ENTITY_PLAYER_ATTACK_STRONG)
            if (output.events.anyDamage { it.targetId == unitId }) suffer(player)
        }
    }

    /** Each enemy hit bursts at once, before the crumbs of its wounds: the player sees whom they hit. */
    private fun strikeThrough(output: TickOutput, unitId: Int) {
        val hitIds = output.events.filterIsInstance<Damaged>().filter { it.sourceId == unitId }.map { it.targetId }
        if (hitIds.isEmpty()) return
        for (target in output.units.filter { it.id in hitIds }) {
            val chest = Vec(target.x, target.y + CHEST, target.z)
            burst(ParticlePacket(Particle.CRIT, chest, HIT_SPREAD, HIT_SPEED, HIT_PARTICLES))
            if (target.hp <= 0.0) burst(ParticlePacket(Particle.POOF, chest, HIT_SPREAD, 0f, POOFS))
        }
    }

    private fun burst(packet: ParticlePacket) = instance.sendGroupedPacket(packet)

    private fun startBlow(player: Player, heroDef: UnitDef, ability: Int) = when (ability) {
        HeroAbilities.SHOCKWAVE -> showShockwave(player, heroDef.abilities[ability].cooldownTicks)
        HeroAbilities.BLOW -> showSweep(player)
        else -> showThrust(player)
    }

    private fun showShockwave(player: Player, cooldownTicks: Int) {
        val position = player.position
        shockRings += ShockRing(position)
        burst(
            ParticlePacket(Particle.EXPLOSION, position.add(0.0, SHOCK_HEIGHT, 0.0), SHOCK_SPREAD, 0f, SHOCK_PARTICLES),
        )
        // The item in hand greys out, and clears as the skill comes back.
        player.sendPacket(SetCooldownPacket(player.itemInMainHand.material().name(), cooldownTicks))
        play(player, SoundEvent.ENTITY_GENERIC_EXPLODE)
    }

    private fun showSweep(player: Player) {
        val ahead = player.position.add(0.0, CHEST, 0.0).add(ahead(player).mul(REACH))
        burst(ParticlePacket(Particle.SWEEP_ATTACK, ahead, Vec.ZERO, 0f, 1))
        play(player, SoundEvent.ENTITY_PLAYER_ATTACK_SWEEP)
    }

    /** A weapon found reaches further, straight ahead. */
    private fun showThrust(player: Player) {
        val chest = player.position.add(0.0, CHEST, 0.0)
        for (step in 1..THRUST_STEPS) {
            val at = chest.add(ahead(player).mul(step * THRUST_STEP))
            burst(ParticlePacket(Particle.ENCHANTED_HIT, at, THRUST_SPREAD, 0f, THRUST_PARTICLES))
        }
        play(player, SoundEvent.ENTITY_PLAYER_ATTACK_SWEEP)
    }

    private fun ahead(player: Player): Vec = player.position.withPitch(0f).direction()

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
