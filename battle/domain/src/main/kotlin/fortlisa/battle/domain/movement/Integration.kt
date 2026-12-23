package fortlisa.battle.domain.movement

import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.nav.NavGrid

/**
 * engine.md §8 step 4: tries p + (dx, dz); if that position is not valid, (x + dx, z), then (x, z + dz), else the
 * unit stays where it is. Shared by integration, knockback and collisions.
 */
fun moveWithFallback(nav: NavGrid, unit: UnitState, dx: Double, dz: Double) {
    val radius = unit.def.radius
    val x = unit.x
    val z = unit.z
    when {
        nav.isValid(x + dx, z + dz, radius) -> {
            unit.x = x + dx
            unit.z = z + dz
        }

        nav.isValid(x + dx, z, radius) -> unit.x = x + dx

        nav.isValid(x, z + dz, radius) -> unit.z = z + dz
    }
}
