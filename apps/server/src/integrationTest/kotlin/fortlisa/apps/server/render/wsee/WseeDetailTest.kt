package fortlisa.apps.server.render.wsee

import fortlisa.apps.server.render.mcYaw
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.api.UnitView
import net.minestom.server.component.DataComponents
import net.minestom.server.coordinate.Point
import net.minestom.server.coordinate.Pos
import net.minestom.server.entity.Entity
import net.minestom.server.entity.metadata.display.ItemDisplayMeta
import net.minestom.server.network.packet.server.play.EntityMetaDataPacket
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import org.junit.jupiter.api.Test
import kotlin.math.PI
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Integration/Server: which units show their full model, and which the far one (ADR 0026). */
@EnvTest
internal class WseeDetailTest {
    private val unitTypes = mapOf("footman" to SpikeUnits.unitDef("footman", attackClip = "slash"))
    private val near = SpikeUnits.view(id = 1, x = 0.5, z = 0.5).copy(type = "footman")
    private val distant = SpikeUnits.view(id = 2, x = 4.5, z = DISTANT_Z).copy(type = "footman")

    @Test
    fun `only the units nearest to a viewer show their full model, and follow the viewer`(env: Env) {
        val scene = WseeScene(env, unitTypes, detailedUnits = 1)
        val viewer = scene.connect()
        scene.play(0..CHOICE_TICKS)
        val before = listOf(near, distant).map { scene.bonesOf(it) }

        viewer.moveTo(z = DISTANT_Z)
        scene.play(CHOICE_TICKS + 1..2 * CHOICE_TICKS)

        val after = listOf(near, distant).map { scene.bonesOf(it) }
        assertTrue(before[0] > before[1], "displays of the near and the distant unit: $before")
        assertEquals(before.reversed(), after)
    }

    @Test
    fun `an army that fits in the budget shows full models at any distance`(env: Env) {
        val scene = WseeScene(env, unitTypes, detailedUnits = 2)
        scene.connect()

        scene.play(0..CHOICE_TICKS)

        assertEquals(emptySet(), scene.farModels())
        assertTrue(scene.bonesOf(distant) > 1)
    }

    @Test
    fun `a detailed unit keeps its full model until another is clearly nearer`(env: Env) {
        val scene = WseeScene(env, unitTypes, detailedUnits = 1)
        val viewer = scene.connect()
        scene.play(0..CHOICE_TICKS)

        viewer.moveTo(z = 21.5) // 21 blocks from the near unit, 19.5 from the distant one
        scene.play(CHOICE_TICKS + 1..2 * CHOICE_TICKS)
        assertEquals(1, scene.bonesOf(distant))

        viewer.moveTo(z = 26.0) // 25.5 blocks, against 15
        scene.play(2 * CHOICE_TICKS + 1..3 * CHOICE_TICKS)
        assertEquals(1, scene.bonesOf(near))
    }

    @Test
    fun `a viewer who jumps to another army changes a tenth of the models per tick`(env: Env) {
        val scene = WseeScene(env, unitTypes, detailedUnits = 20)
        val viewer = scene.connect()
        val armies = List(40) { i -> (if (i < 20) near else distant).copy(id = i, x = i % 20 + 0.5) }
        for (tick in 0..20) scene.play(tick, armies)
        viewer.moveTo(z = DISTANT_Z)

        val changes = (21..40).map { tick ->
            val before = scene.farModels()
            scene.play(tick, armies)
            (scene.farModels() - before).size
        }

        assertEquals(20, changes.sum())
        assertEquals(2, changes.max())
    }

    @Test
    fun `a model without a far version stays whole at any distance`(env: Env) {
        val riders = mapOf("dread_rider" to SpikeUnits.unitDef("dread_rider", attackClip = "blow"))
        val scene = WseeScene(env, riders, detailedUnits = 0)
        scene.connect()
        val rider = distant.copy(type = "dread_rider")
        scene.play(0, listOf(rider))
        val before = scene.displaysOf(rider)

        for (tick in 1..CHOICE_TICKS) scene.play(tick, listOf(rider))

        assertTrue(before.size > 1)
        assertEquals(before, scene.displaysOf(rider))
    }

    @Test
    fun `a walking unit that becomes detailed goes on with its step`(env: Env) {
        val scene = WseeScene(env, unitTypes, detailedUnits = 1)
        val viewer = scene.connect()
        var tick = CHOICE_TICKS
        scene.play(0..tick)

        viewer.moveTo(z = DISTANT_Z)
        tick = scene.playUntil(tick, listOf(near, distant)) { scene.bonesOf(distant) > 1 }

        val walk = sampleClips("footman.bbmodel", scene.instance, Pos.ZERO).getValue("walk")
        assertNotEquals(translations(walk.at(0)), translations(walk.looped(tick)))
        assertEquals(translations(walk.looped(tick)), scene.translationsOf(distant))
    }

