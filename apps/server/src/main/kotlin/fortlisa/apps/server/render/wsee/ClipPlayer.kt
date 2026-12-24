package fortlisa.apps.server.render.wsee

import net.worldseed.multipart.animations.AnimationHandler.AnimationDirection

/**
 * Plays the [clips] of one [model]: a loop, and over it a clip played once, which hands back to the loop at its end. A
 * clip asked for between two calls of [tick] shows its first pose at the second one.
 */
internal class ClipPlayer(private val clips: Map<String, ClipPoses>, private val model: BlockbenchModel) {
    private var loop: ClipPoses? = null
    private var loopTick = 0

    /** The pose the current loop fades in from; null when it plays alone. */
    private var fadeFrom: List<BonePose>? = null
    private var once: ClipPoses? = null
    private var onceTick = 0

    /** Fades [name] in, unless it is already the loop. A clip played once goes on to its end first. */
    fun loop(name: String) {
        val next = clip(name)
        if (next === loop) return
        startLoop(next)
        if (once == null) fadeFrom = model.pose
    }

    /** Shows [name] from its start at once, cutting the clip played once, if any; else like [loop]. */
    fun cutToLoop(name: String) {
        if (once == null) return loop(name)
        once = null
        startLoop(clip(name))
    }

    fun playOnce(name: String) {
        once = clip(name)
        onceTick = 0
    }

    /** The clip played once ends in its last pose: nothing takes over. */
    fun stopLoop() {
        loop = null
    }

    /** One server tick; [drawn] tells whether the model takes the pose of this tick. */
    fun tick(drawn: Boolean) {
        once?.let { if (onceTick == it.lengthTicks) finish(it) }
        val playedOnce = once
        if (playedOnce != null) {
            if (drawn) model.pose = playedOnce.at(onceTick)
            onceTick++
            return
        }
        val looped = loop ?: return
        if (drawn) model.pose = faded(looped.looped(loopTick))
        loopTick++
        if (loopTick == FADE_TICKS) fadeFrom = null
    }

    private fun finish(clip: ClipPoses) {
        once = null
        loop?.let(::startLoop)
        model.triggerAnimationEnd(clip.name, AnimationDirection.FORWARD)
    }

    private fun startLoop(clip: ClipPoses) {
        loop = clip
        loopTick = 0
        fadeFrom = null
    }

    private fun faded(pose: List<BonePose>): List<BonePose> {
        val from = fadeFrom ?: return pose
        val share = loopTick.toDouble() / FADE_TICKS
        return pose.indices.map { from[it].towards(pose[it], share) }
    }

    private fun clip(name: String): ClipPoses =
        requireNotNull(clips[name]) { "model ${model.id} has no clip $name: ${clips.keys}" }

    private companion object {
        const val FADE_TICKS = 3
    }
}
