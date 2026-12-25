package fortlisa.apps.server.render.wsee

import net.minestom.server.Viewable
import net.minestom.server.coordinate.Pos
import net.minestom.server.entity.Player
import net.minestom.server.entity.metadata.display.AbstractDisplayMeta
import kotlin.math.floor

/** What one unit is shown with: the entities of a [ModelLook], sent to the viewers it is given. */
internal interface UnitModel : Viewable {
    /** The pose the viewers see; null before the first [show], while the model rests. */
    val pose: Pose?

    fun show(next: Pose)

    fun moveTo(position: Pos)

    /** Sends nothing when the viewers would see no difference. */
    fun turn(yaw: Float)

    /** The clip [name], played once, is over: a WSEE model fires its AnimationCompleteEvent, which the tests watch. */
    fun clipCompleted(name: String) = Unit

    fun destroy()
}

internal fun UnitModel.addViewers(players: Collection<Player>) = players.forEach(::addViewer)

/** The yaw of the displays of a unit that faces [yaw]: models look along −Z, Minecraft yaws turn from +Z. */
internal fun modelYaw(yaw: Float): Float = Pos.fixYaw(yaw + HALF_TURN)

/** A client knows 256 yaws: within the same one, a turn shows nothing. */
internal fun looksTheSame(yaw: Float, otherYaw: Float): Boolean = yawStep(yaw) == yawStep(otherYaw)

private fun yawStep(yaw: Float): Int = floor(yaw * YAW_STEPS / FULL_TURN).toInt()

/** What a [UnitModel] shows at one tick of a clip. */
internal interface Pose {
    fun looksLike(other: Pose): Boolean

    /** The pose at [share] (0 to 1) of the way to [target], of the same look. */
    fun towards(target: Pose, share: Double): Pose
}

/**
 * The box a client tests against its field of view: without one, it draws a display even behind the camera. Wide enough
 * for the largest model, its weapon stretched out or its body on the ground.
 */
internal fun AbstractDisplayMeta.boundUnit() {
    width = BOX_WIDTH
    height = BOX_HEIGHT
}

private const val HALF_TURN = 180f
private const val FULL_TURN = 360.0
private const val YAW_STEPS = 256
private const val BOX_WIDTH = 7f
private const val BOX_HEIGHT = 5f
