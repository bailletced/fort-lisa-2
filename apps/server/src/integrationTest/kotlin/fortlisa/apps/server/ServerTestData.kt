package fortlisa.apps.server

import fortlisa.battle.domain.api.BattleEvent
import fortlisa.battle.domain.api.BehaviorKind
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.ProjectileView
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.api.UnitTag
import fortlisa.battle.domain.api.UnitView
import fortlisa.battle.domain.def.AnimationSet
import fortlisa.battle.domain.def.TargetingDef
import fortlisa.battle.domain.def.UnitDef
import net.minestom.server.instance.Instance
import net.minestom.testing.Env

/** Hand-built engine outputs for the renderer tests: nothing here runs a match. */
internal object ServerTestData {
    const val FLOOR_Y = 64

    /** An instance whose chunks around the test units are loaded: an entity only appears in a loaded chunk. */
    fun arenaInstance(env: Env): Instance {
        val instance = env.createFlatInstance()
        for (chunkX in 0..1) {
            for (chunkZ in 0..1) instance.loadChunk(chunkX, chunkZ).join()
        }
        return instance
    }

    fun unitDef(id: String, radius: Double = 0.4, tags: Set<UnitTag> = setOf(UnitTag.INFANTRY)) = UnitDef(
        id = id, model = id, tags = tags, cost = 10, hp = 100.0, radius = radius, speed = 4.0,
        armor = emptyMap(), preferredRange = null, targeting = TargetingDef(emptyMap()), abilities = emptyList(),
        animations = AnimationSet(idle = "idle", move = "walk", death = "death", flee = "flee"), deathTicks = 30,
    )

    fun view(id: Int, type: String = "footman", team: Team = Team.RED, x: Double = 10.5, z: Double = 10.5) = UnitView(
        id = id, team = team, type = type, x = x, y = FLOOR_Y + 1.0, z = z, yaw = 0.0,
        state = UnitStateKind.IDLE, hp = 100.0, maxHp = 100.0, targetId = null,
        animation = "idle", animationStartTick = 0, behavior = BehaviorKind.ENGAGE,
    )

    fun projectile(id: Int, targetId: Int, x: Double = 12.5, z: Double = 10.5, ownerId: Int = 1) =
        ProjectileView(id = id, ownerId = ownerId, targetId = targetId, x = x, y = FLOOR_Y + 2.2, z = z)

    fun output(
        tick: Int,
        units: List<UnitView>,
        events: List<BattleEvent> = emptyList(),
        projectiles: List<ProjectileView> = emptyList(),
    ) = TickOutput(
        tick = tick,
        phase = MatchPhase.BATTLE,
        units = units,
        projectiles = projectiles,
        events = events,
        stateHash = 0L,
        debug = null,
    )
}