    @Test
    fun `an attacking unit that is no longer detailed goes on with its blow and ends it on time`(env: Env) {
        val scene = WseeScene(env, unitTypes, detailedUnits = 1)
        val viewer = scene.connect()
        val start = CHOICE_TICKS + 1
        scene.play(0..<start)
        val attacking = near.copy(state = UnitStateKind.WINDUP, animation = "slash", animationStartTick = start)

        viewer.moveTo(z = DISTANT_Z)
        scene.play(start, listOf(attacking, distant))
        var tick = scene.playUntil(start, listOf(attacking, distant)) { scene.bonesOf(near) == 1 }

        assertTrue(tick - start in 2..<SLASH_TICKS - 1, "changed ${tick - start} ticks after the start")
        assertEquals("fortlisa:footman_far/slash/${(tick - start) / 2}", scene.pageOf(near))
        assertEquals(setOf(viewer.player), scene.displaysOf(near).single().viewers)
        while (tick < start + SLASH_TICKS - 1) scene.play(++tick, listOf(attacking, distant))
        assertContains(scene.pageOf(near), "/slash/")
        repeat(2) { scene.play(++tick, listOf(attacking, distant)) } // from afar, one tick in two is drawn
        assertContains(scene.pageOf(near), "/idle/")
    }

    @Test
    fun `a dead unit whose clip is over keeps its last pose in its other model`(env: Env) {
        val scene = WseeScene(env, unitTypes, detailedUnits = 1)
        val viewer = scene.connect()
        val dying = distant.copy(state = UnitStateKind.DEAD, hp = 0.0, animation = "death", animationStartTick = 1)
        scene.play(0, listOf(near, distant))
        for (tick in 1..DEATH_TICKS) scene.play(tick, listOf(near, dying))

        viewer.moveTo(z = DISTANT_Z)
        for (tick in DEATH_TICKS + 1..DEATH_TICKS + CHOICE_TICKS) scene.play(tick, listOf(near, dying))

        val death = sampleClips("footman.bbmodel", scene.instance, Pos.ZERO).getValue("death")
        val lastPose = death.at(death.lengthTicks)
        assertEquals(translations(lastPose), scene.translationsOf(distant))
    }

    @Test
    fun `a dead far unit rests on the last page of its clip`(env: Env) {
        val scene = WseeScene(env, unitTypes, detailedUnits = 0)
        scene.connect()
        val dying = distant.copy(state = UnitStateKind.DEAD, hp = 0.0, animation = "death", animationStartTick = 1)
        scene.play(0, listOf(distant))

        for (tick in 1..DEATH_TICKS) scene.play(tick, listOf(dying))

        assertEquals("fortlisa:footman_far/death/15", scene.pageOf(distant)) // 30 ticks, 2 per page
    }

    @Test
    fun `a unit that is no longer detailed while its walk fades in goes on with it`(env: Env) {
        val scene = WseeScene(env, unitTypes, detailedUnits = 1)
        val viewer = scene.connect()
        val resting = near.copy(state = UnitStateKind.IDLE, animation = "idle")
        for (tick in 0..CHOICE_TICKS) scene.play(tick, listOf(resting, distant))
        viewer.moveTo(z = DISTANT_Z) // the next choice comes at tick 19, and unit 1 changes at tick 20
        for (tick in CHOICE_TICKS + 1..18) scene.play(tick, listOf(resting, distant))

        scene.play(19, listOf(near, distant))
        assertTrue(scene.bonesOf(near) > 1)
        scene.play(20, listOf(near, distant))

        assertEquals("fortlisa:footman_far/walk/0", scene.pageOf(near))
    }

    @Test
    fun `a new battle details its units again`(env: Env) {
        val scene = WseeScene(env, unitTypes, detailedUnits = 1)
        scene.play(0, listOf(near))

        scene.driver.reset()
        scene.play(0, listOf(near))

        assertTrue(scene.bonesOf(near) > 1)
    }

    @Test
    fun `the room of a unit that is gone goes to the next one`(env: Env) {
        val scene = WseeScene(env, unitTypes, detailedUnits = 1)
        scene.play(0, listOf(near))

        scene.renderer.despawn(near.id)
        scene.renderer.spawn(distant, unitTypes.getValue("footman"))

        assertTrue(scene.bonesOf(distant) > 1)
    }

    @Test
    fun `the unit nearest to any of the viewers is detailed`(env: Env) {
        val scene = WseeScene(env, unitTypes, detailedUnits = 1)
        scene.connect() // 5.5 blocks from the near unit
        scene.connect().moveTo(z = DISTANT_Z) // 4.6 blocks from the distant one, 40 from the near one

        scene.play(0..CHOICE_TICKS)

        assertEquals(1, scene.bonesOf(near))
        assertTrue(scene.bonesOf(distant) > 1)
    }

    @Test
    fun `a far unit is one entity, which turns a page every other tick`(env: Env) {
        val scene = WseeScene(env, unitTypes, detailedUnits = 0)
        val viewer = scene.connect()
        val walking = distant.copy(animation = "walk")
        for (tick in 0..<WALK_TICKS) scene.play(tick, listOf(walking))

        val packets = viewer.received(EntityMetaDataPacket::class.java) {
            for (tick in WALK_TICKS..<2 * WALK_TICKS) scene.play(tick, listOf(walking))
        }

        assertEquals(1, scene.displaysOf(distant).size)
        assertEquals(WALK_TICKS / 2, packets.size)
    }

