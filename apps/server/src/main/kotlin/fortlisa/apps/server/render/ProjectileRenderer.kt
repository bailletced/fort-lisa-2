package fortlisa.apps.server.render

import fortlisa.battle.domain.api.ProjectileView
import fortlisa.battle.domain.api.UnitView

/**
 * Write-only display of projectiles (contracts.md C4). Only RenderDriver calls it. [UnitView] `target` is the unit the
 * projectile flies at, as published in the same TickOutput, so the renderer can turn the projectile towards it; null
 * if that unit is absent from the output.
 */
interface ProjectileRenderer {
    fun spawn(projectile: ProjectileView, target: UnitView?)

    fun update(projectile: ProjectileView, target: UnitView?)

    /** The projectile may stay displayed up to 3 more ticks; [clear] removes it too (contracts.md C4). */
    fun despawn(projectileId: Int)

    fun clear()
}
