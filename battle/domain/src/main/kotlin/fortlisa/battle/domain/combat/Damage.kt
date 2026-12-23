package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.Damaged
import fortlisa.battle.domain.api.UnitTag
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.def.AbilityDef
import fortlisa.battle.domain.def.UnitDef

/** Damage of engine.md §7, shared by every kind and by projectiles. */
object Damage {
    /** Declaration order of UnitTag: the product is taken in this order (engine.md §7). */
    private val tags: List<UnitTag> = UnitTag.entries

    /** base × (1 − armor[type]) × Π bonus[tag] over the target's tags. */
    fun amount(ability: AbilityDef, target: UnitDef): Double {
        val type = ability.damage.type
        var amount = ability.damage.base * (1.0 - (target.armor[type] ?: 0.0))
        for (i in 0 until tags.size) {
            val tag = tags[i]
            if (tag in target.tags) amount *= ability.bonus[tag] ?: 1.0
        }
        return amount
    }

    /** Applies the damage and emits Damaged; a target already dead receives nothing. */
    fun deal(world: World, sourceId: Int, ability: AbilityDef, target: UnitState) {
        if (!target.alive) return
        val amount = amount(ability, target.def)
        target.hp -= amount
        world.events += Damaged(sourceId, target.id, amount, ability.damage.type, target.hp)
        if (!target.alive) target.killerId = sourceId
    }
}
