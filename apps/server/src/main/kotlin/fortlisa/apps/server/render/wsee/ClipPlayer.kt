package fortlisa.apps.server.render.wsee

/**
 * Plays the clips of the model a unit is shown with, at first [look]: a loop, and over it a clip played once, which
 * hands back to the loop at its end. A clip asked for between two calls of [tick] shows its first pose at the second
 * one.
 */
internal class ClipPlayer(private var look: ModelLook, private var unitModel: UnitModel) {
    private var loop: ClipPoses? = null
    private var loopTick = 0

    /** The pose the current loop fades in from; null when it plays alone. */
    private var fadeFrom: Pose? = null
    private var once: ClipPoses? = null
    private var onceTick = 0

    /** The clip whose last pose stays, once [stopLoop] left nothing to take over. */
    private var lastClip: ClipPoses? = null

    /** Fades [name] in, unless it is already the loop. A clip played once goes on to its end first. */
    fun loop(name: String) {
        val next = clip(name)
        if (next === loop) return
        startLoop(next)
        if (once == null) fadeFrom = unitModel.pose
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

    /** Goes on where it is with [newModel], of another look of the unit. A fade ends at once. */
    fun switchTo(newLook: ModelLook, newModel: UnitModel) {
        look = newLook
        unitModel = newModel
        fadeFrom = null
        loop = loop?.let { clip(it.name) }
        once = once?.let { clip(it.name) }
        lastClip = lastClip?.let { clip(it.name) }
        val shown = once?.at(onceTick) ?: loop?.looped(loopTick) ?: lastClip?.let { it.at(it.lengthTicks) }
        shown?.let(newModel::show)
    }

    /** One server tick; [drawn] tells whether the model takes the pose of this tick. */
    fun tick(drawn: Boolean) {
        once?.let { if (onceTick == it.lengthTicks) finish(it) }
        val playedOnce = once
        if (playedOnce != null) {
            if (drawn) unitModel.show(playedOnce.at(onceTick))
            onceTick++
            return
        }
        val looped = loop ?: return
        if (drawn) unitModel.show(faded(looped.looped(loopTick)))
        loopTick++
        if (loopTick == FADE_TICKS) fadeFrom = null
    }

    private fun finish(clip: ClipPoses) {
        once = null
        loop?.let(::startLoop)
        if (loop == null) {
            lastClip = clip
            unitModel.show(clip.at(clip.lengthTicks)) // drawn or not: no later tick would show the last pose
        }
        unitModel.clipCompleted(clip.name)
    }

    private fun startLoop(clip: ClipPoses) {
        loop = clip
        loopTick = 0
        fadeFrom = null
    }

    private fun faded(pose: Pose): Pose {
        val from = fadeFrom ?: return pose
        val share = loopTick.toDouble() / FADE_TICKS
        return from.towards(pose, share)
    }

    private fun clip(name: String): ClipPoses =
        requireNotNull(look.clips[name]) { "model ${look.name} has no clip $name: ${look.clips.keys}" }

    private companion object {
        const val FADE_TICKS = 3
    }
}
