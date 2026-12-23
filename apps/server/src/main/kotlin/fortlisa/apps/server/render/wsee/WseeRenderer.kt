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
 *
 * Not thread-safe: every call, [addViewer] and [removeViewer] included, comes from the MatchRunner tick task.
 * Minestom's join and disconnect events only post a request to its queue, and a disconnect must end in
 * [removeViewer].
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
        val position = unit.position()
        val model = BlockbenchModel(WseeModelPack.modelId(def.model))
        model.init(instance, position)
        viewers.forEach(model::addViewer)
        val shownUnit = ShownUnit(model, AnimationHandlerImpl(model), def.animations, position)
        shownUnit.play(unit.animation, unit.animationStartTick)
        shownUnits[unit.id] = shownUnit
    }

    override fun update(unit: UnitView) {
        val shownUnit = shownUnits.getValue(unit.id)
        shownUnit.moveTo(unit.position())
        shownUnit.play(unit.animation, unit.animationStartTick)
    }

    override fun onEvent(event: BattleEvent) {
        if (event is Damaged) shownUnits.getValue(event.targetId).playOnce(HIT_CLIP)
    }

    override fun despawn(unitId: Int) {
        shownUnits.remove(unitId)?.destroy()
    }

    override fun clear() {
        shownUnits.values.forEach(ShownUnit::destroy)
        shownUnits.clear()
    }

    /** engine.md §1: mcYaw = toDegrees(yaw) − 90; y is the feet. */
    private fun UnitView.position(): Pos = Pos(x, y, z, (Math.toDegrees(yaw) - MINECRAFT_YAW_OFFSET).toFloat(), 0f)

    private class ShownUnit(
        val model: BlockbenchModel,
        private val animationHandler: AnimationHandler,
        private val animations: AnimationSet,
        private var position: Pos,
    ) {
        private var clip: String? = null
        private var clipStartTick = Int.MIN_VALUE

        /** A unit standing still sends nothing: WSEE would move every bone again. */
        fun moveTo(newPosition: Pos) {
            if (newPosition == position) return
            position = newPosition
            model.setPosition(newPosition)
            model.setGlobalRotation(newPosition.yaw.toDouble())
        }

        /**
         * engine.md §5.6 sets a new animationStartTick on every state entry, so a new clip or a new start tick
         * restarts the animation.
         */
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

                else -> {
                    // An ability clip plays in WINDUP and RECOVER, where the unit stands still: when `hit`
                    // interrupts it, WSEE falls back to the loop, which must then be idle, not the walk cycle.
                    animationHandler.playRepeat(animations.idle)
                    playOnce(animation)
                }
            }
        }

        fun playOnce(animation: String) = animationHandler.playOnce(animation) {}

        fun destroy() {
            animationHandler.destroy()
            model.destroy()
        }
    }

    private companion object {
        const val HIT_CLIP = "hit"
        const val BLEND_TICKS = 3
        const val MINECRAFT_YAW_OFFSET = 90.0
    }
}
