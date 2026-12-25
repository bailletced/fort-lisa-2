package fortlisa.apps.server.debug

import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.def.Terrain
import fortlisa.battle.domain.def.UnitDef
import fortlisa.battle.domain.nav.NavGrid
import net.minestom.server.coordinate.Vec
import net.minestom.server.instance.Instance
import net.minestom.server.network.packet.server.play.ParticlePacket
import net.minestom.server.particle.Particle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * `/debug nav` (architecture.md §Serveur): particles where the engine sees things, not where Minestom shows them — the
 * centre and the collision circle of every live unit, and every non-walkable cell of the engine's grid.
 * Toggled from any thread; drawn from the tick task only.
 */
class NavDebugOverlay(private val instance: Instance) {
    /** Written by [toggle] on a command thread, read by [draw] on the tick task. */
    @Volatile
    private var enabled = false

    /** One mark per blocked cell: above its tower or its wall, and at the height of the border over water. */
    private var blockedCells: List<Vec> = emptyList()

    /** Returns the new state. Synchronized: two players may toggle at once. */
    @Synchronized
    fun toggle(): Boolean {
        enabled = !enabled
        return enabled
    }

    /**
     * The grid the engine builds from the same ArenaDef (engine.md §8, « Grille ») for a unit that only walks: water,
     * ladders and walls show as blocked, although some units cross them.
     */
    fun show(arena: ArenaDef) {
        val grid = NavGrid.of(arena)
        blockedCells = buildList {
            for (j in 0 until grid.sizeZ) {
                for (i in 0 until grid.sizeX) {
                    if (!grid.cell(i, j).walkable) add(Vec(i + HALF, topOf(arena, i, j) + ABOVE_BLOCK, j + HALF))
                }
            }
        }
    }

    /** Where the mark of the cell goes. The only blocked cells of GROUND are the ring, which no terrain zone covers. */
    private fun topOf(arena: ArenaDef, i: Int, j: Int): Int = arena.floorY +
        when (arena.terrainAt(i, j)) {
            Terrain.TOWER -> arena.towerHeight
            Terrain.WALL, Terrain.LADDER -> arena.wallHeightAt(i, j)
            Terrain.GROUND, Terrain.WATER -> arena.borderHeight
        }

    /** [unitTypes] maps a unit's `type` to its definition. */
    fun draw(output: TickOutput, unitTypes: Map<String, UnitDef>) {
        if (!enabled || output.tick % DRAW_PERIOD_TICKS != 0) return
        for (cell in blockedCells) particle(BLOCKED, cell.x(), cell.y(), cell.z())
        for (unit in output.units) {
            // engine.md §1: dead units no longer collide; a published unit with hp ≤ 0 is already DEAD (phase 7).
            if (unit.state == UnitStateKind.DEAD) continue
            val radius = unitTypes.getValue(unit.type).radius
            val color = if (unit.team == Team.RED) RED else BLUE
            val y = unit.y + ABOVE_FEET
            particle(color, unit.x, y, unit.z)
            for (k in 0 until CIRCLE_POINTS) particle(color, unit.x + radius * COS[k], y, unit.z + radius * SIN[k])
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
        val COS = DoubleArray(CIRCLE_POINTS) { cos(2 * PI * it / CIRCLE_POINTS) }
        val SIN = DoubleArray(CIRCLE_POINTS) { sin(2 * PI * it / CIRCLE_POINTS) }
        const val DRAW_PERIOD_TICKS = 5 // the particles last longer than that: no need to resend every tick

        // Particles that carry their colour: a coloured dust would need Adventure's RGBLike, outside the allowed
        // dependencies (docs/tooling.md §Dépendances autorisées).
        val RED: Particle = Particle.FLAME
        val BLUE: Particle = Particle.SOUL_FIRE_FLAME
        val BLOCKED: Particle = Particle.HAPPY_VILLAGER
    }
}
