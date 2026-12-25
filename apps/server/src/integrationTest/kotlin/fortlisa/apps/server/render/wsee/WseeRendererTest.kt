package fortlisa.apps.server.render.wsee

import fortlisa.apps.server.render.CLIENT_DELAY_TICKS
import fortlisa.battle.domain.api.BattleEvent
import fortlisa.battle.domain.api.BehaviorKind
import fortlisa.battle.domain.api.DamageType
import fortlisa.battle.domain.api.Damaged
import fortlisa.battle.domain.api.Frightened
import fortlisa.battle.domain.api.ProjectileView
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.api.UnitTag
import fortlisa.battle.domain.api.UnitView
import fortlisa.battle.domain.def.ChargeParams
import fortlisa.battle.domain.def.KnockbackDef
import fortlisa.battle.domain.def.UnitDef
import net.minestom.server.coordinate.Pos
import net.minestom.server.coordinate.Vec
import net.minestom.server.entity.EntityType
import net.minestom.server.entity.Metadata
import net.minestom.server.entity.MetadataDef
import net.minestom.server.entity.metadata.display.ItemDisplayMeta
import net.minestom.server.network.packet.server.ServerPacket
import net.minestom.server.network.packet.server.play.EntityHeadLookPacket
import net.minestom.server.network.packet.server.play.EntityMetaDataPacket
import net.minestom.server.network.packet.server.play.EntityPositionAndRotationPacket
import net.minestom.server.network.packet.server.play.EntityPositionPacket
import net.minestom.server.network.packet.server.play.EntityRotationPacket
import net.minestom.server.network.packet.server.play.EntityTeleportPacket
import net.minestom.server.network.packet.server.play.SetPassengersPacket
import net.minestom.server.network.packet.server.play.SpawnEntityPacket
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import net.worldseed.multipart.model_bones.BoneEntity
import org.junit.jupiter.api.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Integration/Server: the spike model driven through C4 (stream G deliverable, ADR 0015). */
@EnvTest
internal class WseeRendererTest {
    private val walker = SpikeUnits.view(id = 1, x = 0.5, z = 0.5)

    @Test
    fun `a spawned unit shows one entity per bone of its model, plus the root`(env: Env) {
        val scene = WseeScene(env)

        scene.play(0, listOf(walker))

        assertEquals(SpikeUnits.BONES + 1, scene.instance.entities.size)
    }

    @Test
    fun `a walking unit sends bone transforms to its viewers on every tick`(env: Env) {
        val scene = WseeScene(env)
        val viewer = scene.connect()
        for (tick in 0..BLEND_IN_TICKS) scene.play(tick, listOf(walker))

        val packetsPerTick = (BLEND_IN_TICKS + 1..BLEND_IN_TICKS + WALK_CYCLES_TICKS).map { tick ->
            viewer.received(EntityMetaDataPacket::class.java) {
                scene.play(tick, listOf(walker.copy(x = 0.5 + tick * 0.1)))
            }.size
        }

        // The walk cycle rotates the four limbs: their display transforms change on every tick.
        assertTrue(packetsPerTick.all { it >= 4 }, "bone metadata packets per tick: $packetsPerTick")
    }

    @Test
    fun `seen from afar only, a walking unit sends its bones every other tick, each at its turn`(env: Env) {
        val scene = WseeScene(env)
        val viewer = scene.connect()
        viewer.player.teleport(Pos(0.0, SpikeUnits.FLOOR_Y + 1.0, FAR_Z)).join()
        val walkers = listOf(walker, walker.copy(id = 2, x = 4.5))
        for (tick in 0..BLEND_IN_TICKS) scene.play(tick, walkers)
        val bonesOf = walkers.map { unit ->
            scene.displayedBones().filter { it.position.x == unit.x }.map { it.entityId }.toSet()
        }

        val drawnPerTick = (1..6).map { tick ->
            val drawn = viewer.received(EntityMetaDataPacket::class.java) { scene.play(BLEND_IN_TICKS + tick, walkers) }
                .map { it.entityId }
            bonesOf.map { bones -> drawn.any { it in bones } }
        }

        assertTrue(drawnPerTick.all { (first, second) -> first != second }, "$drawnPerTick")
        assertEquals(listOf(3, 3), listOf(drawnPerTick.count { it[0] }, drawnPerTick.count { it[1] }))
    }

