package fortlisa.apps.server.siege

import fortlisa.battle.domain.api.HeroView
import net.minestom.server.item.ItemStack
import net.minestom.server.item.Material

/** What the hero of a dwelling has in hand (engine.md §12): the weapon it found, and the light when it carries it. */
internal object HeroHands {
    fun hold(heroPlayer: HeroPlayer, hero: HeroView, bearerId: Int?) {
        val held = Held(hasFoundWeapon = hero.weapon != null, hasLight = hero.unitId != null && hero.unitId == bearerId)
        if (held == heroPlayer.held) return
        heroPlayer.held = held
        val player = heroPlayer.player
        player.inventory.setItemStack(
            HeroOutfit.SWORD_SLOT,
            if (held.hasFoundWeapon) HeroOutfit.LANCE else HeroOutfit.SWORD,
        )
        player.itemInOffHand = if (held.hasLight) ItemStack.of(Material.LANTERN) else ItemStack.AIR
    }

    data class Held(val hasFoundWeapon: Boolean, val hasLight: Boolean)
}
