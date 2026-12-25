package fortlisa.battle.domain.movement

import fortlisa.battle.domain.api.SteeringTrace
import fortlisa.battle.domain.core.ChargeMotion
import fortlisa.battle.domain.core.KnockbackMotion
import fortlisa.battle.domain.core.MovementIntent
import fortlisa.battle.domain.core.TickSystem
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.math.EngineMath
import fortlisa.battle.domain.spatial.Photo
import fortlisa.battle.domain.tuning.Tuning

/**
 * Phase 6 (engine.md §8): for each living unit by id, steering (steps 1–3, read from the photo taken at the start
 * of the phase) then integration (step 4), or only knockback (step 5) or charge (step 6), as step 0 decides; then
 * [Collisions].
 */
class MovementSystem : TickSystem {
    // One photo for steering and collisions: collisions retake it only after steering has finished reading it.
    private val photo = Photo()
    private val collisions = Collisions(photo)

    // Desired velocity (step 1) and separation (step 2) of the unit being steered: fields, not returned pairs, so
    // nothing is allocated per unit.
    private var desiredX = 0.0
    private var desiredZ = 0.0
    private var separationX = 0.0
    private var separationZ = 0.0

    override fun run(world: World) {
        photo.take(world)
        val units = world.units
        for (p in 0 until units.size) {
            val u = units[p]
            if (!photo.alive[p]) continue
            val knockback = u.knockback
            val charge = u.charge
            when {
                knockback != null -> {
                    u.vx = 0.0
                    u.vz = 0.0
                    knockBack(world, u, knockback)
                }

                charge != null -> charge(world, u, charge)

                else -> {
                    steer(world, p, u)
                    moveWithFallback(world.nav.pathsOf(u.def), u, u.vx, u.vz)
                }
            }
        }
        collisions.run(world)
    }

    /** Steps 1 to 3. */
    private fun steer(world: World, p: Int, u: UnitState) {
        val speed = u.def.speed / Tuning.TICKS_PER_SECOND / world.nav.pathsOf(u.def).costAt(photo.x[p], photo.z[p])
        desire(p, u, speed)
        separationX = 0.0
        separationZ = 0.0
        if (u.intent.mode != MovementIntent.Mode.HOLD) separate(world, p, u, Tuning.SEP_WEIGHT * speed)
        var vx = desiredX + separationX
        var vz = desiredZ + separationZ
        val magnitude = EngineMath.sqrt(vx * vx + vz * vz)
        if (magnitude > speed) {
            vx = vx / magnitude * speed
            vz = vz / magnitude * speed
        }
        u.vx = vx
        u.vz = vz
        turn(p, u, EngineMath.min(magnitude, speed)) // |vel| after the cap
        world.debug?.steering(SteeringTrace(u.id, desiredX, desiredZ, separationX, separationZ))
    }

    /** Step 3, the yaw: along the velocity, except for a unit waiting in range, which keeps looking at its target. */
    private fun turn(p: Int, u: UnitState, velocity: Double) {
        val intent = u.intent
        if (intent.mode == MovementIntent.Mode.APPROACH && intent.facesTarget) {
            val dx = intent.targetX - photo.x[p]
            val dz = intent.targetZ - photo.z[p]
            if (dx != 0.0 || dz != 0.0) u.yaw = EngineMath.atan2(dz, dx) // coinciding centres: no direction, keep yaw
        } else if (velocity > Tuning.YAW_EPSILON) {
            u.yaw = EngineMath.atan2(u.vz, u.vx)
        }
    }

    /** Step 1: APPROACH goes to the target, slowed over the arrive zone; FLEE runs from the source; otherwise zero. */
    private fun desire(p: Int, u: UnitState, speed: Double) {
        desiredX = 0.0
        desiredZ = 0.0
        val intent = u.intent
        val dx = intent.targetX - photo.x[p]
        val dz = intent.targetZ - photo.z[p]
        val dist = EngineMath.sqrt(dx * dx + dz * dz)
        val v = when (intent.mode) {
            // Never beyond the target, so that a unit stops on the very centre of a cell where it turns.
            MovementIntent.Mode.APPROACH ->
                EngineMath.min(speed * arrival(dist - u.def.radius - intent.targetRadius, intent), dist)

            MovementIntent.Mode.FLEE -> -speed

            MovementIntent.Mode.HOLD, MovementIntent.Mode.SEPARATE_ONLY -> return
        }
        if (dist > 0.0) { // normalize((0, 0)) = (0, 0)
            desiredX = dx / dist * v
            desiredZ = dz / dist * v
        }
    }

    /** From 1 beyond the arrive zone down to 0 at the stop distance, for a target at [edge] blocks. */
    private fun arrival(edge: Double, intent: MovementIntent): Double =
        EngineMath.clamp((edge - intent.stopDistance) / Tuning.ARRIVE_ZONE, 0.0, 1.0)

    /** Step 2: living allies on the same level, ground or air, by ascending id, read from the photo; the sum is then weighted. */
    private fun separate(world: World, p: Int, u: UnitState, weight: Double) {
        val n = photo.neighbours(p, u.def.radius + photo.maxRadius + Tuning.SEP_MARGIN)
        for (k in 0 until n) {
            val a = photo.neighbour(k)
            val ally = world.units[a]
            if (a != p && ally.team == u.team && ally.def.flies == u.def.flies) addPushAway(p, u, a, ally)
        }
        separationX *= weight
        separationZ *= weight
    }

    private fun addPushAway(p: Int, u: UnitState, a: Int, ally: UnitState) {
        val reach = u.def.radius + ally.def.radius + Tuning.SEP_MARGIN
        val dx = photo.x[p] - photo.x[a]
        val dz = photo.z[p] - photo.z[a]
        val dist = EngineMath.sqrt(dx * dx + dz * dz)
        if (dist >= reach) return
        val falloff = 1.0 - dist / reach
        if (dist == 0.0) {
            // Coinciding centres: the larger id goes to +X, the other to −X.
            separationX += if (u.id > ally.id) falloff else -falloff
        } else {
            separationX += dx / dist * falloff
            separationZ += dz / dist * falloff
        }
    }

    /** Step 6: straight on, and over at once against a wall. */
    private fun charge(world: World, u: UnitState, charge: ChargeMotion) {
        u.vx = charge.dirX * charge.perTick
        u.vz = charge.dirZ * charge.perTick
        val paths = world.nav.pathsOf(u.def)
        val free = paths.isValid(u.x + u.vx, u.z + u.vz)
        if (free) moveWithFallback(paths, u, u.vx, u.vz)
        charge.elapsed = if (free) charge.elapsed + 1 else charge.totalTicks
    }

    /** Step 5. */
    private fun knockBack(world: World, u: UnitState, knockback: KnockbackMotion) {
        val paths = world.nav.pathsOf(u.def)
        moveWithFallback(paths, u, knockback.dirX * knockback.perTick, knockback.dirZ * knockback.perTick)
        knockback.elapsed += 1
        val t = knockback.elapsed.toDouble() / knockback.totalTicks
        u.y = world.definition.arena.floorY + 1.0 + u.def.altitude + ARC_FACTOR * knockback.height * t * (1.0 - t)
    }

    private companion object {
        /** 4·t·(1 − t) peaks at 1 for t = 1/2: the unit reaches `height` halfway through its knockback. */
        const val ARC_FACTOR = 4.0
    }
}