    @Test
    fun `seen from afar only, a unit still turns, once`(env: Env) {
        val scene = WseeScene(env)
        val viewer = scene.connect()
        viewer.player.teleport(Pos(0.0, SpikeUnits.FLOOR_Y + 1.0, FAR_Z)).join()
        scene.play(0, listOf(walker))

        val turns = viewer.received(EntityRotationPacket::class.java) {
            for (tick in 1..4) scene.play(tick, listOf(walker.copy(yaw = 0.3)))
        }

        assertEquals(List(SpikeUnits.BONES) { boneYaw(0.3) }, turns.map { it.yaw })
    }

    @Test
    fun `a turn too small for a client to show sends nothing, until the turns add up to a visible one`(env: Env) {
        val scene = WseeScene(env)
        val viewer = scene.connect()
        val facing = walker.copy(state = UnitStateKind.IDLE, animation = "idle", yaw = 0.001)
        scene.play(0, listOf(facing))

        // A client knows 256 yaws, 0.0245 rad apart: this turns by 0.02 rad, then by 0.03 rad.
        val tooSmall = viewer.received(EntityRotationPacket::class.java) {
            scene.play(1, listOf(facing.copy(yaw = 0.021)))
        }
        val visible = viewer.received(EntityRotationPacket::class.java) {
            scene.play(2, listOf(facing.copy(yaw = 0.031)))
        }

        assertEquals(emptyList(), tooSmall)
        assertEquals(List(SpikeUnits.BONES) { boneYaw(0.031) }, visible.map { it.yaw })
    }

    @Test
    fun `an update moves the root to the unit position and turns every bone to its yaw`(env: Env) {
        val scene = WseeScene(env)
        val viewer = scene.connect()
        scene.play(0, listOf(walker))

        val turns = viewer.received(EntityRotationPacket::class.java) {
            scene.play(1, listOf(walker.copy(x = 3.25, z = 1.5, yaw = 0.3)))
        }

        // engine.md §1: mcYaw = toDegrees(yaw) − 90. WSEE leaves the root's yaw at 0 and turns each bone instead; a
        // Blockbench model looks along −Z, a Minecraft one along +Z, hence the extra half-turn.
        assertEquals(listOf(Pos(3.25, SpikeUnits.FLOOR_Y + 1.0, 1.5)), scene.bones("root").map { it.position })
        assertEquals(List(SpikeUnits.BONES) { boneYaw(0.3) }, turns.map { it.yaw })
    }

    @Test
    fun `a unit that starts walking glides from its rest to the walk over 3 ticks`(env: Env) {
        val scene = WseeScene(env)
        val viewer = scene.connect()
        val still = walker.copy(state = UnitStateKind.IDLE, animation = "idle")
        val walking = listOf(walker.copy(animationStartTick = 5))
        for (tick in 0..4) scene.play(tick, listOf(still))
        val leg = scene.bones("leg_left").single().entityId
        fun legSwingOf(tick: Int) = viewer.received(EntityMetaDataPacket::class.java) { scene.play(tick, walking) }
            .singleOrNull { it.entityId == leg }?.let { abs(rotationIn(it).first()) } ?: 0f

        val fading = (5..7).map(::legSwingOf)
        val faded = legSwingOf(8)
        // The same ticks of the walk, two whole cycles later, without the fade.
        for (tick in 9 until 5 + 2 * WALK_CYCLE_TICKS) scene.play(tick, walking)
        val walkingAlone = (0..3).map { legSwingOf(5 + 2 * WALK_CYCLE_TICKS + it) }

        assertEquals(0f, fading[0], "the first pose is the one the unit rested in")
        assertTrue(fading[1] > 0f && fading[1] < walkingAlone[1], "$fading, then $walkingAlone")
        assertTrue(fading[2] > fading[1] && fading[2] < walkingAlone[2], "$fading, then $walkingAlone")
        assertEquals(walkingAlone[3], faded)
    }

