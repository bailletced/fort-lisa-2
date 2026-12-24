package fortlisa.apps.server.render

import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.api.UnitView
import fortlisa.battle.domain.def.UnitDef

/**
 * The only caller of a [UnitRenderer] and of a [ProjectileRenderer] (contracts.md C4). For each TickOutput, in order:
 * spawn the new units, forward each event, update every unit by id, despawn the unit ids gone from the output; then
 * spawn the new projectiles, update every projectile by id, despawn the projectile ids gone from the output. Each id
 * is spawned once, then despawned once; [reset] forgets them all.
 */
class RenderDriver(private val unitRenderer: UnitRenderer, private val projectileRenderer: ProjectileRenderer) {
    private val shownUnitIds = mutableSetOf<Int>()
    private val shownProjectileIds = mutableSetOf<Int>()

    fun apply(output: TickOutput, unitTypes: Map<String, UnitDef>) {
        for (unit in output.units) {
            if (shownUnitIds.add(unit.id)) unitRenderer.spawn(unit, unitTypes.getValue(unit.type))
        }
        output.events.forEach(unitRenderer::onEvent)
        output.units.forEach(unitRenderer::update)
        despawnVanished(shownUnitIds, output.units.mapTo(HashSet()) { it.id }, unitRenderer::despawn)

        for (projectile in output.projectiles) {
            if (shownProjectileIds.add(projectile.id)) {
                projectileRenderer.spawn(projectile, output.unit(projectile.targetId))
            }
        }
        for (projectile in output.projectiles) projectileRenderer.update(projectile, output.unit(projectile.targetId))
        despawnVanished(shownProjectileIds, output.projectiles.mapTo(HashSet()) { it.id }, projectileRenderer::despawn)
    }

    /** Forgets every shown id, then clears both renderers: the next [apply] spawns everything again. */
    fun reset() {
        shownUnitIds.clear()
        shownProjectileIds.clear()
        unitRenderer.clear()
        projectileRenderer.clear()
    }

    /** Despawns, by increasing id, the [shownIds] absent from [presentIds], and forgets them. */
    private fun despawnVanished(shownIds: MutableSet<Int>, presentIds: Set<Int>, despawn: (Int) -> Unit) {
        val vanishedIds = shownIds.filter { it !in presentIds }.sorted()
        vanishedIds.forEach(despawn)
        shownIds.removeAll(vanishedIds.toSet())
    }

    /** The unit of [id] in this output, whose units are sorted by id (contracts.md C1); null if absent. */
    private fun TickOutput.unit(id: Int): UnitView? {
        val index = units.binarySearch { it.id.compareTo(id) }
        return if (index >= 0) units[index] else null
    }
}
