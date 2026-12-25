package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.Died
import fortlisa.battle.domain.api.Removed
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.core.TickSystem
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.UnitTrigger
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.core.lyingY

/** Phase 7: deaths, then removal after deathTicks (engine.md §5.5), in a single pass by id. */
class DeathSystem : TickSystem {
    override fun run(world: World) {
        val units = world.units
        var kept = 0 // compaction in place keeps the list sorted by id without allocating
        for (i in 0 until units.size) {
            val unit = units[i]
            if (unit.state == UnitStateKind.DEAD && unit.stateTicks == unit.def.deathTicks) {
                world.events += Removed(unit.id)
                continue
            }
            if (unit.state != UnitStateKind.DEAD && !unit.alive) die(world, unit)
            units[kept++] = unit
        }
        while (units.size > kept) units.removeAt(units.size - 1)
    }

    private fun die(world: World, unit: UnitState) {
        world.fire(unit, UnitTrigger.DIE)
        world.events += Died(unit.id, unit.killerId)
        unit.knockback = null
        unit.charge = null
        unit.fear = null
        unit.elevation = 0.0
        unit.y = world.definition.arena.lyingY(unit.x, unit.z)
        unit.intent.hold()
    }
}