    @Test
    fun `a viewer who joins late sees the current pose and yaw`(env: Env) {
        // The rings of its wave grow: a clip that changes the scale of bones, not only their place and rotation.
        val scene = WseeScene(env, mapOf("dread_rider" to SpikeUnits.unitDef("dread_rider", attackClip = "terror")))
        val early = scene.connect()
        val rider = walker.copy(type = "dread_rider", state = UnitStateKind.WINDUP, animation = "terror")
        val shown = mutableMapOf<Int, Map<Int, Metadata.Entry<*>>>()
        early.received(EntityMetaDataPacket::class.java) {
            scene.play(0, listOf(rider))
            for (tick in 1..LATE_TICKS) scene.play(tick, listOf(rider.copy(yaw = 0.3)))
        }.forEach { shown[it.entityId] = shown[it.entityId].orEmpty() + it.entries() }
        val late = scene.connect(watch = false)

        val packets = late.received(ServerPacket::class.java) { scene.renderer.addViewer(late.player) }

        val bones = scene.displayedBones().map { it.entityId }
        val spawns = packets.filterIsInstance<SpawnEntityPacket>().filter { it.entityId in bones }
        val poses = packets.filterIsInstance<EntityMetaDataPacket>().associate { it.entityId to poseIn(it.entries()) }
        assertEquals(List(bones.size) { boneYaw(0.3) }, spawns.map { it.position.yaw })
        assertEquals(bones.associateWith { poseIn(shown.getValue(it)) }, poses.filterKeys { it in bones })
        assertTrue(poses.values.map { it.first() }.distinct().size > 1, "no bone grows: the scale is not tested")
    }

    @Test
    fun `a unit spawned facing pi shows every bone turned to its yaw`(env: Env) {
        val scene = WseeScene(env)

        scene.play(0, listOf(walker.copy(state = UnitStateKind.IDLE, animation = "idle", yaw = PI)))

        assertEquals(List(SpikeUnits.BONES) { boneYaw(PI) }, scene.displayedBones().map { it.position.yaw })
    }

    @Test
    fun `a unit walking straight turns no bone after its first tick`(env: Env) {
        val scene = WseeScene(env)
        val viewer = scene.connect()
        scene.play(0, listOf(walker))

        val rotations = viewer.received(EntityRotationPacket::class.java) {
            for (tick in 1..5) scene.play(tick, listOf(walker.copy(x = 0.5 + tick * 0.2)))
        }

        assertEquals(emptyList(), rotations)
    }

    @Test
    fun `a unit standing still sends no position, rotation or head-look packet`(env: Env) {
        val scene = WseeScene(env)
        val viewer = scene.connect()
        val idle = walker.copy(state = UnitStateKind.IDLE, animation = "idle", yaw = 1.0)
        scene.play(0, listOf(idle))

        val packets = viewer.received(ServerPacket::class.java) { for (tick in 1..5) scene.play(tick, listOf(idle)) }

        val moves = packets.filter {
            it is EntityPositionPacket || it is EntityPositionAndRotationPacket || it is EntityTeleportPacket ||
                it is EntityRotationPacket || it is EntityHeadLookPacket
        }
        assertEquals(emptyList(), moves)
    }

    @Test
    fun `the attack clip starts with the windup and plays to its end`(env: Env) {
        val scene = WseeScene(env)
        scene.play(0, listOf(walker))

        val windup = walker.copy(state = UnitStateKind.WINDUP, animation = "slash", animationStartTick = 1)
        for (tick in 1..SpikeUnits.SLASH_TICKS + 2) scene.play(tick, listOf(windup))

        assertEquals(listOf("slash"), scene.completedClips)
    }

    @Test
    fun `the same clip with a new start tick plays again from its start`(env: Env) {
        val scene = WseeScene(env)
        val first = walker.copy(state = UnitStateKind.WINDUP, animation = "slash", animationStartTick = 0)
        val second = first.copy(animationStartTick = 5)

        for (tick in 0..4) scene.play(tick, listOf(first))
        for (tick in 5..SpikeUnits.SLASH_TICKS + 2) scene.play(tick, listOf(second))
        val completedBeforeTheFirstEnd = scene.completedClips.toList()
        for (tick in SpikeUnits.SLASH_TICKS + 3..SpikeUnits.SLASH_TICKS + 7) scene.play(tick, listOf(second))

        // Without the restart, `slash` would have completed by tick 17; restarted at tick 5, it ends near tick 20.
        assertEquals(emptyList(), completedBeforeTheFirstEnd)
        assertEquals(listOf("slash"), scene.completedClips)
    }

    @Test
    fun `a damaged unit plays its hit clip`(env: Env) {
        val scene = WseeScene(env)
        val idle = walker.copy(state = UnitStateKind.IDLE, animation = "idle")
        scene.play(0, listOf(idle))

        scene.play(1, listOf(idle), listOf(damaged(targetId = 1)))
        for (tick in 2..SpikeUnits.HIT_TICKS + 3) scene.play(tick, listOf(idle))

        assertEquals(listOf("hit"), scene.completedClips)
    }

