package fortlisa.apps.server.siege

import fortlisa.battle.domain.api.AttackStarted
import fortlisa.battle.domain.api.Gift
import fortlisa.battle.domain.api.HeroView
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.def.AbilityDef
import fortlisa.battle.domain.def.CleaveParams
import fortlisa.battle.domain.def.UnitDef

/**
 * What the hero of a dwelling has in hand (engine.md §12): its sword, until it finds the lance, in the colours of its
 * last gift; and the gesture of each of its blows, as the body of a player has no clip to show it.
 */
internal object HeroHands {
    fun show(heroPlayer: HeroPlayer, hero: HeroView, output: TickOutput, heroDef: UnitDef) {
        output.events.filterIsInstance<AttackStarted>().firstOrNull { it.unitId == hero.unitId }?.let {
            heroPlayer.blow = HeroBlow(clipOf(heroDef.abilities[heroDef.indexOf(it.abilityId)]), output.tick)
        }
        val shape = if (hero.weapon == null) WeaponShape.SWORD else WeaponShape.LANCE
        val heldWeapon = HeldWeapon(shape, lookOf(hero.gifts.lastOrNull()))
        // A lance found during a blow of the sword does not finish it; and no tick would finish the last of a battle.
        val blow = heroPlayer.blow?.takeIf { it.clip in shape.clips && output.phase != MatchPhase.ENDED }
        val item = if (blow == null) heldWeapon.idle else heldWeapon.at(blow.clip, output.tick - blow.startTick)
        val inventory = heroPlayer.player.inventory
        if (inventory.getItemStack(HeroOutfit.SWORD_SLOT) != item) inventory.setItemStack(HeroOutfit.SWORD_SLOT, item)
    }

    /** The gesture named like the clip that the model of the hero has for [ability]. */
    fun clipOf(ability: AbilityDef): HeldClip = checkNotNull(CLIPS[ability.animation]) {
        "no gesture of the hand for the clip '${ability.animation}' (known: ${CLIPS.keys})"
    }

    private fun lookOf(gift: Gift?): BladeLook = when (gift) {
        null -> BladeLook.BARE
        Gift.COURAGE -> BladeLook.COURAGE
        Gift.JUSTICE -> BladeLook.JUSTICE
        Gift.PATIENCE -> BladeLook.PATIENCE
    }

    private val CLIPS = mapOf(
        "slash_right" to HeldClip.SLASH_RIGHT,
        "slash_left" to HeldClip.SLASH_LEFT,
        "smash" to HeldClip.SMASH,
        "lance_thrust" to HeldClip.THRUST,
        "lance_smash" to HeldClip.SMASH,
        "fire_wave" to HeldClip.CAST,
    )
}

/** The gesture of the last blow, and when it started. */
internal data class HeroBlow(val clip: HeldClip, val startTick: Int)

/** Degrees: a thrust rather than a cut. */
private const val STRAIGHT = 45.0

internal val CleaveParams.isStraight: Boolean get() = arcDegrees <= STRAIGHT
