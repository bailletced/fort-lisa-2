package fortlisa.apps.server.render.wsee

import fortlisa.battle.domain.api.BattleEvent
import fortlisa.battle.domain.api.UnitView
import net.minestom.server.coordinate.Pos
import net.minestom.server.entity.Player
import net.minestom.server.instance.Instance
import net.minestom.server.network.packet.server.ServerPacket
import net.minestom.testing.Env
import net.minestom.testing.TestConnection
import net.worldseed.multipart.events.AnimationCompleteEvent
import net.worldseed.multipart.model_bones.BoneEntity
import java.nio.file.Path

/**
 * The setup every WSEE test repeats: the spike model converted into [packDir], a flat instance, a [WseeRenderer]
 * behind the C4 test driver, and the clips that have completed, in order.
 */
internal class WseeScene(private val env: Env, packDir: Path) {
    val instance: Instance
    val renderer: WseeRenderer
    val driver: SpikeRenderDriver
    val completedClips = mutableListOf<String>()

    init {
        WseeModelPack.load(SpikeUnits.bbmodelDir, packDir)
        instance = env.createFlatInstance()
        renderer = WseeRenderer(instance)
        driver = SpikeRenderDriver(renderer, mapOf(SpikeUnits.TYPE to SpikeUnits.spikeSoldier))
        env.process().eventHandler().addListener(AnimationCompleteEvent::class.java) { event ->
            completedClips += event.animation()
        }
    }

    /** A test player in the instance, a few blocks from the units; [watch] registers it as a viewer. */
    fun connect(watch: Boolean = true): SceneViewer {
        val connection = env.createConnection()
        val player = connection.connect(instance, Pos(0.0, SpikeUnits.FLOOR_Y + 1.0, VIEWER_Z))
        if (watch) renderer.addViewer(player)
        return SceneViewer(connection, player)
    }

    /** One server tick: the renderer calls of [units] and [events] in C4 order, then Minestom's tick. */
    fun play(tick: Int, units: List<UnitView>, events: List<BattleEvent> = emptyList()) {
        driver.apply(SpikeUnits.output(tick, units, events))
        tickServer()
    }

    /** Minestom's tick alone: WSEE's animation tasks, entity ticks, packets to the viewers. */
    fun tickServer() = env.tick()

    /** Plays [units] from [firstTick] until [clip] completes; returns the next tick. */
    fun playUntilCompleted(clip: String, firstTick: Int, units: List<UnitView>): Int {
        var tick = firstTick
        while (clip !in completedClips) {
            check(tick < firstTick + MAX_CLIP_TICKS) { "$clip has not completed after $MAX_CLIP_TICKS ticks" }
            play(tick++, units)
        }
        return tick
    }

    fun bones(name: String): List<BoneEntity> =
        instance.entities.filterIsInstance<BoneEntity>().filter { bone -> bone.name == name }

    private companion object {
        const val VIEWER_Z = -5.0
        const val MAX_CLIP_TICKS = 100
    }
}

internal class SceneViewer(val connection: TestConnection, val player: Player) {
    /** The packets of [type] this viewer receives while [action] runs. */
    fun <T : ServerPacket> received(type: Class<T>, action: () -> Unit): List<T> {
        val collector = connection.trackIncoming(type)
        action()
        return collector.collect()
    }
}
