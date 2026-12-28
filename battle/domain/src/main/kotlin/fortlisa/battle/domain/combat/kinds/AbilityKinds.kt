package fortlisa.battle.domain.combat.kinds

import fortlisa.battle.domain.def.AbilityDef

/** Resolves a kind by its name. One instance per owner, since kinds may keep buffers. */
class AbilityKinds {
    private val meleeStrike = MeleeStrikeKind()
    private val rangedShot = RangedShotKind()
    private val cleaveKnockback = CleaveKnockbackKind()
    private val terrorWave = TerrorWaveKind()
    private val blaze = BlazeKind()

    /** Read by AbilitySystem too: a charge goes on striking after its impact. */
    val charge = ChargeKind()

    /** The kind named [kind], or null when no kind has this name. */
    fun find(kind: String): AbilityKind? = when (kind) {
        meleeStrike.id -> meleeStrike
        rangedShot.id -> rangedShot
        cleaveKnockback.id -> cleaveKnockback
        charge.id -> charge
        terrorWave.id -> terrorWave
        blaze.id -> blaze
        else -> null
    }

    /** The kind of [ability]; AbilitiesMatchAKnownKindRule guarantees it exists once a Match is built. */
    fun of(ability: AbilityDef): AbilityKind =
        checkNotNull(find(ability.kind)) { "unknown kind '${ability.kind}' of ability '${ability.id}'" }
}