    @Test
    fun `a hit during an attack falls back to idle, not to the walk cycle`(env: Env) {
        val scene = WseeScene(env)
        val viewer = scene.connect()
        for (tick in 0..3) scene.play(tick, listOf(walker.copy(animationStartTick = 0)))
        val windup = walker.copy(state = UnitStateKind.WINDUP, animation = "slash", animationStartTick = 4)
        scene.play(4, listOf(windup))
        scene.play(5, listOf(windup), listOf(damaged(targetId = 1)))
        var tick = scene.playUntilCompleted("hit", firstTick = 6, listOf(windup))

        val legIds = (scene.bones("leg_left") + scene.bones("leg_right")).map { it.entityId }.toSet()
        val bodyIds = scene.bones("body").map { it.entityId }.toSet()
        val packets = viewer.received(EntityMetaDataPacket::class.java) {
            repeat(times = 5) { scene.play(tick++, listOf(windup)) }
        }

        // Only `walk` moves the legs, and only `idle` moves the body alone: once `hit` hands back to the loop, the
        // body keeps breathing and the legs stay still.
        assertEquals(emptyList(), packets.filter { it.entityId in legIds })
        assertTrue(packets.any { it.entityId in bodyIds }, "no body transform: idle did not resume")
    }

    @Test
    fun `once death completes the unit keeps its last pose, without walking again`(env: Env) {
        val scene = WseeScene(env)
        val viewer = scene.connect()
        for (tick in 0..3) scene.play(tick, listOf(walker))
        val dead = walker.copy(state = UnitStateKind.DEAD, animation = "death", animationStartTick = 4)
        var tick = scene.playUntilCompleted("death", firstTick = 4, listOf(dead))

        val packets = viewer.received(EntityMetaDataPacket::class.java) {
            repeat(times = 5) { scene.play(tick++, listOf(dead)) }
        }

        // No transform at all: the client keeps the last frame drawn, and no loop takes over.
        assertEquals(emptyList(), packets)
    }

    @Test
    fun `a viewer added after the spawn receives every model`(env: Env) {
        val scene = WseeScene(env)
        scene.play(0, listOf(walker, SpikeUnits.view(id = 2, x = 3.5, z = 0.5)))
        val viewer = scene.connect(watch = false)

        val spawns = viewer.received(SpawnEntityPacket::class.java) { scene.renderer.addViewer(viewer.player) }

        assertEquals(2 * (SpikeUnits.BONES + 1), spawns.size)
    }

    @Test
    fun `a removed viewer receives no more bone transforms`(env: Env) {
        val scene = WseeScene(env)
        val viewer = scene.connect()
        scene.play(0, listOf(walker))

        scene.renderer.removeViewer(viewer.player)
        val packets = viewer.received(EntityMetaDataPacket::class.java) {
            for (tick in 1..5) scene.play(tick, listOf(walker.copy(x = 0.5 + tick * 0.2)))
        }

        assertEquals(emptyList(), packets)
    }

    @Test
    fun `a viewer receives displays only, no armor stand, and the root carries every bone`(env: Env) {
        val scene = WseeScene(env)
        val viewer = scene.connect(watch = false)
        scene.play(0, listOf(walker))

        lateinit var spawns: List<SpawnEntityPacket>
        val mount = viewer.received(SetPassengersPacket::class.java) {
            spawns = viewer.received(SpawnEntityPacket::class.java) { scene.renderer.addViewer(viewer.player) }
        }.single()

        assertEquals(setOf(EntityType.ITEM_DISPLAY), spawns.map { it.type }.toSet())
        assertEquals(spawns.map { it.entityId }.toSet() - mount.vehicleEntityId, mount.passengersId.toSet())
    }

    @Test
    fun `the root glides to each new position over the delay of the client`(env: Env) {
        val scene = WseeScene(env)
        scene.play(0, listOf(walker))

        val meta = scene.bones("root").single().entityMeta as ItemDisplayMeta

        assertEquals(CLIENT_DELAY_TICKS, meta.posRotInterpolationDuration)
    }

    @Test
    fun `a damage on a unit that is not shown fails loudly`(env: Env) {
        val scene = WseeScene(env)
        scene.play(0, listOf(walker))

        assertFailsWith<IllegalStateException> { scene.renderer.onEvent(damaged(targetId = 2)) }
    }

    @Test
    fun `despawning a unit that is not shown fails loudly`(env: Env) {
        val scene = WseeScene(env)

        assertFailsWith<IllegalStateException> { scene.renderer.despawn(1) }
    }

