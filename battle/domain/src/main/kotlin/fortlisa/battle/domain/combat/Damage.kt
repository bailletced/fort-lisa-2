package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.DamageType
import fortlisa.battle.domain.api.Damaged
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.def.AbilityDef
import fortlisa.battle.domain.def.DamageDef
import fortlisa.battle.domain.def.UnitDef

/** Damage of engine.md §7, shared by every kind and by projectiles. */
object Damage {
    /** base × (1 − armor of the damage type) × Π bonus of each target tag. */
    fun amount(ability: AbilityDef, target: UnitDef): Double {
        val damage = damageOf(ability)
        val type = damage.type
        var amount = damage.base * (1.0 - (target.armor[type] ?: 0.0))
        for (i in 0 until tagOrder.size) {
            val tag = tagOrder[i]
            if (tag in target.tags) amount *= ability.bonus[tag] ?: 1.0
        }
        return amount
    }

    /** AbilitiesMatchAKnownKindRule guarantees it for every kind that deals damage. */
    private fun damageOf(ability: AbilityDef): DamageDef =
        checkNotNull(ability.damage) { "ability '${ability.id}' deals no damage" }

    /** Applies the damage and emits Damaged; a target already dead receives nothing. */
    fun deal(world: World, sourceId: Int, ability: AbilityDef, target: UnitState) {
        if (!target.alive) return
        val factor = world.strikingFactor(sourceId) * world.sufferingFactor(target)
        hurt(world, sourceId, target, amount(ability, target.def) * factor, damageOf(ability).type)
        world.leapLightning(sourceId, target, ability)
        world.afflict(target, sourceId)
    }

    /** Takes [amount] off [target], whose side learns of it. */
    internal fun hurt(world: World, sourceId: Int, target: UnitState, amount: Double, type: DamageType) {
        target.hp -= amount
        world.events += Damaged(sourceId, target.id, amount, type, target.hp)
        if (!target.alive) target.killerId = sourceId
        // The first attacker is kept; otherwise a unit struck by many would keep changing target.
        if (!world.hasValidAttacker(target)) target.attackerId = sourceId
        world.raiseAlarm(target)
    }
}
