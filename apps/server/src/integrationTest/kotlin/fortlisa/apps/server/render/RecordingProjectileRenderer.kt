package fortlisa.apps.server.render

import fortlisa.battle.domain.api.ProjectileView
import fortlisa.battle.domain.api.UnitView

/** Fake projectile renderer: records each call as a line in [calls], which a RecordingRenderer may share. */
internal class RecordingProjectileRenderer(val calls: MutableList<String> = mutableListOf()) : ProjectileRenderer {
    override fun spawn(projectile: ProjectileView, target: UnitView?) {
        calls += "spawn projectile ${projectile.id} at ${target?.id}"
    }

    override fun update(projectile: ProjectileView, target: UnitView?) {
        calls += "update projectile ${projectile.id} at ${target?.id}"
    }

    override fun despawn(projectileId: Int) {
        calls += "despawn projectile $projectileId"
    }

    override fun clear() {
        calls += "clear projectiles"
    }
}
