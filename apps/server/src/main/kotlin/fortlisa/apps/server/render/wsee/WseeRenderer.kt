package fortlisa.apps.server.render.wsee

import fortlisa.apps.server.render.ProjectileRenderer
import fortlisa.apps.server.render.UnitRenderer
import fortlisa.apps.server.render.mcYaw
import fortlisa.battle.domain.api.BattleEvent
import fortlisa.battle.domain.api.Damaged
import fortlisa.battle.domain.api.Frightened
import fortlisa.battle.domain.api.ProjectileView
import fortlisa.battle.domain.api.UnitView
import fortlisa.battle.domain.def.UnitDef
import net.minestom.server.MinecraftServer
import net.minestom.server.coordinate.Pos
import net.minestom.server.entity.Player
import net.minestom.server.instance.Instance
import net.minestom.server.timer.TaskSchedule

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
    private val viewers = mutableSetOf<Player>()

    /** The clips of each model shown so far, by model id. */
    private val clipsByModel = mutableMapOf<String, Map<String, ClipPoses>>()
    private var serverTick = 0

    /** The projectiles, as WSEE models of the same viewers: a C4 ProjectileRenderer, driven by RenderDriver. */
    val projectiles: ProjectileRenderer
        field = WseeProjectileRenderer(instance, projectileModel, viewers)

    init {
        scheduleAnimation()
    }

    /**
     * At the start of each server tick, so before the tick task calls this renderer. The next tick is scheduled first,
     * as in FortLisaServer: Minestom drops a task that throws, and every model would freeze.
     */
    private fun scheduleAnimation() {
        MinecraftServer.getSchedulerManager().buildTask {
            scheduleAnimation()
            serverTick++
            shownUnits.values.forEach { it.animate(serverTick) }
        }.delay(TaskSchedule.nextTick()).schedule()
    }

    /** WSEE bones are not auto-viewable: every player who must see the units and projectiles is registered here. */
    fun addViewer(player: Player) {
        if (!viewers.add(player)) return
        shownUnits.values.forEach { it.blockbenchModel.addViewer(player) }
        projectiles.addViewer(player)
    }

    fun removeViewer(player: Player) {
        if (!viewers.remove(player)) return
        shownUnits.values.forEach { it.blockbenchModel.removeViewer(player) }
        projectiles.removeViewer(player)
    }

    override fun spawn(unit: UnitView, def: UnitDef) {
        check(unit.id !in shownUnits) { "unit ${unit.id} is already shown" }
        val modelId = WseeModelPack.convertedModelId(def.model)
        val position = unit.position()
        val clips = clipsByModel.getOrPut(modelId) { sampleClips(modelId, instance, position) }
        val blockbenchModel = BlockbenchModel(modelId)
        blockbenchModel.init(instance, position)
        // A unit that never moves gets no later turn: its facing must not rest on the yaw WSEE gives each display
        // when it spawns it.
        blockbenchModel.globalRotation = position.yaw.toDouble()
        viewers.forEach(blockbenchModel::addViewer)
        val shownUnit = ShownUnit(unit.id, blockbenchModel, ClipPlayer(clips, blockbenchModel), def, position)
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
            is Frightened -> shown(event.unitId).startle()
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

    /** engine.md §1: y is the feet. */
    private fun UnitView.position(): Pos = Pos(x, y, z, mcYaw(yaw), 0f)
}