    @Test
    fun `a far unit moves and turns with its unit`(env: Env) {
        val scene = WseeScene(env, unitTypes, detailedUnits = 0)
        scene.connect()
        scene.play(0, listOf(distant))

        scene.play(1, listOf(distant.copy(z = distant.z + 1.0, yaw = PI)))
        val moved = scene.displaysOf(distant).single().position
        val turning = distant.copy(z = distant.z + 1.0, yaw = PI / 2)
        for (tick in 2..3) scene.play(tick, listOf(turning)) // from afar, a turn alone waits for one tick in two
        val turned = scene.displaysOf(distant).single().position

        assertEquals(distant.z + 1.0, moved.z)
        assertEquals(Pos.fixYaw(mcYaw(PI) + HALF_TURN), moved.yaw)
        assertEquals(Pos.fixYaw(mcYaw(PI / 2) + HALF_TURN), turned.yaw)
    }

    @Test
    fun `a far unit that turns for a single step faces its way again`(env: Env) {
        val scene = WseeScene(env, unitTypes, detailedUnits = 0)
        scene.connect()
        val walking = listOf(distant, distant.copy(id = 3, x = 6.5)) // one is drawn on even ticks, one on odd ones
        for (tick in 0..3) scene.play(tick, walking)

        scene.play(4, walking.map { it.copy(z = it.z + 0.2, yaw = PI / 2) })
        for (tick in 5..8) scene.play(tick, walking.map { it.copy(z = it.z + 0.2) })

        val yaws = walking.map { scene.displaysOf(it).single().position.yaw }
        assertEquals(List(2) { Pos.fixYaw(mcYaw(distant.yaw) + HALF_TURN) }, yaws)
    }

    @Test
    fun `every display of a unit has a box, without which a client draws it behind the camera`(env: Env) {
        val scene = WseeScene(env, unitTypes, detailedUnits = 1)
        scene.connect()
        scene.play(0, listOf(near, distant))

        val displays = buildList {
            addAll(scene.displaysOf(near))
            addAll(scene.displaysOf(distant))
            addAll(scene.bones("root"))
        }
        val boxes = displays.map { it.entityMeta as ItemDisplayMeta }

        assertTrue(boxes.all { it.width > 0 && it.height > 0 })
    }

    @Test
    fun `a far model whose clips last otherwise is refused, by name`() {
        fun look(name: String, lengthTicks: Int) = ModelLook(
            name,
            clips = mapOf("walk" to ClipPoses("walk", List(lengthTicks + 1) { BonesPose(emptyList()) })),
            createModel = { error("never shown") },
        )

        val refusal = assertFailsWith<IllegalStateException> {
            UnitLooks(full = look("ogre", lengthTicks = 12), far = look("ogre_far", lengthTicks = 10))
        }

        assertContains(refusal.message.orEmpty(), "ogre_far")
    }

    private fun WseeScene.play(ticks: IntRange) = ticks.forEach { play(it, listOf(near, distant)) }

    /** Plays [units] after [tick] until [done]; returns the last tick played. */
    private fun WseeScene.playUntil(tick: Int, units: List<UnitView>, done: () -> Boolean): Int {
        var last = tick
        while (!done()) {
            check(last < tick + 2 * CHOICE_TICKS) { "no change after ${last - tick} ticks" }
            play(++last, units)
        }
        return last
    }

    private fun SceneViewer.moveTo(z: Double) = player.teleport(Pos(0.0, SpikeUnits.FLOOR_Y + 1.0, z)).join()

    private fun translations(pose: Pose): Set<Point> = (pose as BonesPose).bones.map { it.translation }.toSet()

    private fun WseeScene.translationsOf(unit: UnitView): Set<Point> =
        displaysOf(unit).map { (it.entityMeta as ItemDisplayMeta).translation }.toSet()

    /** The item model of the page a far [unit] shows. */
    private fun WseeScene.pageOf(unit: UnitView): String {
        val item = (displaysOf(unit).single().entityMeta as ItemDisplayMeta).itemStack
        return checkNotNull(item.get(DataComponents.ITEM_MODEL))
    }

    private fun WseeScene.bonesOf(unit: UnitView): Int = displaysOf(unit).size

    private fun WseeScene.displaysOf(unit: UnitView): Set<Entity> = buildSet {
        addAll(displayedBones())
        addAll(farModels())
        removeIf { it.position.x != unit.x }
    }

    private fun WseeScene.farModels(): Set<PageModel> = instance.entities.filterIsInstance<PageModel>().toSet()

    private companion object {
        const val DISTANT_Z = 40.5

        /** The renderer chooses again within 10 ticks, then changes unit 1 a tick later, unit 2 the tick after. */
        const val CHOICE_TICKS = 12

        /** Longer than the death of the footman. */
        const val DEATH_TICKS = 35

        /** One turn of the walk of the footman. */
        const val WALK_TICKS = 12

        /** The attack of the footman, windup and recovery. */
        const val SLASH_TICKS = 14
        const val HALF_TURN = 180f
    }
}
