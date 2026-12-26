package fortlisa.apps.server.siege

import fortlisa.battle.domain.api.HeroStrike
import fortlisa.battle.domain.api.HeroView
import net.minestom.server.network.packet.server.play.SetCooldownPacket

/** The weapon greys out after a shockwave, and clears as it comes back. */
internal object ShockwaveCooldown {
    /** Minecraft counts down by itself: it is told only what it could not guess, or what a new weapon must show. */
    fun show(heroPlayer: HeroPlayer, hero: HeroView) {
        val left = hero.cooldowns.getOrElse(HeroStrike.SHOCKWAVE) { 0 }
        val weapon = heroPlayer.player.inventory.getItemStack(HeroOutfit.SWORD_SLOT).material().name()
        val guessed = heroPlayer.cooldown.let { it.copy(ticks = maxOf(it.ticks - 1, 0)) }
        heroPlayer.cooldown = Cooldown(weapon, left)
        if (guessed == heroPlayer.cooldown || (left == 0 && guessed.ticks == 0)) return
        heroPlayer.player.sendPacket(SetCooldownPacket(weapon, left))
    }

    data class Cooldown(val weapon: String, val ticks: Int)
}
