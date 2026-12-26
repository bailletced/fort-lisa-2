package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.Afflicted
import fortlisa.battle.domain.api.Affliction
import fortlisa.battle.domain.api.Gift
import fortlisa.battle.domain.core.Hero
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.def.DwellingDef
import fortlisa.battle.domain.tuning.Tuning

/** Draws, among the gifts that [hero] lacks, one per altar (engine.md §12). */
internal fun World.offerGifts(hero: Hero) {
    val pool = Gift.entries.filter { it !in hero.gifts }.toMutableList()
    hero.offer = List(minOf(DwellingDef.ALTARS, pool.size)) { pool.removeAt(rng.nextInt(pool.size)) }
}

private fun UnitState.hasGift(gift: Gift): Boolean = hero != null && gift in hero.gifts

/** What this unit suffers of any damage. */
internal fun UnitState.sufferingFactor(): Double {
    val ofItsMark = if (markedTicks > 0) Tuning.MARK_DAMAGE else 1.0
    return if (hasGift(Gift.COURAGE)) ofItsMark * Tuning.COURAGE_ARMOR else ofItsMark
}

/** How much further its blows throw. */
internal fun UnitState.pushFactor(): Double = if (hasGift(Gift.COURAGE)) Tuning.COURAGE_PUSH else 1.0

/** What the gifts of the hero [sourceId], if it is one, leave on a survivor. */
internal fun World.afflict(target: UnitState, sourceId: Int) {
    val source = unit(sourceId)
    if (source?.hero == null || !target.alive) return
    if (source.hasGift(Gift.JUSTICE)) {
        target.markedTicks = Tuning.MARK_TICKS
        events += Afflicted(target.id, sourceId, Affliction.MARKED, Tuning.MARK_TICKS)
    }
    if (source.hasGift(Gift.PATIENCE)) {
        target.slowedTicks = Tuning.SLOW_TICKS
        events += Afflicted(target.id, sourceId, Affliction.SLOWED, Tuning.SLOW_TICKS)
    }
}

/** One tick of each affliction less (engine.md §5.4 step 0). */
internal fun UnitState.recoverFromAfflictions() {
    if (markedTicks > 0) markedTicks -= 1
    if (slowedTicks > 0) slowedTicks -= 1
}
