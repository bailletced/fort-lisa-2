package fortlisa.apps.server.render.wsee

import fortlisa.apps.server.render.UnitRenderer
import fortlisa.battle.domain.api.BattleEvent
import fortlisa.battle.domain.api.Damaged
import fortlisa.battle.domain.api.UnitView
import fortlisa.battle.domain.def.AnimationSet
import fortlisa.battle.domain.def.UnitDef
import net.minestom.server.coordinate.Pos
import net.minestom.server.entity.Player
import net.minestom.server.instance.Instance
import net.worldseed.multipart.animations.AnimationHandler
import net.worldseed.multipart.animations.AnimationHandlerImpl

/**
 * Renders each unit as a WSEE model (ADR 0006, spike of stream G, verdict in ADR 0015). Write-only: it reads
 * [UnitView]s and events, and nothing flows back to the engine. The models must have been converted by
 * [WseeModelPack.load] first.
 */
class WseeRenderer(private val instance: Instance) : UnitRenderer {
    private val shownUnits = mutableMapOf<Int, ShownUnit>()
    private val viewers = mutableSetOf<Player>()

    /** WSEE bones are not auto-viewable: every player who must see the units is registered here. */
    fun addViewer(player: Player) {
        if (viewers.add(player)) shownUnits.values.forEach { it.model.addViewer(player) }
    }

    fun removeViewer(player: Player) {
        if (viewers.remove(player)) shownUnits.values.forEach { it.model.removeViewer(player) }
    }

    override fun spawn(unit: UnitView, def: UnitDef) {
        check(unit.id !in shownUnits) { "unit ${unit.id} is already shown" }
        val model = BlockbenchModel(WseeModelPack.modelId(def.model))
        model.init(instance, unit.position())
        viewers.forEach(model::addViewer)
        val shownUnit = ShownUnit(model, AnimationHandlerImpl(model), def.animations)
        shownUnit.play(unit.animation, unit.animationStartTick)
        shownUnits[unit.id] = shownUnit
    }

    override fun update(unit: UnitView) {
        val shownUnit = shownUnits.getValue(unit.id)
        val position = unit.position()
        shownUnit.model.setPosition(position)
        shownUnit.model.setGlobalRotation(position.yaw.toDouble())
        shownUnit.play(unit.animation, unit.animationStartTick)
    }

    /** contracts.md C4: the `hit` clip plays on Damaged. */
    override fun onEvent(event: BattleEvent) {
        if (event is Damaged) shownUnits[event.targetId]?.playOnce(HIT_CLIP)
    }

    override fun despawn(unitId: Int) {
        shownUnits.remove(unitId)?.destroy()
    }

    override fun clear() {
        shownUnits.values.forEach(ShownUnit::destroy)
        shownUnits.clear()
    }

    private class ShownUnit(
        val model: BlockbenchModel,
        private val animationHandler: AnimationHandler,
        private val animations: AnimationSet,
    ) {
        private var clip: String? = null
        private var clipStartTick = Int.MIN_VALUE

        /** engine.md §5.6: a new clip, or the same clip with a new start tick, restarts the animation. */
        fun play(animation: String, animationStartTick: Int) {
            if (animation == clip && animationStartTick == clipStartTick) return
            clip = animation
            clipStartTick = animationStartTick
            when (animation) {
                animations.idle, animations.move -> animationHandler.playRepeat(animation, BLEND_TICKS)

                animations.death -> {
                    // A dead unit must not fall back to its walk cycle when the one-shot ends.
                    animationHandler.repeating?.let(animationHandler::stopRepeat)
                    playOnce(animation)
                }

                else -> playOnce(animation)
            }
        }

        fun playOnce(animation: String) = animationHandler.playOnce(animation) {}

        fun destroy() {
            animationHandler.destroy()
            model.destroy()
        }
    }

    /** engine.md §1: mcYaw = toDegrees(yaw) − 90; y is the feet. */
    private fun UnitView.position(): Pos = Pos(x, y, z, (Math.toDegrees(yaw) - MINECRAFT_YAW_OFFSET).toFloat(), 0f)

    private companion object {
        const val HIT_CLIP = "hit"
        const val BLEND_TICKS = 3
        const val MINECRAFT_YAW_OFFSET = 90.0
    }
}
