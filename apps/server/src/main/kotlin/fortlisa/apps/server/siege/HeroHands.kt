package fortlisa.apps.server.siege

import fortlisa.battle.domain.api.AttackStarted
import fortlisa.battle.domain.api.Gift
import fortlisa.battle.domain.api.HeroStrike
import fortlisa.battle.domain.api.HeroView
import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.def.BlazeParams
import fortlisa.battle.domain.def.CleaveParams
import fortlisa.battle.domain.def.UnitDef

/**
 * What the hero of a dwelling has in hand (engine.md §12): its sword, until it finds the lance, in the colours of its
 * last gift; and the gesture of each of its blows, which nobody else would see on a body without a model.
 */
internal object HeroHands {
    fun show(heroPlayer: HeroPlayer, hero: HeroView, output: TickOutput, heroDef: UnitDef) {
        output.events.filterIsInstance<AttackStarted>().firstOrNull { it.unitId == hero.unitId }?.let {
            heroPlayer.blow = HeroBlow(clipOf(heroDef, heroDef.indexOf(it.abilityId)), output.tick)
        }
        val shape = if (hero.weapon == null) WeaponShape.SWORD else WeaponShape.LANCE
        val heldWeapon = HeldWeapon(shape, lookOf(hero.gifts.lastOrNull()))
        // A lance found during a blow of the sword does not finish it.
        val blow = heroPlayer.blow?.takeIf { it.clip in shape.clips }
        val item = if (blow == null) heldWeapon.idle else heldWeapon.at(blow.clip, output.tick - blow.startTick)
        val inventory = heroPlayer.player.inventory
        if (inventory.getItemStack(HeroOutfit.SWORD_SLOT) != item) inventory.setItemStack(HeroOutfit.SWORD_SLOT, item)
    }

    private fun clipOf(heroDef: UnitDef, ability: Int): HeldClip {
        val params = heroDef.abilities[ability].params
        return when {
            params is BlazeParams -> HeldClip.CAST
            heroDef.isFinisher(ability) -> HeldClip.SMASH
            params is CleaveParams && params.isStraight -> HeldClip.THRUST
            ability == HeroStrike.BLOW -> HeldClip.SLASH_RIGHT
            else -> HeldClip.SLASH_LEFT
        }
    }

    private fun lookOf(gift: Gift?): BladeLook = when (gift) {
        null -> BladeLook.BARE
        Gift.COURAGE -> BladeLook.COURAGE
        Gift.JUSTICE -> BladeLook.JUSTICE
        Gift.PATIENCE -> BladeLook.PATIENCE
    }
}

/** The gesture of the last blow, and when it started. */
internal data class HeroBlow(val clip: HeldClip, val startTick: Int)

/** Degrees: a thrust rather than a cut. */
private const val STRAIGHT = 45.0

internal val CleaveParams.isStraight: Boolean get() = arcDegrees <= STRAIGHT
