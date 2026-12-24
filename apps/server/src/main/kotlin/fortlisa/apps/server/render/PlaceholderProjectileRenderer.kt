package fortlisa.apps.server.render

import fortlisa.battle.domain.api.ProjectileView
import fortlisa.battle.domain.api.UnitView
import net.minestom.server.coordinate.Pos
import net.minestom.server.entity.Entity
import net.minestom.server.entity.EntityType
import net.minestom.server.entity.metadata.display.ItemDisplayMeta
import net.minestom.server.instance.Instance
import net.minestom.server.item.ItemStack
import net.minestom.server.item.Material

/**
 * Projectiles without a model (architecture.md §Serveur): one arrow `item_display` per projectile, at the point the
 * engine published, turned towards its target ([ProjectileHeading]) and moved with a 1-tick teleport interpolation.
 * Write-only: no gravity, no physics, so what is shown is exactly what the engine published.
 */
class PlaceholderProjectileRenderer(private val instance: Instance) : ProjectileRenderer {
    private val displays = mutableMapOf<Int, Entity>()

    override fun spawn(projectile: ProjectileView, target: UnitView?) {
        check(projectile.id !in displays) { "projectile ${projectile.id} is already shown" }
        val display = Entity(EntityType.ITEM_DISPLAY)
        display.setNoGravity(true)
        display.setHasPhysics(false)
        display.editEntityMeta(ItemDisplayMeta::class.java) { meta ->
            meta.itemStack = ItemStack.of(Material.ARROW)
            meta.leftRotation = ARROW_ALONG_Z.clone()
            meta.posRotInterpolationDuration = INTERPOLATION_TICKS
        }
        display.setInstance(instance, position(projectile, target, Pos.ZERO))
        displays[projectile.id] = display
    }

    override fun update(projectile: ProjectileView, target: UnitView?) {
        val display = shown(projectile.id)
        display.teleport(position(projectile, target, display.position))
    }

    override fun despawn(projectileId: Int) {
        shown(projectileId).remove()
        displays.remove(projectileId)
    }

    override fun clear() {
        displays.values.forEach(Entity::remove)
        displays.clear()
    }

    private fun shown(projectileId: Int): Entity =
        checkNotNull(displays[projectileId]) { "projectile $projectileId is not shown" }

    /** At the projectile's point, turned towards its target; without a heading, the [previous] one is kept. */
    private fun position(projectile: ProjectileView, target: UnitView?, previous: Pos): Pos {
        val heading = ProjectileHeading.of(projectile, target) ?: ProjectileHeading(previous.yaw, previous.pitch)
        return Pos(projectile.x, projectile.y, projectile.z, heading.yaw, heading.pitch)
    }

    private companion object {
        const val INTERPOLATION_TICKS = 1

        /**
         * The arrow item lies in the XY plane, tip towards +X+Y, and an item display shows it turned half a turn about
         * Y, tip towards −X+Y: this quaternion (x, y, z, w), R_y(−90°)·R_z(−135°), lays the tip along +Z, the facing
         * of the entity, so that its yaw and pitch aim the arrow.
         */
        val ARROW_ALONG_Z = floatArrayOf(0.6532815f, -0.27059805f, -0.6532815f, 0.27059805f)
    }
}