    @Test
    fun `spawning a unit that is already shown fails loudly`(env: Env) {
        val scene = WseeScene(env)
        scene.renderer.spawn(walker, SpikeUnits.spikeSoldier)

        assertFailsWith<IllegalStateException> { scene.renderer.spawn(walker, SpikeUnits.spikeSoldier) }
    }

    @Test
    fun `the unit models convert, spawn one entity per displayed bone and play their clips`(env: Env) {
        // Each attack clip, from data/units; a `root` group holds every model's bones.
        val attackClips = mapOf(
            "archer" to "shoot",
            "crow" to "swoop",
            "dread_rider" to "blow",
            "footman" to "slash",
            "harpy" to "swoop",
            "pikeman" to "thrust",
            "troll" to "smash",
        )
        val unitTypes = attackClips.mapValues { (model, clip) ->
            SpikeUnits.unitDef(model, clip, flies = clip == "swoop")
        }
        val scene = WseeScene(env, unitTypes = unitTypes)
        val units = attackClips.keys.mapIndexed { index, model ->
            SpikeUnits.view(id = index + 1, x = index * 4.0, z = 0.5)
                .copy(type = model, animation = unitTypes.getValue(model).animations.move)
        }
        scene.play(0, units)
        val entitiesByModel = scene.instance.entities.filterIsInstance<BoneEntity>()
            .groupingBy { it.model.id.removeSuffix(".bbmodel") }.eachCount()

        val attacks = units.map { it.copy(state = UnitStateKind.WINDUP, animation = attackClips.getValue(it.type)) }
        for (tick in 1..MAX_ATTACK_TICKS) scene.play(tick, attacks)

        // Bones holding cubes get a display, plus an empty one per bone without a parent: `root`, which holds no
        // cube, and the two rings of the dread rider's wave.
        val expected = mapOf(
            "archer" to 21 + 1,
            "crow" to 11 + 1,
            "dread_rider" to 42 + 3,
            "footman" to 18 + 1,
            "harpy" to 11 + 1,
            "pikeman" to 17 + 1,
            "troll" to 19 + 1,
        )
        assertEquals(expected, entitiesByModel.toSortedMap())
        assertEquals(attackClips.values.sorted(), scene.completedClips.sorted())
    }

    @Test
    fun `fright cuts an attack short and starts the flee loop`(env: Env) {
        val scene = WseeScene(env, mapOf("footman" to SpikeUnits.unitDef("footman", attackClip = "slash")))
        val viewer = scene.connect()
        val windup = walker.copy(type = "footman", state = UnitStateKind.WINDUP, animation = "slash")
        scene.play(0, listOf(windup))
        val fleeing = windup.copy(
            state = UnitStateKind.MOVING,
            behavior = BehaviorKind.FLEE,
            animation = "flee",
            animationStartTick = 1,
        )
        scene.play(1, listOf(fleeing), listOf(Frightened(unitId = 1, sourceId = 9, ticks = 80)))
        val next = scene.playUntilCompleted("hit", firstTick = 2, listOf(fleeing))

        // The right foot stays planted during the whole slash, which would last until tick 14.
        val foot = scene.bones("foot_right").single().entityId
        val moves = viewer.received(EntityMetaDataPacket::class.java) {
            for (tick in next..next + 2) scene.play(tick, listOf(fleeing))
        }.count { it.entityId == foot }

        assertTrue(next + 2 < SLASH_END_TICK, "checked too late, at tick $next")
        assertTrue(moves > 0, "the right foot does not run")
    }

    @Test
    fun `a wound does not interrupt the attack of a large unit`(env: Env) {
        val troll = SpikeUnits.unitDef("troll", attackClip = "smash").copy(tags = setOf(UnitTag.LARGE))
        val scene = WseeScene(env, mapOf("troll" to troll))
        val windup = walker.copy(type = "troll", state = UnitStateKind.WINDUP, animation = "smash")
        scene.play(0, listOf(windup))
        scene.play(1, listOf(windup), listOf(damaged(targetId = 1)))

        scene.playUntilCompleted("smash", firstTick = 2, listOf(windup))

        assertEquals(listOf("smash"), scene.completedClips)
    }

    @Test
    fun `a wound does not interrupt the halt of a large unit's charge`(env: Env) {
        val scene = WseeScene(env, mapOf("dread_rider" to chargingRider()))
        val halting = walker.copy(type = "dread_rider", state = UnitStateKind.RECOVER, animation = "halt")
        scene.play(0, listOf(halting))
        scene.play(1, listOf(halting), listOf(damaged(targetId = 1)))
        scene.playUntilCompleted("halt", firstTick = 2, listOf(halting))

        assertEquals(listOf("halt"), scene.completedClips)
    }

