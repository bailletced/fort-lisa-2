package fortlisa.apps.server.render.wsee

import fortlisa.battle.domain.api.UnitTag
import fortlisa.battle.domain.def.ChargeParams
import fortlisa.battle.domain.def.UnitDef
import net.minestom.server.coordinate.Pos
import kotlin.math.floor

/** A unit shown by WseeRenderer: its model, turned and moved, and the clip it plays. */
internal class ShownUnit(
    private val id: Int,
    val blockbenchModel: BlockbenchModel,
    private val clipPlayer: ClipPlayer,
    def: UnitDef,
    private var position: Pos,
) {
    private val animations = def.animations

    /** The clips of a unit on its way, to the enemy or through it. */
    private val runs = setOf(animations.move) +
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

    /** The yaw the bones were last turned to. */
    private var shownYaw = position.yaw

    /**
     * Moves the model, and turns it with the move if the turn can be seen; [animate] turns a far one. A unit that
     * stands still sends nothing.
     */
    fun moveTo(newPosition: Pos) {
        if (!newPosition.samePoint(position)) blockbenchModel.position = newPosition
        position = newPosition
        if (isSeenClosely()) turn()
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
     * every other tick, half of them on even ticks: a client glides each bone over 2 ticks anyway.
     */
    fun animate(serverTick: Int) {
        val due = blockbenchModel.pose == null || (serverTick + id) % FAR_DRAW_PERIOD == 0
        val drawn = due || isSeenClosely()
        clipPlayer.tick(drawn)
        if (drawn) turn()
    }

    /** A turn costs one packet per bone, and a client knows 256 yaws: within the same one, it would show nothing. */
    private fun turn() {
        if (yawStep(position.yaw) == yawStep(shownYaw)) return
        blockbenchModel.turn(position.yaw)
        shownYaw = position.yaw
    }

    private fun isSeenClosely(): Boolean =
        blockbenchModel.viewers.any { it.position.distanceSquared(position) < NEAR_BLOCKS * NEAR_BLOCKS }

    /** A loop waits for the end of a one-shot clip: the start of fright cuts an attack short, then `flee` plays. */
    fun startle() = clipPlayer.playOnce(HIT_CLIP)

    fun flinch() {
        if (clip !in steadyClips) clipPlayer.playOnce(HIT_CLIP)
    }

    private fun yawStep(yaw: Float): Int = floor(yaw * YAW_STEPS / FULL_TURN).toInt()

    fun destroy() = blockbenchModel.destroy()

    private fun attackClips(def: UnitDef): Set<String> = def.abilities.flatMapTo(mutableSetOf()) { ability ->
        val params = ability.params
        if (params is ChargeParams) {
            listOf(ability.animation, params.stopAnimation)
        } else {
            listOf(ability.animation)
        }
    }

    private companion object {
        const val HIT_CLIP = "hit"
        const val NEAR_BLOCKS = 32.0
        const val FAR_DRAW_PERIOD = 2 // the bone interpolation of WSEE 13.0.4, in ticks: longer would jerk
        const val FULL_TURN = 360.0
        const val YAW_STEPS = 256
    }
}
