package fortlisa.apps.server.render.wsee

import fortlisa.apps.server.render.CLIENT_DELAY_TICKS
import fortlisa.apps.server.render.ProjectileHeading
import fortlisa.apps.server.render.ProjectileRenderer
import fortlisa.battle.domain.api.ProjectileView
import fortlisa.battle.domain.api.UnitView
import fortlisa.battle.domain.tuning.Tuning
import net.minestom.server.coordinate.Pos
import net.minestom.server.entity.Player
import net.minestom.server.instance.Instance
import net.minestom.server.timer.TaskSchedule

/**
 * Each projectile as one [model] model, whose Blockbench geometry flies towards +Z: WSEE turns each bone to half a
 * turn past the global rotation, which brings +Z, not a unit's −Z, onto the heading's yaw. A new projectile is shown to
 * [viewers], the live set of WseeRenderer.
 */
internal class WseeProjectileRenderer(
    private val instance: Instance,
    private val model: String,
    private val viewers: Set<Player>,
) : ProjectileRenderer {
    private val shownProjectiles = mutableMapOf<Int, BlockbenchModel>()

    /** Projectiles that have hit, or lost their target, and are still flying their last blocks in the client. */
    private val landingProjectiles = mutableSetOf<BlockbenchModel>()

    /** Where each shown projectile will hit: the chest of its target, as last published. */
    private val aims = mutableMapOf<Int, Pos>()

    private val models get() = shownProjectiles.values + landingProjectiles

    fun addViewer(player: Player) = models.forEach { it.addViewer(player) }

    fun removeViewer(player: Player) = models.forEach { it.removeViewer(player) }

    override fun spawn(projectile: ProjectileView, target: UnitView?) {
        check(projectile.id !in shownProjectiles) { "projectile ${projectile.id} is already shown" }
        val blockbenchModel = BlockbenchModel(WseeModelPack.convertedModelId(model))
        blockbenchModel.init(instance, projectile.position())
        blockbenchModel.turnTo(projectile, target)
        viewers.forEach(blockbenchModel::addViewer)
        shownProjectiles[projectile.id] = blockbenchModel
        aimAt(projectile.id, target)
    }

    override fun update(projectile: ProjectileView, target: UnitView?) {
        val blockbenchModel = shownProjectile(projectile.id)
        blockbenchModel.position = projectile.position()
        blockbenchModel.turnTo(projectile, target)
        aimAt(projectile.id, target)
    }

    /**
     * The engine drops a projectile on the tick it arrives, so its last published point is one step short of the
     * target, and a client shows a model CLIENT_DELAY_TICKS late: the model covers this last step before it goes.
     * One whose target died goes the same way, to where the target last stood.
     */
    override fun despawn(projectileId: Int) {
        val blockbenchModel = shownProjectile(projectileId)
        shownProjectiles.remove(projectileId)
        aims.remove(projectileId)?.let { blockbenchModel.position = it }
        landingProjectiles += blockbenchModel
        instance.scheduler().buildTask {
            if (landingProjectiles.remove(blockbenchModel)) blockbenchModel.destroy()
        }.delay(TaskSchedule.tick(CLIENT_DELAY_TICKS)).schedule()
    }

    override fun clear() {
        models.forEach(BlockbenchModel::destroy)
        shownProjectiles.clear()
        landingProjectiles.clear()
        aims.clear()
    }

    private fun shownProjectile(projectileId: Int): BlockbenchModel =
        checkNotNull(shownProjectiles[projectileId]) { "projectile $projectileId is not shown" }

    private fun ProjectileView.position() = Pos(x, y, z)

    private fun aimAt(projectileId: Int, target: UnitView?) {
        if (target != null) aims[projectileId] = Pos(target.x, target.y + Tuning.HIT_HEIGHT, target.z)
    }

    /** Without a heading (no target, or already on its point), the model keeps its rotation. */
    private fun BlockbenchModel.turnTo(projectile: ProjectileView, target: UnitView?) {
        val heading = ProjectileHeading.of(projectile, target) ?: return
        setGlobalRotation(heading.yaw - HALF_TURN, heading.pitch.toDouble())
    }

    private companion object {
        const val HALF_TURN = 180.0
    }
}
