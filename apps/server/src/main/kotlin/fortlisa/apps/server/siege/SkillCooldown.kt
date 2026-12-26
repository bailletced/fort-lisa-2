package fortlisa.apps.server.siege

import fortlisa.battle.domain.api.HeroStrike
import fortlisa.battle.domain.api.HeroView
import net.minestom.server.network.packet.server.play.SetCooldownPacket

/** The weapon greys out after its skill, and clears as it comes back. */
internal object SkillCooldown {
    /** Minecraft counts down by itself: it is told only what it could not guess. */
    fun show(heroPlayer: HeroPlayer, hero: HeroView) {
        val left = hero.cooldowns.getOrElse(HeroStrike.SKILL) { 0 }
        val guessed = maxOf(heroPlayer.cooldownTicks - 1, 0)
        heroPlayer.cooldownTicks = left
        if (guessed == left) return
        val weapon = heroPlayer.player.inventory.getItemStack(HeroOutfit.SWORD_SLOT).material().name()
        heroPlayer.player.sendPacket(SetCooldownPacket(weapon, left))
    }
}