    @Test
    fun `a unit keeps climbing or swimming until told otherwise, even wounded`(env: Env) {
        val footman = SpikeUnits.unitDef("footman", attackClip = "slash")
        val climber = footman.copy(animations = footman.animations.copy(climb = "climb", swim = "swim"))
        for (clip in listOf("climb", "swim")) {
            val scene = WseeScene(env, mapOf("footman" to climber))
            val moving = walker.copy(type = "footman", animation = clip)

            for (tick in 0..TWO_SWIMS_TICKS) scene.play(tick, listOf(moving), listOf(damaged(targetId = 1)))

            assertEquals(emptyList(), scene.completedClips) // neither the clip nor `hit` was played once
        }
    }

    @Test
    fun `a unit wounded on the move keeps moving its legs`(env: Env) {
        val scene = WseeScene(env, mapOf("dread_rider" to chargingRider()))
        val viewer = scene.connect()
        val walking = walker.copy(type = "dread_rider")
        for (tick in 0..SETTLING_TICKS) scene.play(tick, listOf(walking))

        val moves = hoofMoves(scene, viewer, firstTick = SETTLING_TICKS + 1, walking, listOf(damaged(targetId = 1)))

        assertTrue(moves >= MIN_HOOF_MOVES, "the hoof moved in $moves ticks")
        repeat(HOOF_TICKS) { scene.play(SETTLING_TICKS + HOOF_TICKS + 1 + it, listOf(walking)) }
        assertEquals(emptyList(), scene.completedClips) // no `hit`
    }

    @Test
    fun `a unit wounded in the tick of its first step walks like an unhurt one`(env: Env) {
        val scene = WseeScene(env, mapOf("dread_rider" to chargingRider()))
        val viewer = scene.connect() // unseen, the two riders would be drawn at different ticks
        val resting = walker.copy(type = "dread_rider", state = UnitStateKind.IDLE, animation = "idle")
        for (tick in 0..SETTLING_TICKS) scene.play(tick, listOf(resting, resting.copy(id = 2)))
        val walkTick = SETTLING_TICKS + 1
        val walking = walker.copy(type = "dread_rider", animationStartTick = walkTick)
        val riders = listOf(walking, walking.copy(id = 2))

        // `hit`, which also moves the hooves, would still play at the last of these ticks.
        scene.play(walkTick, riders, listOf(damaged(targetId = 1)))
        for (tick in walkTick + 1 until walkTick + BLEND_IN_TICKS) scene.play(tick, riders)
        val lastTick = viewer.received(EntityMetaDataPacket::class.java) {
            scene.play(walkTick + BLEND_IN_TICKS, riders)
        }

        val (wounded, unhurt) = scene.bones("fore_hoof_right").map { hoof ->
            rotationIn(lastTick.single { it.entityId == hoof.entityId })
        }
        assertEquals(unhurt, wounded)
    }

    @Test
    fun `a wound does not interrupt the flight of a unit`(env: Env) {
        val scene = WseeScene(env, mapOf("dread_rider" to chargingRider()))
        val fleeing = walker.copy(
            type = "dread_rider",
            state = UnitStateKind.MOVING,
            behavior = BehaviorKind.FLEE,
            animation = "flee",
        )
        for (tick in 0..SETTLING_TICKS) scene.play(tick, listOf(fleeing))

        scene.play(SETTLING_TICKS + 1, listOf(fleeing), listOf(damaged(targetId = 1)))
        repeat(2 * HOOF_TICKS) { scene.play(SETTLING_TICKS + 2 + it, listOf(fleeing)) }

        assertEquals(emptyList(), scene.completedClips) // no `hit`
    }

    @Test
    fun `every charge of a unit gallops, not only the first`(env: Env) {
        val scene = WseeScene(env, mapOf("dread_rider" to chargingRider()))
        val viewer = scene.connect()
        val walking = walker.copy(type = "dread_rider")
        var tick = 0
        val movesPerCharge = List(2) {
            val rearing = walking.copy(state = UnitStateKind.WINDUP, animation = "rear", animationStartTick = tick)
            repeat(REAR_TICKS) { scene.play(tick++, listOf(rearing)) }
            val charging = walking.copy(
                state = UnitStateKind.CHARGING,
                animation = "gallop",
                animationStartTick = tick,
            )
            repeat(SETTLING_TICKS) { scene.play(tick++, listOf(charging)) }
            val moves = hoofMoves(scene, viewer, tick, charging)
            tick += HOOF_TICKS
            val away = walking.copy(animationStartTick = tick)
            repeat(SETTLING_TICKS) { scene.play(tick++, listOf(away)) }
            moves
        }

        assertTrue(movesPerCharge.all { it >= MIN_HOOF_MOVES }, "the hoof moved in $movesPerCharge ticks")
    }

