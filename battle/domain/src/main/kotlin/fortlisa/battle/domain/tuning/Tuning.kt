package fortlisa.battle.domain.tuning

/** Every constant of docs/engine.md, under its name there. Changing one changes the goldens. */
object Tuning {
    /** engine.md §2. */
    const val TICKS_PER_SECOND: Int = 20

    /** engine.md §5.1: units decide when (tick + id) % DECISION_PERIOD == 0. */
    const val DECISION_PERIOD: Int = 5

    /** engine.md §5.2: score bonus of the current target, in blocks. */
    const val HYSTERESIS: Double = 2.0

    /** engine.md §5.1: an advancing unit has arrived this near its place, in blocks. */
    const val ADVANCE_ARRIVED: Double = 2.0

    /** engine.md §5.1: once arrived, it sets off again only this far from its place, in blocks. */
    const val ADVANCE_AGAIN: Double = 4.0

    /** engine.md §5.5: stopDistance = range × STOP_FACTOR without preferredRange. */
    const val STOP_FACTOR: Double = 0.9

    /** engine.md §6.1: extra reach of a melee strike at impact, in blocks. */
    const val MELEE_TOLERANCE: Double = 0.5

    /** engine.md §6.2: projectile spawn height above the feet. */
    const val SHOT_HEIGHT: Double = 1.2

    /** engine.md §6.2: aimed height above the target's feet. */
    const val HIT_HEIGHT: Double = 1.0

    /** engine.md §6.4: how far from its edge a charging unit strikes, in blocks. */
    const val CHARGE_REACH: Double = 0.3

    /** engine.md §8: separation reach beyond the two radii, in blocks. */
    const val SEP_MARGIN: Double = 0.3

    /** engine.md §8: weight of separation, as a fraction of speed per tick. */
    const val SEP_WEIGHT: Double = 0.5

    /** engine.md §8: distance over which an approaching unit slows down. */
    const val ARRIVE_ZONE: Double = 1.0

    /** engine.md §8. */
    const val COLLISION_ITERATIONS: Int = 2

    /** engine.md §8: a straight line is read this often, in blocks. */
    const val LINE_STEP: Double = 0.25

    /** engine.md §8: a route is kept while its goal moved by less than this share of the distance left. */
    const val ROUTE_DRIFT: Double = 0.125

    /** engine.md §8: and always while it moved by less than this, in blocks. */
    const val ROUTE_DRIFT_MIN: Double = 1.5

    /** engine.md §8: how near the centre of a cell of its route a unit passes, in blocks. */
    const val CELL_REACHED: Double = 0.3

    /**
     * engine.md §8: how much the blocks of a tower exceed the walls, and the highest altitude, in blocks. Copied in
     * the visualizer (model/arena.ts).
     */
    const val TOWER_RISE: Int = 8

    /** engine.md §8: how deep the feet of a swimmer are below the ground, in blocks. */
    const val SWIM_DEPTH: Double = 1.2

    /** engine.md §8: two units on the ground are at the same height if their elevations differ by less, in blocks. */
    const val BODY_HEIGHT: Double = 1.8

    /**
     * engine.md §8, "Hauteur": this near the next cell of its way to a ladder, in blocks, a unit that gives way lets
     * its ally walk through it.
     */
    const val LADDER_MOUTH: Double = 1.5

    /**
     * engine.md §11: how far above the ground, or above or below the top of a wall, a player may be and still stand
     * there, in blocks.
     */
    const val HERO_JUMP: Double = 1.5

    /** engine.md §11: a hero this near where its player stands goes straight, in blocks. */
    const val HERO_NEAR: Double = 2.0

    /** engine.md §11: nearer than this to its player, a hero does not look like it walks, in blocks. */
    const val HERO_STILL: Double = 0.05

    /** engine.md §11: a strike asked for this many ticks before its ability is ready waits for it. */
    const val HERO_STRIKE_WAIT: Int = 6

    /** engine.md §11: a chain of blows waits this long, once a blow is over, for the next one. */
    const val CHAIN_TICKS: Int = 14

    /** engine.md §11: a unit has obeyed this near the place of the order, in blocks: a whole army stands there. */
    const val ORDER_ARRIVED: Double = 5.0

    /** engine.md §11: then it goes back only from this far, in blocks. */
    const val ORDER_AGAIN: Double = 8.0

    /** engine.md §12: how far the hands of a hero reach, in blocks, sideways as in height. */
    const val HAND_REACH: Double = 2.5

    /** engine.md §12: a guide advances only while a hero is this near, in blocks. */
    const val LEAD_NEAR: Double = 9.0

    /** engine.md §12: the share of its hp that a wave beaten gives back to the light. */
    const val LIGHT_MENDING: Double = 0.25

    /** engine.md §12: what a defender with COURAGE suffers of the damage. */
    const val COURAGE_ARMOR: Double = 0.5

    /** engine.md §12: how much harder a defender with COURAGE strikes. */
    const val COURAGE_DAMAGE: Double = 1.5

    /** engine.md §6.6: the largest gap a fire leaves before the wall that stops it, in blocks. */
    const val BLAZE_CONTACT: Double = 0.1

    /** engine.md §12: how far apart the fires of a hero with COURAGE are, in radians. */
    const val BLAZE_FAN: Double = 0.45

    /** engine.md §12: how much further the blows of a defender with COURAGE throw. */
    const val COURAGE_PUSH: Double = 2.0

    /** engine.md §12: how long an enemy struck by a defender with JUSTICE is marked. */
    const val MARK_TICKS: Int = 120

    /** engine.md §12: what a marked unit suffers of the damage. */
    const val MARK_DAMAGE: Double = 1.5

    /** engine.md §12: how much nearer a marked unit seems to its enemies, in blocks. */
    const val MARK_PREFERENCE: Double = 8.0

    /** engine.md §12: how far the lightning of JUSTICE leaps from who is struck, edge to edge, in blocks. */
    const val LIGHTNING_REACH: Double = 4.0

    /** engine.md §12: the share of the blow that the lightning carries. */
    const val LIGHTNING_DAMAGE: Double = 0.4

    /**
     * engine.md §12: how long the last blow of a chain or a fire freezes, with PATIENCE. Longer than a whole chain
     * (32 ticks with the sword): the next last blow falls on ice, which it does not renew, so that the enemy thaws.
     */
    const val FREEZE_TICKS: Int = 36

    /** engine.md §12: how long an enemy struck by a defender with PATIENCE is slowed. */
    const val SLOW_TICKS: Int = 80

    /** engine.md §12: the speed that a slowed unit keeps. */
    const val SLOW_FACTOR: Double = 0.4

    /** engine.md §12: what each hero with PATIENCE gives back to the light once set, in hp per tick. */
    const val PATIENCE_MENDING: Double = 0.5

    /** engine.md §8: below this speed the yaw is kept. */
    const val YAW_EPSILON: Double = 1e-6
}
