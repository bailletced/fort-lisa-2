package fortlisa.apps.server.render.wsee

import fortlisa.apps.server.PROJECTILE_MODEL
import fortlisa.apps.server.ServerTestData
import fortlisa.apps.server.render.RenderDriver
import fortlisa.battle.domain.api.BattleEvent
import fortlisa.battle.domain.api.UnitView
import fortlisa.battle.domain.def.UnitDef
import net.minestom.server.coordinate.Pos
import net.minestom.server.entity.Player
import net.minestom.server.instance.Instance
import net.minestom.server.network.packet.server.ServerPacket
import net.minestom.testing.Env
import net.minestom.testing.TestConnection
import net.worldseed.multipart.events.AnimationCompleteEvent
import net.worldseed.multipart.model_bones.BoneEntity

/**
 * The setup every WSEE test repeats: the [ConvertedModels], a flat instance, a [WseeRenderer] behind the server's
 * RenderDriver for [unitTypes], and the clips that have completed, in order.
 */
internal class WseeScene(
    private val env: Env,
    val unitTypes: Map<String, UnitDef> = mapOf(SpikeUnits.TYPE to SpikeUnits.spikeSoldier),
    detailedUnits: Int = 100,
) {
    val instance: Instance
    val renderer: WseeRenderer
    val driver: RenderDriver
    val completedClips = mutableListOf<String>()
    private val players = mutableListOf<Player>()

    init {
        ConvertedModels.ensureLoaded()
        instance = env.createFlatInstance()
        renderer = WseeRenderer(instance, PROJECTILE_MODEL, detailedUnits)
        driver = RenderDriver(renderer, renderer.projectiles)
        env.process().eventHandler().addListener(AnimationCompleteEvent::class.java) { event ->
            completedClips += event.animation()
        }
    }

    /** A test player in the instance, a few blocks from the units; [watch] registers it as a viewer. */
    fun connect(watch: Boolean = true): SceneViewer {
        val connection = env.createConnection()
        val player = connection.connect(instance, Pos(0.0, SpikeUnits.FLOOR_Y + 1.0, VIEWER_Z))
        if (watch) renderer.addViewer(player)
        players += player
        return SceneViewer(connection, player)
    }

    /** One server tick: the renderer calls of [units] and [events] in C4 order, then Minestom's tick. */
    fun play(tick: Int, units: List<UnitView>, events: List<BattleEvent> = emptyList()) {
        driver.apply(ServerTestData.output(tick, units, events), unitTypes)
        tickServer()
    }

    /**
     * Minestom's tick alone: WSEE's animation tasks, entity ticks, packets to the viewers. The test players answer
     * every keep-alive, as a client would: otherwise Minestom starts kicking them after 15 s and the load changes.
     */
    fun tickServer() {
        players.forEach { it.refreshAnswerKeepAlive(true) }
        env.tick()
    }

    /** Plays [units] from [firstTick] until [clip] completes; returns the next tick. */
    fun playUntilCompleted(clip: String, firstTick: Int, units: List<UnitView>): Int {
        var tick = firstTick
        while (clip !in completedClips) {
            check(tick < firstTick + MAX_CLIP_TICKS) { "$clip has not completed after $MAX_CLIP_TICKS ticks" }
            play(tick++, units)
        }
        return tick
    }

    fun displayedBones(): List<BoneEntity> =
        instance.entities.filterIsInstance<BoneEntity>().filter { bone -> bone.name != "root" }

    fun bones(name: String): List<BoneEntity> =
        instance.entities.filterIsInstance<BoneEntity>().filter { bone -> bone.name == name }

    private companion object {
        const val VIEWER_Z = -5.0
        const val MAX_CLIP_TICKS = 100
    }
}

internal class SceneViewer(private val connection: TestConnection, val player: Player) {
    /** The packets of [type] this viewer receives while [action] runs. */
    fun <T : ServerPacket> received(type: Class<T>, action: () -> Unit): List<T> {
        val collector = connection.trackIncoming(type)
        action()
        return collector.collect()
    }
}
