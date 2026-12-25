package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.Died
import fortlisa.battle.domain.api.Removed
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.core.TickSystem
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.UnitTrigger
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.def.Terrain
import fortlisa.battle.domain.nav.NavGrid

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

    /** Where its body lies: at the foot of a ladder, on top of a wall, in the water, whether it flew or not. */
    private fun World.groundY(unit: UnitState): Double {
        val arena = definition.arena
        val cell = NavGrid.cellOf(arena.terrainAt(unit.x.toInt(), unit.z.toInt()), arena, EVERY_TERRAIN)
        return cell.floorY + 1.0
    }

    private fun die(world: World, unit: UnitState) {
        world.fire(unit, UnitTrigger.DIE)
        world.events += Died(unit.id, unit.killerId)
        unit.knockback = null
        unit.charge = null
        unit.fear = null
        unit.elevation = 0.0
        unit.y = world.groundY(unit)
        unit.intent.hold()
    }

    private companion object {
        /** Of a unit that climbs and swims: it sees the arena as it is. */
        val EVERY_TERRAIN = mapOf(Terrain.WATER to 1.0, Terrain.LADDER to 1.0)
    }
}
