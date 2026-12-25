package fortlisa.battle.domain.movement

import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.nav.UnitPaths

/**
 * engine.md §8 step 4: tries p + (dx, dz); if that position is not valid, (x + dx, z), then (x, z + dz), else the
 * unit stays where it is. Shared by integration, knockback and collisions.
 */
fun moveWithFallback(paths: UnitPaths, unit: UnitState, dx: Double, dz: Double) {
    val x = unit.x
    val z = unit.z
    when {
        paths.isValid(x + dx, z + dz, unit.footing) -> {
            unit.x = x + dx
            unit.z = z + dz
        }

        paths.isValid(x + dx, z, unit.footing) -> unit.x = x + dx

        paths.isValid(x, z + dz, unit.footing) -> unit.z = z + dz
    }
}
