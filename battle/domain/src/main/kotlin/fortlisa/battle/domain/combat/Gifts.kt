package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.Afflicted
import fortlisa.battle.domain.api.Affliction
import fortlisa.battle.domain.api.Gift
import fortlisa.battle.domain.core.Hero
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.def.AbilityDef
import fortlisa.battle.domain.def.DwellingDef
import fortlisa.battle.domain.def.SiegeDef
import fortlisa.battle.domain.tuning.Tuning

/** Draws, among the gifts that [hero] lacks, one per altar; none once there is no choice left (engine.md §12). */
internal fun World.offerGifts(hero: Hero) {
    val pool = Gift.entries.filter { it !in hero.gifts }.toMutableList()
    if (pool.size < DwellingDef.ALTARS) return
    hero.offer = List(DwellingDef.ALTARS) { pool.removeAt(rng.nextInt(pool.size)) }
}

/** A hero has its own gifts; a soldier, those of every hero. The light has none. */
internal fun World.hasGift(unit: UnitState, gift: Gift): Boolean {
    val siege = siege
    if (siege?.dwelling == null || unit.team != SiegeDef.DEFENDERS || unit.isBanner) return false
    return unit.hero?.let { gift in it.gifts } ?: siege.heroes.any { gift in it.gifts }
}

/** What [unit] suffers of any damage. */
internal fun World.sufferingFactor(unit: UnitState): Double {
    val ofItsMark = if (unit.markedTicks > 0) Tuning.MARK_DAMAGE else 1.0
    return if (hasGift(unit, Gift.COURAGE)) ofItsMark * Tuning.COURAGE_ARMOR else ofItsMark
}

/** How much harder the unit [sourceId] strikes. */
internal fun World.strikingFactor(sourceId: Int): Double =
    if (unit(sourceId)?.let { hasGift(it, Gift.COURAGE) } == true) Tuning.COURAGE_DAMAGE else 1.0

/** How much further [unit] throws. */
internal fun World.pushFactor(unit: UnitState): Double = if (hasGift(unit, Gift.COURAGE)) Tuning.COURAGE_PUSH else 1.0

/** JUSTICE: a share of the blow, as [strikingFactor] makes it, leaps from [struck] to every enemy around it. */
internal fun World.leapLightning(sourceId: Int, struck: UnitState, ability: AbilityDef) {
    val source = unit(sourceId)
    val type = ability.damage?.type
    if (source == null || type == null || !hasGift(source, Gift.JUSTICE)) return
    val share = Tuning.LIGHTNING_DAMAGE * strikingFactor(sourceId)
    for (i in 0 until units.size) {
        val other = units[i]
        val isNear = other !== struck && other.alive && edge(struck, other) <= Tuning.LIGHTNING_REACH
        if (!isNear || other.team == source.team) continue
        val amount = Damage.amount(ability, other.def) * share * sufferingFactor(other)
        events += Afflicted(other.id, struck.id, Affliction.SHOCKED, ticks = 0)
        Damage.hurt(this, sourceId, other, amount, type)
    }
}

/** What the gifts of the unit [sourceId] leave on a survivor. */
internal fun World.afflict(target: UnitState, sourceId: Int) {
    val source = unit(sourceId)
    if (source == null || !target.alive) return
    if (hasGift(source, Gift.JUSTICE)) {
        target.markedTicks = Tuning.MARK_TICKS
        events += Afflicted(target.id, sourceId, Affliction.MARKED, Tuning.MARK_TICKS)
    }
    if (hasGift(source, Gift.PATIENCE)) {
        target.slowedTicks = Tuning.SLOW_TICKS
        events += Afflicted(target.id, sourceId, Affliction.SLOWED, Tuning.SLOW_TICKS)
    }
}

/** One tick of each affliction less (engine.md §5.4 step 0). */
internal fun UnitState.recoverFromAfflictions() {
    if (markedTicks > 0) markedTicks -= 1
    if (slowedTicks > 0) slowedTicks -= 1
}
