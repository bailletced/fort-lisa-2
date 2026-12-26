package fortlisa.apps.server.siege

import fortlisa.battle.domain.api.HeroView

/** What the hero of a dwelling has in hand (engine.md §12): its sword, until it finds another weapon. */
internal object HeroHands {
    fun hold(heroPlayer: HeroPlayer, hero: HeroView) {
        val held = Held(hasFoundWeapon = hero.weapon != null)
        if (held == heroPlayer.held) return
        heroPlayer.held = held
        val weapon = if (held.hasFoundWeapon) HeroOutfit.LANCE else HeroOutfit.SWORD
        heroPlayer.player.inventory.setItemStack(HeroOutfit.SWORD_SLOT, weapon)
    }

    data class Held(val hasFoundWeapon: Boolean)
}
