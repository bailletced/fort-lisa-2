package fortlisa.apps.server.render.wsee

import fortlisa.battle.domain.api.UnitTag
import fortlisa.battle.domain.def.ChargeParams
import fortlisa.battle.domain.def.UnitDef
import net.minestom.server.coordinate.Pos
import net.worldseed.multipart.animations.AnimationHandler
import kotlin.math.floor

/** A unit shown by WseeRenderer: its model, turned and moved, and the clip it plays. */
internal class ShownUnit(
    val blockbenchModel: BlockbenchModel,
    private val animationHandler: AnimationHandler,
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
     * Only what changed is sent: a move costs one root packet, a turn two packets per bone. A client receives a yaw
     * in 256 steps per turn, so a turn within the same step would show nothing.
     */
    fun moveTo(newPosition: Pos) {
        if (!newPosition.samePoint(position)) blockbenchModel.position = newPosition
        if (yawStep(newPosition.yaw) != yawStep(shownYaw)) {
            blockbenchModel.globalRotation = newPosition.yaw.toDouble()
            shownYaw = newPosition.yaw
        }
        position = newPosition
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
            in loops -> playLoop(animation)

            animations.death -> {
                // A dead unit must not fall back to its walk cycle when the one-shot ends.
                animationHandler.repeating?.let(animationHandler::stopRepeat)
                playOnce(animation)
            }

            else -> {
                // An ability clip plays in WINDUP and RECOVER, where the unit stands still: when `hit`
                // interrupts it, WSEE falls back to the loop, which must then be idle, not the walk cycle.
                animationHandler.playRepeat(animations.idle)
                playOnce(animation)
            }
        }
    }

    /**
     * WSEE 13.0.4 starts a loop asked for during a one-shot when the one-shot ends, and leaves it at weight 0 if it
     * was blended out before: the unit would slide without moving a limb. So the weight is restored, and a run cuts
     * the one-shot. `flee` does not: the start of a frightened unit is seen whole (contracts.md C4).
     */
    private fun playLoop(animation: String) {
        val oneShot = animationHandler.playing?.takeIf { it !in loops }
        animationHandler.playRepeat(animation, BLEND_TICKS)
        if (oneShot == null) return
        val loop = checkNotNull(animationHandler.getAnimation(animation)) { "no clip $animation" }
        loop.setWeight(1.0)
        if (animation in runs) {
            animationHandler.getAnimation(oneShot)?.stop()
            loop.play(false)
        }
    }

    /** A loop waits for the end of a one-shot clip: the start of fright cuts an attack short, then `flee` plays. */
    fun startle() = playOnce(HIT_CLIP)

    fun flinch() {
        if (clip !in steadyClips) playOnce(HIT_CLIP)
    }

    private fun playOnce(animation: String) = animationHandler.playOnce(animation) {}

    private fun yawStep(yaw: Float): Int = floor(yaw * YAW_STEPS / FULL_TURN).toInt()

    fun destroy() {
        animationHandler.destroy()
        blockbenchModel.destroy()
    }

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
        const val BLEND_TICKS = 3
        const val FULL_TURN = 360.0
        const val YAW_STEPS = 256
    }
}
