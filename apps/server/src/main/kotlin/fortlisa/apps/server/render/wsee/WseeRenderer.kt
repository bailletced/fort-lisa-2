package fortlisa.apps.server.render.wsee

import fortlisa.apps.server.render.CLIENT_DELAY_TICKS
import fortlisa.apps.server.render.ProjectileHeading
import fortlisa.apps.server.render.ProjectileRenderer
import fortlisa.apps.server.render.UnitRenderer
import fortlisa.battle.domain.api.BattleEvent
import fortlisa.battle.domain.api.Damaged
import fortlisa.battle.domain.api.Frightened
import fortlisa.battle.domain.api.ProjectileView
import fortlisa.battle.domain.api.UnitTag
import fortlisa.battle.domain.api.UnitView
import fortlisa.battle.domain.def.ChargeParams
import fortlisa.battle.domain.def.UnitDef
import fortlisa.battle.domain.tuning.Tuning
import net.minestom.server.coordinate.Pos
import net.minestom.server.entity.Player
import net.minestom.server.instance.Instance
import net.minestom.server.timer.TaskSchedule
import net.worldseed.multipart.animations.AnimationHandler
import net.worldseed.multipart.animations.AnimationHandlerImpl

/**
 * Renders each unit as a WSEE model (ADR 0006, spike of stream G, verdict in ADR 0015), and through [projectiles] each
 * projectile as the model named `projectileModel`, shown to the same viewers. Write-only: it reads [UnitView]s,
 * [ProjectileView]s and events, and nothing flows back to the engine. The models must have been converted by
 * [WseeModelPack.load] first.
 *
 * Not thread-safe: call it only from the MatchRunner tick task; join and disconnect listeners enqueue a request for
 * that task; a disconnect must end in [removeViewer].
 */
class WseeRenderer(private val instance: Instance, projectileModel: String) : UnitRenderer {
    private val shownUnits = mutableMapOf<Int, ShownUnit>()
    private val shownProjectiles = mutableMapOf<Int, BlockbenchModel>()

    /** Projectiles that have hit, or lost their target, and are still flying their last blocks in the client. */
    private val landingProjectiles = mutableSetOf<BlockbenchModel>()
    private val viewers = mutableSetOf<Player>()

    /** The projectiles, as WSEE models of the same viewers: a C4 ProjectileRenderer, driven by RenderDriver. */
    val projectiles: ProjectileRenderer = WseeProjectileRenderer(projectileModel)

    /** WSEE bones are not auto-viewable: every player who must see the units and projectiles is registered here. */
    fun addViewer(player: Player) {
        if (!viewers.add(player)) return
        shownUnits.values.forEach { it.blockbenchModel.addViewer(player) }
        (shownProjectiles.values + landingProjectiles).forEach { it.addViewer(player) }
    }

    fun removeViewer(player: Player) {
        if (!viewers.remove(player)) return
        shownUnits.values.forEach { it.blockbenchModel.removeViewer(player) }
        (shownProjectiles.values + landingProjectiles).forEach { it.removeViewer(player) }
    }

    override fun spawn(unit: UnitView, def: UnitDef) {
        check(unit.id !in shownUnits) { "unit ${unit.id} is already shown" }
        val position = unit.position()
        val blockbenchModel = BlockbenchModel(WseeModelPack.convertedModelId(def.model))
        blockbenchModel.init(instance, position)
        // A unit that never moves gets no later turn: its facing must not rest on the yaw WSEE gives each display
        // when it spawns it.
        blockbenchModel.globalRotation = position.yaw.toDouble()
        viewers.forEach(blockbenchModel::addViewer)
        val shownUnit = ShownUnit(blockbenchModel, AnimationHandlerImpl(blockbenchModel), def, position)
        shownUnit.play(unit.animation, unit.animationStartTick)
        shownUnits[unit.id] = shownUnit
    }

    override fun update(unit: UnitView) {
        val shownUnit = shown(unit.id)
        shownUnit.moveTo(unit.position())
        shownUnit.play(unit.animation, unit.animationStartTick)
    }

    override fun onEvent(event: BattleEvent) {
        when (event) {
            is Damaged -> shown(event.targetId).flinch()

            // A loop waits for the end of a one-shot clip: the start of fright cuts an attack short, then `flee` plays.
            is Frightened -> shown(event.unitId).playOnce(HIT_CLIP)

            else -> Unit
        }
    }

