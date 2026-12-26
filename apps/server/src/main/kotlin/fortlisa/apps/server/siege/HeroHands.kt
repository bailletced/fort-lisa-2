package fortlisa.apps.server.siege

import fortlisa.battle.domain.api.DwellingView
import fortlisa.battle.domain.api.HeroView
import net.minestom.server.item.ItemStack
import net.minestom.server.item.Material

/** What the hero of a dwelling has in hand (engine.md §12): the weapon it found, and the light when it carries it. */
internal object HeroHands {
    fun hold(heroPlayer: HeroPlayer, hero: HeroView, dwelling: DwellingView) {
        val held = Held(hasFoundWeapon = hero.weapon != null, hasLight = hero.carriesLight(dwelling))
        if (held == heroPlayer.held) return
        heroPlayer.held = held
        val player = heroPlayer.player
        val weapon = if (held.hasFoundWeapon) HeroOutfit.LANCE else HeroOutfit.SWORD
        player.inventory.setItemStack(HeroOutfit.SWORD_SLOT, weapon)
        player.itemInOffHand = if (held.hasLight) ItemStack.of(Material.LANTERN) else ItemStack.AIR
    }

    data class Held(val hasFoundWeapon: Boolean, val hasLight: Boolean)
}

/** Not a fallen one, whose light is on the ground. */
internal fun HeroView.carriesLight(dwelling: DwellingView): Boolean = unitId != null && unitId == dwelling.bearerId