    @Test
    fun `a charging unit gallops until the end of its run`(env: Env) {
        val scene = WseeScene(env, mapOf("dread_rider" to chargingRider()))
        val viewer = scene.connect()
        val charging = walker.copy(type = "dread_rider", state = UnitStateKind.CHARGING, animation = "gallop")
        for (tick in 0..GALLOP_CYCLES_TICKS) scene.play(tick, listOf(charging))

        val moves = hoofMoves(scene, viewer, firstTick = GALLOP_CYCLES_TICKS + 1, charging)
        assertTrue(moves >= MIN_HOOF_MOVES, "the hoof moved in $moves ticks")
    }

    @Test
    fun `a despawned unit takes its bones with it`(env: Env) {
        val scene = WseeScene(env)
        scene.play(0, listOf(walker))

        scene.renderer.despawn(1)
        scene.tickServer()

        assertEquals(0, scene.instance.entities.size)
    }

    @Test
    fun `a unit whose model was not converted fails to spawn, naming the model`(env: Env) {
        val scene = WseeScene(env)

        val failure = assertFailsWith<IllegalStateException> {
            scene.renderer.spawn(walker, SpikeUnits.unitDef("ghost", attackClip = "slash"))
        }

        assertTrue("ghost" in failure.message.orEmpty(), "message: ${failure.message}")
        assertEquals(0, scene.instance.entities.size)
    }

    @Test
    fun `a clip the model lacks fails loudly, naming both`(env: Env) {
        val scene = WseeScene(env)
        scene.play(0, listOf(walker))

        val failure = assertFailsWith<IllegalArgumentException> {
            scene.renderer.update(walker.copy(animation = "moonwalk", animationStartTick = 1))
        }

        val message = failure.message.orEmpty()
        assertTrue("moonwalk" in message && SpikeUnits.TYPE in message, "message: $message")
    }

    @Test
    fun `clear removes every model from the instance`(env: Env) {
        val scene = WseeScene(env)
        scene.play(0, listOf(walker, SpikeUnits.view(id = 2, x = 3.5, z = 0.5)))

        scene.driver.reset()
        scene.play(1, emptyList())

        assertEquals(0, scene.instance.entities.size)
    }

    @Test
    fun `a projectile shows as the arrow model, turned onto its heading, until it reaches its target`(env: Env) {
        val scene = WseeScene(env)
        val viewer = scene.connect()
        // The target's chest is HIT_HEIGHT = 1.0 above its feet: 4 blocks along +X and 4 below the arrow.
        val target = SpikeUnits.view(id = 2, x = 4.5, z = 0.5)
        val arrow = ProjectileView(id = 1, ownerId = 9, targetId = 2, x = 0.5, y = SpikeUnits.FLOOR_Y + 6.0, z = 0.5)

        scene.renderer.projectiles.spawn(arrow, target)
        scene.renderer.projectiles.update(arrow.copy(x = 2.5, y = SpikeUnits.FLOOR_Y + 4.0), target)
        scene.tickServer()
        val root = scene.instance.entities.filterIsInstance<BoneEntity>().single { it.name == "root" }
        val shaft = scene.displayedBones().single()
        val lastPublished = root.position
        scene.renderer.projectiles.despawn(1)
        scene.tickServer()
        val landed = root.position
        val shownWhileLanding = !shaft.isRemoved
        repeat(LANDING_TICKS) { scene.tickServer() }

        assertEquals(Pos(2.5, SpikeUnits.FLOOR_Y + 4.0, 0.5), lastPublished)
        assertEquals(Pos(4.5, SpikeUnits.FLOOR_Y + 2.0, 0.5), landed) // the chest of the target
        assertTrue(shownWhileLanding, "the arrow left before the client could show it reach its target")
        // The arrow flies along +Z in Blockbench, so its bone turns to the heading itself: towards +X is mcYaw −90°,
        // 2 down over 2 ahead a pitch of 45°.
        assertEquals(-90f to 45f, shaft.position.yaw to shaft.position.pitch)
        assertTrue(viewer.player in shaft.viewers, "the viewer does not see the arrow")
        assertEquals(emptyList(), scene.instance.entities.filterIsInstance<BoneEntity>())
    }