    override fun despawn(unitId: Int) {
        shown(unitId).destroy()
        shownUnits.remove(unitId)
    }

    override fun clear() {
        shownUnits.values.forEach(ShownUnit::destroy)
        shownUnits.clear()
    }

    private fun shown(unitId: Int): ShownUnit = checkNotNull(shownUnits[unitId]) { "unit $unitId is not shown" }

    /** engine.md §1: mcYaw = toDegrees(yaw) − 90; y is the feet. */
    private fun UnitView.position(): Pos = Pos(x, y, z, (Math.toDegrees(yaw) - MINECRAFT_YAW_OFFSET).toFloat(), 0f)

    /**
     * Each projectile as one [model] model, whose Blockbench geometry flies towards +Z: WSEE turns each bone to half a
     * turn past the global rotation, which brings +Z, not a unit's −Z, onto the heading's yaw.
     */
    private inner class WseeProjectileRenderer(private val model: String) : ProjectileRenderer {
        /** Where each shown projectile will hit: the chest of its target, as last published. */
        private val aims = mutableMapOf<Int, Pos>()

        override fun spawn(projectile: ProjectileView, target: UnitView?) {
            check(projectile.id !in shownProjectiles) { "projectile ${projectile.id} is already shown" }
            val blockbenchModel = BlockbenchModel(WseeModelPack.convertedModelId(model))
            blockbenchModel.init(instance, projectile.position())
            blockbenchModel.turnTo(projectile, target)
            viewers.forEach(blockbenchModel::addViewer)
            shownProjectiles[projectile.id] = blockbenchModel
            aimAt(projectile.id, target)
        }

        override fun update(projectile: ProjectileView, target: UnitView?) {
            val blockbenchModel = shownProjectile(projectile.id)
            blockbenchModel.position = projectile.position()
            blockbenchModel.turnTo(projectile, target)
            aimAt(projectile.id, target)
        }

        /**
         * The engine drops a projectile on the tick it arrives, so its last published point is one step short of the
         * target, and a client shows a model CLIENT_DELAY_TICKS late: the model covers this last step before it goes.
         * One whose target died goes the same way, to where the target last stood.
         */
        override fun despawn(projectileId: Int) {
            val blockbenchModel = shownProjectile(projectileId)
            shownProjectiles.remove(projectileId)
            aims.remove(projectileId)?.let { blockbenchModel.position = it }
            landingProjectiles += blockbenchModel
            instance.scheduler().buildTask {
                if (landingProjectiles.remove(blockbenchModel)) blockbenchModel.destroy()
            }.delay(TaskSchedule.tick(CLIENT_DELAY_TICKS)).schedule()
        }

        override fun clear() {
            (shownProjectiles.values + landingProjectiles).forEach(BlockbenchModel::destroy)
            shownProjectiles.clear()
            landingProjectiles.clear()
            aims.clear()
        }

        private fun shownProjectile(projectileId: Int): BlockbenchModel =
            checkNotNull(shownProjectiles[projectileId]) { "projectile $projectileId is not shown" }

        private fun ProjectileView.position() = Pos(x, y, z)

        private fun aimAt(projectileId: Int, target: UnitView?) {
            if (target != null) aims[projectileId] = Pos(target.x, target.y + Tuning.HIT_HEIGHT, target.z)
        }

        /** Without a heading (no target, or already on its point), the model keeps its rotation. */
        private fun BlockbenchModel.turnTo(projectile: ProjectileView, target: UnitView?) {
            val heading = ProjectileHeading.of(projectile, target) ?: return
            setGlobalRotation(heading.yaw - HALF_TURN, heading.pitch.toDouble())
        }
    }

    private class ShownUnit(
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

        /** Only what changed is sent: a move costs one root packet, a turn two packets per bone. */
        fun moveTo(newPosition: Pos) {
            if (!newPosition.samePoint(position)) blockbenchModel.position = newPosition
            if (newPosition.yaw != position.yaw) blockbenchModel.globalRotation = newPosition.yaw.toDouble()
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

        fun flinch() {
            if (clip !in steadyClips) playOnce(HIT_CLIP)
        }

        fun playOnce(animation: String) = animationHandler.playOnce(animation) {}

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
    }

    private companion object {
        const val HIT_CLIP = "hit"
        const val BLEND_TICKS = 3
        const val MINECRAFT_YAW_OFFSET = 90.0
        const val HALF_TURN = 180.0
    }
}
