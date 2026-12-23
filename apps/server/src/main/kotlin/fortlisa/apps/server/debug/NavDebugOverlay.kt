package fortlisa.apps.server.debug

import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.def.UnitDef
import fortlisa.battle.domain.nav.NavGrid
import net.minestom.server.instance.Instance
import net.minestom.server.network.packet.server.play.ParticlePacket
import net.minestom.server.particle.Particle

/**
 * `/debug nav` (architecture.md §Serveur): particles where the engine sees things, not where Minestom shows them — the
 * centre and the collision circle of every live unit, and every non-walkable cell of the engine's grid.
 * Toggled from any thread; drawn from the tick task only.
 */
class NavDebugOverlay(private val instance: Instance) {
    /** Written by [toggle] on a command thread, read by [draw] on the tick task. */
    @Volatile
    private var enabled = false

    private var blockedCells: List<Pair<Double, Double>> = emptyList()
    private var blockedCellsY = 0.0

    /** Returns the new state. Synchronized: two players may toggle at once. */
    @Synchronized
    fun toggle(): Boolean {
        enabled = !enabled
        return enabled
    }

    /** The grid is the one the engine builds from the same ArenaDef (engine.md §8, « Grille »). */
    fun show(arena: ArenaDef) {
        val grid = NavGrid.flat(arena)
        blockedCells = buildList {
            for (j in 0 until grid.sizeZ) {
                for (i in 0 until grid.sizeX) {
                    if (!grid.cell(i, j).walkable) add(i + HALF to j + HALF)
                }
            }
        }
        blockedCellsY = arena.floorY + arena.borderHeight + ABOVE_BLOCK
    }

    /** [unitTypes] maps a unit's `type` to its definition. */
    fun draw(output: TickOutput, unitTypes: Map<String, UnitDef>) {
        if (!enabled || output.tick % DRAW_PERIOD_TICKS != 0) return
        for ((x, z) in blockedCells) particle(BLOCKED, x, blockedCellsY, z)
        for (unit in output.units) {
            if (unit.hp <= 0.0) continue // engine.md §1: dead units no longer collide
            val radius = unitTypes.getValue(unit.type).radius
            val color = if (unit.team == Team.RED) RED else BLUE
            val y = unit.y + ABOVE_FEET
            particle(color, unit.x, y, unit.z)
            for (k in 0 until CIRCLE_POINTS) {
                val angle = 2 * Math.PI * k / CIRCLE_POINTS
                particle(color, unit.x + radius * Math.cos(angle), y, unit.z + radius * Math.sin(angle))
            }
        }
    }

    private fun particle(particle: Particle, x: Double, y: Double, z: Double) {
        instance.sendGroupedPacket(ParticlePacket(particle, x, y, z, 0f, 0f, 0f, 0f, 1))
    }

    private companion object {
        const val HALF = 0.5
        const val ABOVE_BLOCK = 1.2
        const val ABOVE_FEET = 0.1
        const val CIRCLE_POINTS = 12
        const val DRAW_PERIOD_TICKS = 5 // the particles last longer than that: no need to resend every tick

        // Particles that carry their colour: a coloured dust would need Adventure's RGBLike, outside the allowed
        // dependencies (docs/tooling.md §Dépendances autorisées).
        val RED: Particle = Particle.FLAME
        val BLUE: Particle = Particle.SOUL_FIRE_FLAME
        val BLOCKED: Particle = Particle.HAPPY_VILLAGER
    }
}
