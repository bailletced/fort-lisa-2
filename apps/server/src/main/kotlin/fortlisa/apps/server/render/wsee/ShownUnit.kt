package fortlisa.apps.server.render.wsee

import fortlisa.battle.domain.api.UnitTag
import fortlisa.battle.domain.def.ChargeParams
import fortlisa.battle.domain.def.UnitDef
import net.minestom.server.coordinate.Pos

/** A unit shown by WseeRenderer: its model, one of its [looks], turned and moved, and the clip it plays. */
internal class ShownUnit(
    private val id: Int,
    private val looks: UnitLooks,
    detailed: Boolean,
    def: UnitDef,
    private var position: Pos,
) {
    private var look = looks.of(detailed)
    var unitModel = look.createModel(position)
        private set
    private val clipPlayer = ClipPlayer(look, unitModel)
    private val animations = def.animations

    /** The clips of a unit on its way, to the enemy or through it. */
    private val runs = setOfNotNull(animations.move, animations.climb, animations.swim) +
        def.abilities.mapNotNull { (it.params as? ChargeParams)?.runAnimation }

    /** The clips that go on until the next one: the states they play in have no fixed length. */
    private val loops = buildSet {
        addAll(runs)
        add(animations.idle)
        add(animations.flee)
    }

    /**
     * The clips no wound interrupts: those of a run, whose legs would freeze while the unit goes on, and the
     * attacks of a large unit, hit so often that they would never be seen whole.
     */
    private val steadyClips = buildSet {
        addAll(runs)
        add(animations.flee)
        if (UnitTag.LARGE in def.tags) addAll(attackClips(def))
    }
    private var clip: String? = null
    private var clipStartTick = Int.MIN_VALUE

    /**
     * Moves the model. Without a viewer within [NEAR_BLOCKS], a full model waits for [animate] to turn; a far model
     * turns with its move. A unit that stands still sends nothing.
     */
    fun moveTo(newPosition: Pos) {
        if (!newPosition.samePoint(position)) unitModel.moveTo(newPosition)
        position = newPosition
        if (isSeenClosely()) unitModel.turn(position.yaw)
    }

    /**
     * engine.md §5.6 sets a new animationStartTick on every state entry, except a RECOVER that keeps the attack
     * clip, so a new clip or a new start tick restarts the animation.
     */
    fun play(animation: String, animationStartTick: Int) {
        if (animation == clip && animationStartTick == clipStartTick) return
        clip = animation
        clipStartTick = animationStartTick
        when (animation) {
            // The legs must move with the unit: a run cuts a clip played once. `flee` does not: the start of a
            // frightened unit is seen whole (contracts.md C4).
            in runs -> clipPlayer.cutToLoop(animation)

            in loops -> clipPlayer.loop(animation)

            animations.death -> {
                clipPlayer.stopLoop() // a dead unit must not fall back to its walk cycle when the clip ends
                clipPlayer.playOnce(animation)
            }

            else -> {
                // An ability clip plays in WINDUP and RECOVER, where the unit stands still: when `hit` interrupts
                // it, the loop that follows must be idle, not the walk cycle.
                clipPlayer.loop(animations.idle)
                clipPlayer.playOnce(animation)
            }
        }
    }

    /**
     * Shows the clip and the yaw at server tick [serverTick]. A model without a viewer within [NEAR_BLOCKS] is drawn
     * every other tick, half of them on even ticks: a client glides the bones of a full model over 2 ticks anyway, and
     * a far model turns a page every 2 ticks.
     */
    fun animate(serverTick: Int) {
        val due = unitModel.pose == null || (serverTick + id) % FAR_DRAW_PERIOD == 0
        val drawn = due || isSeenClosely()
        clipPlayer.tick(drawn)
        if (drawn) unitModel.turn(position.yaw)
    }

    /**
     * The units with the lowest rank are detailed: the squared distance to the nearest viewer. A unit already detailed
     * counts as nearer, so that one on the edge does not switch back and forth.
     */
    fun detailRank(): Double {
        val squaredDistance = unitModel.viewers.minOfOrNull { it.position.distanceSquared(position) }
            ?: Double.POSITIVE_INFINITY
        return if (look === looks.full) squaredDistance * KEPT_SHARE else squaredDistance
    }

    /** The new model is posed before anyone sees it, and the old one goes last: the unit never rests nor disappears. */
    fun showDetailed(detailed: Boolean) {
        val wanted = looks.of(detailed)
        if (wanted === look) return
        val previousModel = unitModel
        look = wanted
        unitModel = wanted.createModel(position)
        clipPlayer.switchTo(wanted, unitModel)
        unitModel.addViewers(previousModel.viewers.toList())
        previousModel.destroy()
    }

    private fun isSeenClosely(): Boolean =
        unitModel.viewers.any { it.position.distanceSquared(position) < NEAR_BLOCKS * NEAR_BLOCKS }

    /** A loop waits for the end of a one-shot clip: the start of fright cuts an attack short, then `flee` plays. */
    fun startle() = clipPlayer.playOnce(HIT_CLIP)

    fun flinch() {
        if (clip !in steadyClips) clipPlayer.playOnce(HIT_CLIP)
    }

    fun destroy() = unitModel.destroy()

    private fun attackClips(def: UnitDef): Set<String> = def.abilities.flatMapTo(mutableSetOf()) { ability ->
        val params = ability.params
        if (params is ChargeParams) {
            listOf(ability.animation, params.stopAnimation)
        } else {
            listOf(ability.animation)
        }
    }

    companion object {
        private const val HIT_CLIP = "hit"
        private const val NEAR_BLOCKS = 32.0

        /** The bone interpolation of WSEE 13.0.4, in ticks: longer would jerk. The far pages last as long. */
        const val FAR_DRAW_PERIOD = 2
        private const val KEPT_SHARE = 0.7 // of the squared distance: about 16 % nearer in blocks
    }
}