    @Test
    fun `clearing removes an arrow that is still landing`(env: Env) {
        val scene = WseeScene(env)
        scene.connect()
        val target = SpikeUnits.view(id = 2, x = 4.5, z = 0.5)
        val arrow = ProjectileView(id = 1, ownerId = 9, targetId = 2, x = 0.5, y = SpikeUnits.FLOOR_Y + 2.0, z = 0.5)
        scene.renderer.projectiles.spawn(arrow, target)
        scene.renderer.projectiles.despawn(1)

        scene.renderer.projectiles.clear()
        scene.tickServer()

        assertEquals(emptyList(), scene.instance.entities.filterIsInstance<BoneEntity>())
    }

    /** WSEE's display yaw: half a turn past mcYaw (engine.md §1), which Minestom keeps in [−180, 180). */
    private fun boneYaw(yaw: Double): Float {
        val degrees = (180.0 + Math.toDegrees(yaw) - 90.0 + 360.0) % 360.0
        return (if (degrees >= 180.0) degrees - 360.0 else degrees).toFloat()
    }

    /** Its scale, translation and rotation; a scale of 1 is the client's default, not always sent. */
    private fun poseIn(entries: Map<Int, Metadata.Entry<*>>): List<Any?> = listOf(
        entries[MetadataDef.Display.SCALE.index()]?.value() ?: Vec.ONE,
        entries[MetadataDef.Display.TRANSLATION.index()]?.value(),
        (entries[MetadataDef.Display.ROTATION_RIGHT.index()]?.value() as FloatArray?)?.toList(),
    )

    private fun rotationIn(packet: EntityMetaDataPacket): List<Float> =
        (checkNotNull(packet.entries()[MetadataDef.Display.ROTATION_RIGHT.index()]).value() as FloatArray).toList()

    /** In how many of the next [HOOF_TICKS] ticks a hoof of [rider] turns on screen; [events] come with the first. */
    private fun hoofMoves(
        scene: WseeScene,
        viewer: SceneViewer,
        firstTick: Int,
        rider: UnitView,
        events: List<BattleEvent> = emptyList(),
    ): Int {
        val hoof = scene.bones("fore_hoof_right").single().entityId
        return (0 until HOOF_TICKS).count { tick ->
            viewer.received(EntityMetaDataPacket::class.java) {
                scene.play(firstTick + tick, listOf(rider), if (tick == 0) events else emptyList())
            }.any { it.entityId == hoof }
        }
    }

    private fun chargingRider(): UnitDef {
        val rider = SpikeUnits.unitDef("dread_rider", attackClip = "rear")
        val params = ChargeParams(
            minRange = 5.0,
            speed = 14.0,
            overrun = 3.0,
            runAnimation = "gallop",
            stopAnimation = "halt",
            knockback = KnockbackDef(distance = 3.0, height = 1.0, ticks = 8),
        )
        return rider.copy(
            tags = setOf(UnitTag.LARGE),
            abilities = rider.abilities.map { it.copy(kind = "charge", params = params) },
        )
    }

    private fun damaged(targetId: Int) =
        Damaged(sourceId = 9, targetId = targetId, amount = 16.0, type = DamageType.HACK, hpAfter = 104.0)

    private companion object {
        const val TWO_SWIMS_TICKS = 48
        const val WALK_CYCLE_TICKS = 20
        const val WALK_CYCLES_TICKS = 45 // more than two walk cycles: the end of one must not pause
        const val LATE_TICKS = 20
        const val FAR_Z = -40.0 // beyond ShownUnit.NEAR_BLOCKS
        const val BLEND_IN_TICKS = 5 // a loop fades in over 3 ticks (ClipPlayer.FADE_TICKS), plus 2 of margin
        const val SLASH_END_TICK = 14 // footman.yaml: 8 ticks of windup, 6 of recovery
        const val REAR_TICKS = 18 // dread_rider.yaml: the windup of the charge, as long as its clip
        const val SETTLING_TICKS = 8 // the end of a blend
        const val HOOF_TICKS = 6 // as long as the hit clip
        const val MIN_HOOF_MOVES = 4 // a planted hoof may keep still for a tick or two
        const val GALLOP_CYCLES_TICKS = 30 // the gallop lasts 9 ticks
        const val LANDING_TICKS = 3 // contracts.md C4
        const val MAX_ATTACK_TICKS = 40 // longer than every clip of attackClips (≤ 1.4 s)
    }
}
